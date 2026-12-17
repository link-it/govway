/*
 * GovWay - A customizable API Gateway 
 * https://govway.org
 * 
 * Copyright (c) 2005-2026 Link.it srl (https://link.it). 
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License version 3, as published by
 * the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 */

package org.openspcoop2.pdd.core.byok;

import java.util.HashMap;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.core.byok.BYOKUtilities;
import org.openspcoop2.core.byok.BYOKWrappedValue;
import org.openspcoop2.core.byok.IDriverBYOK;
import org.openspcoop2.pdd.core.dynamic.DynamicInfo;
import org.openspcoop2.pdd.core.dynamic.DynamicMapBuilderUtils;
import org.openspcoop2.pdd.core.dynamic.DynamicUtils;
import org.openspcoop2.pdd.core.jmx.JMXUtils;
import org.openspcoop2.pdd.logger.OpenSPCoop2Logger;
import org.openspcoop2.protocol.sdk.Busta;
import org.openspcoop2.protocol.sdk.Context;
import org.openspcoop2.protocol.sdk.state.RequestInfo;
import org.openspcoop2.security.SecurityException;
import org.openspcoop2.security.keystore.BYOKLocalEncrypt;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.Semaphore;
import org.openspcoop2.utils.SemaphoreLock;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKAwsKmsEngine;
import org.openspcoop2.utils.certificate.byok.BYOKCostanti;
import org.openspcoop2.utils.certificate.byok.BYOKInstance;
import org.openspcoop2.utils.certificate.byok.BYOKManager;
import org.openspcoop2.utils.certificate.byok.BYOKMode;
import org.openspcoop2.utils.certificate.byok.BYOKProvider;
import org.openspcoop2.utils.certificate.byok.BYOKRemoteUtils;
import org.openspcoop2.utils.certificate.byok.BYOKRequestParams;
import org.openspcoop2.utils.certificate.byok.BYOKSecurityConfig;
import org.openspcoop2.utils.certificate.byok.BYOKSecurityConfigParameter;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.slf4j.Logger;

/**
 * DriverBYOK
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class DriverBYOK implements IDriverBYOK {

	private final Logger log;
	private String securityPolicy;
	private String securityRemotePolicy;
	private final Map<String, Map<String, Object>> dynamicMapForSecurityPolicy; // per supportare l'unwrap di secrets codificati con security policy differenti da quelle di default
	private final boolean checkJmxPrefixOperazioneNonRiuscita;
	
	public DriverBYOK(Logger log, String securityPolicy, String securityRemotePolicy) {
		this(log, securityPolicy, securityRemotePolicy, buildDynamicMap(log), false);
	}
	public static Map<String, Object> buildDynamicMap(Logger log){
		Map<String, Object> dynamicMap = new HashMap<>();
		DynamicInfo dynamicInfo = new  DynamicInfo();
		DynamicUtils.fillDynamicMap(log, dynamicMap, dynamicInfo);
		return dynamicMap;
	}
	DriverBYOK(Logger log, String securityPolicy, String securityRemotePolicy, Map<String, Object> dynamicMapParam, boolean checkJmxPrefixOperazioneNonRiuscita) {
		this.log = log;
		if(securityPolicy!=null && StringUtils.isNotEmpty(securityPolicy)) {
			this.securityPolicy = securityPolicy;
		}
		if(securityRemotePolicy!=null && StringUtils.isNotEmpty(securityRemotePolicy)) {
			this.securityRemotePolicy = securityRemotePolicy;
		}
		
		this.dynamicMapForSecurityPolicy = new HashMap<>();
		Map<String, Object> defaultPolicy = dynamicMapParam==null ? new HashMap<>() : dynamicMapParam;
		this.dynamicMapForSecurityPolicy.put(getPolicyEffettiva(), defaultPolicy);
		this.checkJmxPrefixOperazioneNonRiuscita = checkJmxPrefixOperazioneNonRiuscita;
	}
	
	/** La policy remota, se configurata, prevale su quella locale */
	private String getPolicyEffettiva() {
		return this.securityRemotePolicy==null ? this.securityPolicy : this.securityRemotePolicy;
	}
	
	private final Semaphore semaphoreDynamicMap = new Semaphore("dynamicMap");
	private Map<String, Object> getDynamicMap(String securityPolicy) throws UtilsException{
		if(!this.dynamicMapForSecurityPolicy.containsKey(securityPolicy)) {
			this.initDynamicMap(securityPolicy);
		}
		return this.dynamicMapForSecurityPolicy.get(securityPolicy);
	}
	private void initDynamicMap(String securityPolicy) throws UtilsException {
		SemaphoreLock lock = this.semaphoreDynamicMap.acquire("initDynamicMap");
		try {
			if(!this.dynamicMapForSecurityPolicy.containsKey(securityPolicy)) {
				Map<String, Object> mDefault = this.dynamicMapForSecurityPolicy.get(getPolicyEffettiva());
				Map<String, Object> mNew = new HashMap<>();
				for (Map.Entry<String,Object> entry : mDefault.entrySet()) {
					if(!BYOKCostanti.VARIABILE_KMS.equals(entry.getKey()) && !BYOKCostanti.VARIABILE_KSM_DEPRECATED.equals(entry.getKey())){ // devo escludere kms object contenente le variabili di un'altra security policy
						mNew.put(entry.getKey(), entry.getValue());
					}
				}
				this.dynamicMapForSecurityPolicy.put(securityPolicy, mNew);
			}
		}finally {
			this.semaphoreDynamicMap.release(lock, "initDynamicMap");
		}
	}
	
	@Override
	public BYOKWrappedValue wrap(String value) throws UtilsException {
		if(value==null) {
			throw new UtilsException("Value undefined");
		}
		if(BYOKUtilities.isWrappedValue(value)) {
			return new BYOKWrappedValue(value, BYOKUtilities.extractPrefixWrappedValue(value));
		}
		
		if(this.securityPolicy==null || StringUtils.isEmpty(value)) {
			return null;
		}
		
		BYOKRequestParams p = getBYOKRequestParams(true, this.securityPolicy);
		String prefix = BYOKUtilities.newPrefixWrappedValue(getPolicyEffettiva());
		byte[]wrapped = process(getBYOKInstance(this.log,value.getBytes(),p));
		
		String wrappedValue = new String(wrapped);
		if(!wrappedValue.startsWith(prefix)){
			wrappedValue = prefix + wrappedValue;
		}
		
		return new BYOKWrappedValue(wrappedValue, 
				prefix.substring(0, prefix.length()-1) // elimino il punto finale
				);
	}
	@Override
	public BYOKWrappedValue wrap(byte[] value) throws UtilsException {
		if(value==null) {
			throw new UtilsException("Value undefined");
		}
		if(BYOKUtilities.isWrappedValue(value)) {
			return new BYOKWrappedValue(value, BYOKUtilities.extractPrefixWrappedValue(value));
		}
		
		if(this.securityPolicy==null) {
			return null;
		}
		
		BYOKRequestParams p = getBYOKRequestParams(true, this.securityPolicy);
		String prefix = BYOKUtilities.newPrefixWrappedValue(getPolicyEffettiva());
		byte[]wrapped = process(getBYOKInstance(this.log,value,p));
		
		String wrappedValue = new String(wrapped);
		if(!wrappedValue.startsWith(prefix)){
			wrappedValue = prefix + wrappedValue;
		}
		
		return new BYOKWrappedValue(wrappedValue, 
				prefix.substring(0, prefix.length()-1) // elimino il punto finale
				);
	}

	public boolean isAlreadyWrappedBySecPolicy(String check) throws UtilsException {
		// Serve per evitare di effettuare un ulteriore livello di wrap ad una informazione già cifrata
		// nei metodi wrap non viene usato poichè viene già verificato più in generale con 'isWrappedValue'
		// si lascia come utility generica il metodo
		try {
			return getSecPolicyIdForUnwrap(check)!=null;
		}catch(Exception e) {
			return false;
		}
	}
	private String getSecPolicyIdForUnwrap(String check) throws UtilsException {
		// Serve per decodificare valori cifrati con security policy differente da quella impostata per la gestione della cifratura
		// Il comportamento serve a supportare eventuali valori cifrati dopo un cambio della policy senza un aggiornamento delle informazioni sensibili
		String secPolicy = this.securityPolicy;
		String wrapPolicy = BYOKUtilities.getPolicy(check);
		if(!secPolicy.equals(wrapPolicy)) {
			// dato cifrato con altra policy
			// verifico che comunque esista
			if(BYOKManager.getInstance().existsSecurityEngineByType(wrapPolicy)){
				secPolicy = wrapPolicy;
			}
			else {
				throw new UtilsException("Security policy '"+wrapPolicy+"' unknown");
			}
		}
		return secPolicy;
	}
	
	@Override
	public byte[] unwrap(byte[] value) throws UtilsException {
		if(value==null || value.length<=0) {
			return value;
		}
		String check = new String(value);
		if(BYOKUtilities.isWrappedValue(check)) {
			if(this.securityPolicy==null) {
				return value;
			}
			
			String rawWrappedValue =  BYOKUtilities.getRawWrappedValue(check);
			
			BYOKRequestParams p = getBYOKRequestParams(false, getSecPolicyIdForUnwrap(check));
			return process(getBYOKInstance(this.log,rawWrappedValue.getBytes(),p));
		}
		return value;
	}
	@Override
	public byte[] unwrap(String value) throws UtilsException {
		return unwrap(value, null, false);
	}
	public byte[] unwrap(String value, boolean checkAppendPrefix) throws UtilsException{
		return unwrap(value, 
				getPolicyEffettiva(), 
				checkAppendPrefix);
	}
	public byte[] unwrap(String value, String securityPolicy, boolean checkAppendPrefix) throws UtilsException {
		if(BYOKUtilities.isWrappedValue(value)) {
			if(this.securityPolicy==null) {
				return value.getBytes();
			}
			
			String rawWrappedValue =  BYOKUtilities.getRawWrappedValue(value);
			BYOKRequestParams p = getBYOKRequestParams(false, getSecPolicyIdForUnwrap(value));
			return process(getBYOKInstance(this.log,rawWrappedValue.getBytes(),p));
		}
		else if(checkAppendPrefix){
			String newWrappedValue = BYOKUtilities.newPrefixWrappedValue(securityPolicy)+value;
			return this.unwrap(newWrappedValue);
		}
		else {
			return value.getBytes();
		}
	}
	
	public String unwrapAsString(String value, boolean checkAppendPrefix) throws UtilsException{
		return unwrapAsString(value, 
				getPolicyEffettiva(), 
				checkAppendPrefix);
	}
	public String unwrapAsString(String value, String securityPolicy, boolean checkAppendPrefix) throws UtilsException{
		if(BYOKUtilities.isWrappedValue(value)) {
			return this.unwrapAsString(value);
		}
		else if(checkAppendPrefix){
			String newWrappedValue = BYOKUtilities.newPrefixWrappedValue(securityPolicy)+value;
			String unwrappedValue = this.unwrapAsString(newWrappedValue);
			if(newWrappedValue.equals(unwrappedValue)) {
				// decodifica non riuscita
				return value;
			}
			else {
				return unwrappedValue;
			}
		}
		else {
			return value;
		}
	}
	
	private BYOKInstance getBYOKInstance(Logger log,byte[] key, BYOKRequestParams p) throws UtilsException {
		return BYOKInstance.newInstance(log, p, key);
	}
	private BYOKRequestParams getBYOKRequestParams(boolean wrap, String securityPolicy) throws UtilsException {
		return getBYOKRequestParamsBySecurityPolicy(wrap, securityPolicy, this. getDynamicMap(securityPolicy));
	}
	public static BYOKRequestParams getBYOKRequestParamsBySecurityPolicy(boolean wrap, String securityPolicy, Map<String, Object> dynamicMap) throws UtilsException {
		
		if(securityPolicy==null) {
			return null;
		}
		
		BYOKManager manager = BYOKManager.getInstance();
		if(manager==null) {
			throw new UtilsException("BYOKManager not initialized");
		}
		
		BYOKSecurityConfig secConfig = manager.getKMSSecurityConfig(securityPolicy); 
		
		String kmsId = wrap ? secConfig.getWrapId() : secConfig.getUnwrapId();
		if(kmsId==null) {
			throw new UtilsException("BYOK security configuration '"+securityPolicy+"' without "+(wrap ?  "wrap" : "unwrap")+" kms id");
		}
				
		Map<String, String> inputMap = new HashMap<>();
		if(secConfig.getInputParameters()!=null && !secConfig.getInputParameters().isEmpty()) {
			for (BYOKSecurityConfigParameter sec : secConfig.getInputParameters()) {
				inputMap.put(sec.getName(), sec.getValue());
			}
		}
		
		return getBYOKRequestParamsByKmsId(kmsId, manager, 
				inputMap, dynamicMap);
	}
	
	public static BYOKRequestParams getBYOKRequestParamsByUnwrapBYOKPolicy(String kmsId,
			Busta busta, RequestInfo requestInfo, Context context, Logger log) throws UtilsException {
		if(BYOKProvider.isPolicyDefined(kmsId)){
			Map<String,Object> dynamicMap = DynamicMapBuilderUtils.buildDynamicMap(busta, requestInfo, context, log);
			return BYOKProvider.getBYOKRequestParamsByUnwrapBYOKPolicy(kmsId, dynamicMap);
		}
		return null;
	}
	
	public static BYOKRequestParams getBYOKRequestParamsByKmsId(String kmsId, 
			Map<String, String> inputMap, Map<String, Object> dynamicMap) throws UtilsException {
		return BYOKRequestParams.getBYOKRequestParamsByKmsId(kmsId, 
				inputMap,dynamicMap);
	}
	public static BYOKRequestParams getBYOKRequestParamsByKmsId(String kmsId, BYOKManager manager, 
			Map<String, String> inputMap, Map<String, Object> dynamicMap) throws UtilsException {
		return BYOKRequestParams.getBYOKRequestParamsByKmsId(kmsId, manager, 
				inputMap, dynamicMap);
	}
	
	private byte[] process(BYOKInstance instance) throws UtilsException{
		return processInstance(instance, this.checkJmxPrefixOperazioneNonRiuscita);
	}
	public static byte[] processInstance(BYOKInstance instance, boolean checkJmxPrefixOperazioneNonRiuscita) throws UtilsException{
		return processInstance(instance, checkJmxPrefixOperazioneNonRiuscita, null);
	}
	/**
	 * @param awsKmsExtraContext encryption context aggiunto a quello configurato nella cifratura 'aws-kms' (es. opzione '-context' di govway_vault);
	 * ignorato dalle altre modalità e in decifratura, dove il context è letto dal contenuto
	 */
	public static byte[] processInstance(BYOKInstance instance, boolean checkJmxPrefixOperazioneNonRiuscita, Map<String, String> awsKmsExtraContext) throws UtilsException{

		try{
			if(instance==null){
				throw new SecurityException("Instance non fornita");
			}

			if(instance.getHttpRequest()!=null) {
				return remoteProcess(instance, checkJmxPrefixOperazioneNonRiuscita);
			}
			else if(instance.getAwsKmsConfigResolved()!=null) {
				return BYOKAwsKmsEngine.process(instance, awsKmsExtraContext, getLoggerRemote());
			}
			else {
				BYOKLocalEncrypt localEncrypt = new BYOKLocalEncrypt();
				if(BYOKMode.WRAP.equals(instance.getConfig().getMode())) {
					return localEncrypt.wrap(instance.getLocalConfigResolved(), instance.getLocalKey()).getBytes();
				}
				else {
					return localEncrypt.unwrap(instance.getLocalConfigResolved(), instance.getLocalKey());
				}
			}

		}catch(Exception e){
			throw new UtilsException(e.getMessage(),e);
		}
		
	}
	private static Logger getLoggerRemote() {
		// nel gateway i messaggi (es. il warning sui nuovi tentativi) devono finire in govway_core.log:
		// un logger di classe non è configurato nel log4j di GovWay e i warning andrebbero persi.
		// Fuori dal gateway (es. tool govway_vault) il logger core non è inizializzato.
		Logger logCore = OpenSPCoop2Logger.getLoggerOpenSPCoopCore();
		return logCore==null ? LoggerWrapperFactory.getLogger(DriverBYOK.class) : logCore;
	}
	private static byte[] remoteProcess(BYOKInstance instance, boolean checkJmxPrefixOperazioneNonRiuscita) throws UtilsException{
		String debugUrl = "'"+instance.getConfig().getLabel()+"' (endpoint:"+instance.getHttpRequest().getUrl()+")";
		
		HttpResponse httpResponse = BYOKRemoteUtils.invoke(instance, getLoggerRemote());
		if(httpResponse==null || httpResponse.getContent()==null) {
			throw new UtilsException("Store "+debugUrl+" unavailable");
		}
		if(httpResponse.getResultHTTPOperation()!=200) {
			String detail = BYOKRemoteUtils.getErrorDetail(httpResponse);
			throw new UtilsException("Retrieve store "+debugUrl+" failed (returnCode:"+httpResponse.getResultHTTPOperation()+")"+
					(detail.isEmpty() ? "" : ": "+detail));
		}
		byte [] content = null;
		if(checkJmxPrefixOperazioneNonRiuscita) {
			byte[] b = httpResponse.getContent();
			if(b==null || b.length<=0) {
				throw new UtilsException("Store "+debugUrl+" empty response");
			}
			String check = new String(b);
			if(check.startsWith(JMXUtils.MSG_OPERAZIONE_NON_EFFETTUATA)) {
				throw new UtilsException("Retrieve store "+debugUrl+" failed (returnCode:"+httpResponse.getResultHTTPOperation()+"): "+check);
			}
			content = b;
		}
		else {
			content = httpResponse.getContent();
		}
		if(content!=null && content.length>0) {
			content = BYOKRemoteUtils.normalizeResponse(instance, content, getLoggerRemote());
		}
		return content;
	}
	
	public boolean isWrappedWithInternalPolicy(byte[] value) {
		if(value==null || value.length<=0) {
			return false;
		}
		return isWrappedWithInternalPolicy(new String(value));
	}
	public boolean isWrappedWithInternalPolicy(String value) {
		String policy = getPolicyEffettiva();
		return DriverBYOKUtilities.isWrappedWithPolicy(this.log, value, policy);
	}
	
}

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

package org.openspcoop2.security.keystore;

import java.io.Serializable;

import org.openspcoop2.security.SecurityException;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKAwsKmsEngine;
import org.openspcoop2.utils.certificate.byok.BYOKConfig;
import org.openspcoop2.utils.certificate.byok.BYOKInstance;
import org.openspcoop2.utils.certificate.byok.BYOKMode;
import org.openspcoop2.utils.certificate.byok.BYOKRemoteUtils;
import org.openspcoop2.utils.transport.http.HttpResponse;

/**
 * BYOKStore
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKStore implements Serializable {

	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;
	
	private byte[] storeBytes;
	
	private BYOKConfig config;
	private String key;
	
	@Override
	public String toString() {
		StringBuilder bf = new StringBuilder();
		bf.append("BYOKStore (").append(this.config.getLabel()).append(") ").append(this.key);
		return bf.toString();
	}
	
	public BYOKStore(String key,
			BYOKInstance instance) throws SecurityException{
		
		this.key = key;
		
		try{
			if(instance==null){
				throw new SecurityException("Instance non fornita");
			}
			this.config = instance.getConfig();
			
			if(instance.getHttpRequest()!=null) {
				remoteProcess(instance);
			}
			else if(instance.getAwsKmsConfigResolved()!=null) {
				// encryptionMode 'aws-kms': il context è letto dal contenuto cifrato
				this.storeBytes = BYOKAwsKmsEngine.process(instance, null, LoggerWrapperFactory.getLogger(LOGGER_CORE));
			}
			else {
				BYOKLocalEncrypt localEncrypt = new BYOKLocalEncrypt();
				if(BYOKMode.WRAP.equals(this.config.getMode())) {
					this.storeBytes = localEncrypt.wrap(instance.getLocalConfigResolved(), instance.getLocalKey()).getBytes();
				}
				else {
					this.storeBytes = localEncrypt.unwrap(instance.getLocalConfigResolved(), instance.getLocalKey());
				}
			}

		}catch(Exception e){
			throw new SecurityException(e.getMessage(),e);
		}
		
	}
	// logger core del gateway (govway_core.log): un logger di classe non è configurato nel log4j di GovWay
	// e il warning sui nuovi tentativi verso il KMS andrebbe perso
	private static final String LOGGER_CORE = "govway.core";
	private void remoteProcess(BYOKInstance instance) throws UtilsException, SecurityException{
		HttpResponse httpResponse = BYOKRemoteUtils.invoke(instance, LoggerWrapperFactory.getLogger(LOGGER_CORE));
		if(httpResponse==null || httpResponse.getContent()==null) {
			throw new SecurityException("Store '"+this.config.getLabel()+"' (endpoint:"+instance.getHttpRequest().getUrl()+") unavailable");
		}
		if(httpResponse.getResultHTTPOperation()!=200) {
			String detail = BYOKRemoteUtils.getErrorDetail(httpResponse);
			throw new SecurityException("Retrieve store '"+this.config.getLabel()+"' (endpoint:"+instance.getHttpRequest().getUrl()+") failed (returnCode:"+httpResponse.getResultHTTPOperation()+")"+
					(detail.isEmpty() ? "" : ": "+detail));
		}
		this.storeBytes = httpResponse.getContent();
		
		if(this.storeBytes!=null && this.storeBytes.length>0) {
			this.storeBytes = BYOKRemoteUtils.normalizeResponse(instance, this.storeBytes, LoggerWrapperFactory.getLogger(LOGGER_CORE));
		}
	}
	
	public byte[] getStoreBytes() {
		return this.storeBytes;
	}

}

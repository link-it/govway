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
package org.openspcoop2.pdd.core.controllo_traffico.policy.driver;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.openspcoop2.core.controllo_traffico.AttivazionePolicy;
import org.openspcoop2.core.controllo_traffico.ConfigurazionePolicy;
import org.openspcoop2.core.controllo_traffico.beans.ActivePolicy;
import org.openspcoop2.core.controllo_traffico.beans.ConfigurazioneControlloTraffico;
import org.openspcoop2.core.controllo_traffico.beans.DatiCollezionati;
import org.openspcoop2.core.controllo_traffico.beans.DatiTransazione;
import org.openspcoop2.core.controllo_traffico.beans.IDUnivocoGroupByPolicy;
import org.openspcoop2.core.controllo_traffico.beans.UniqueIdentifierUtilities;
import org.openspcoop2.core.controllo_traffico.constants.TipoRisorsa;
import org.openspcoop2.core.controllo_traffico.driver.IGestorePolicyAttive;
import org.openspcoop2.core.controllo_traffico.driver.IPolicyGroupByActiveThreads;
import org.openspcoop2.core.controllo_traffico.driver.IPolicyGroupByActiveThreadsInMemory;
import org.openspcoop2.core.controllo_traffico.driver.PolicyException;
import org.openspcoop2.core.controllo_traffico.driver.PolicyGroupByActiveThreadsType;
import org.openspcoop2.core.controllo_traffico.driver.PolicyNotFoundException;
import org.openspcoop2.core.controllo_traffico.driver.PolicyShutdownException;
import org.openspcoop2.core.controllo_traffico.utils.serializer.JaxbDeserializer;
import org.openspcoop2.core.controllo_traffico.utils.serializer.JaxbSerializer;
import org.openspcoop2.pdd.config.DynamicClusterManager;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.HazelcastManager;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.PolicyGroupByActiveThreadsDistributedLocalCache;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.PolicyGroupByActiveThreadsDistributedNearCache;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.PolicyGroupByActiveThreadsDistributedNearCacheWithoutEntryProcessorPutAsync;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.PolicyGroupByActiveThreadsDistributedNearCacheWithoutEntryProcessorPutSync;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.PolicyGroupByActiveThreadsDistributedNoCache;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.hazelcast.PolicyGroupByActiveThreadsDistributedReplicatedMap;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.redisson.PolicyGroupByActiveThreadsDistributedRedis;
import org.openspcoop2.pdd.core.controllo_traffico.policy.driver.redisson.RedissonManager;
import org.openspcoop2.pdd.services.OpenSPCoop2Startup;
import org.openspcoop2.protocol.basic.Costanti;
import org.openspcoop2.protocol.sdk.state.IState;
import org.openspcoop2.utils.SemaphoreLock;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.io.ZipUtilities;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;

/**     
 * GestorePolicyAttiveInMemory
 *
 * @author Poli Andrea (poli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class GestorePolicyAttiveInMemory implements IGestorePolicyAttive {


	/** 
	 * Threads allocati sulle Policy. La chiave è l'active-policy-id
	 **/
	private Map<String, IPolicyGroupByActiveThreadsInMemory> mapActiveThreadsPolicy = 
			new HashMap<String, IPolicyGroupByActiveThreadsInMemory>();
	private final org.openspcoop2.utils.Semaphore lock = new org.openspcoop2.utils.Semaphore("GestorePolicyAttiveInMemory");
	
	private static final String IMPL_DESCR = "Implementazione InMemory IGestorePolicyAttive";
	public static String getImplDescr(){
		return IMPL_DESCR;
	}
	
	private Logger log;
	private PolicyGroupByActiveThreadsType type;
	private boolean useCountersWithLock = false;
	@Override
	public void initialize(Logger log, boolean isStartupGovWay, PolicyGroupByActiveThreadsType type, Object ... params) throws PolicyException{
		this.log = log;
		this.type = type;
		if(this.type==null) {
			this.type = PolicyGroupByActiveThreadsType.LOCAL;
		}
		
		switch (this.type) {
		case LOCAL:
			break;
		case LOCAL_DIVIDED_BY_NODES:
			if(!DynamicClusterManager.isInitialized()) {
				try {
					DynamicClusterManager.initStaticInstance();
					DynamicClusterManager.getInstance().setRateLimitingGestioneCluster(true);
					DynamicClusterManager.getInstance().register(log);
					OpenSPCoop2Startup.startTimerClusterDinamicoThread();
				}catch(Exception e) {
					throw new PolicyException(e.getMessage(),e);
				}
			}
			else {
				try {
					DynamicClusterManager.getInstance().setRateLimitingGestioneCluster(true);
				}catch(Exception e) {
					throw new PolicyException(e.getMessage(),e);
				}
			}
			break;
			
		case DATABASE:
			break;
		
		case HAZELCAST_MAP:
		case HAZELCAST_NEAR_CACHE:
		case HAZELCAST_NEAR_CACHE_UNSAFE_ASYNC_MAP:
		case HAZELCAST_NEAR_CACHE_UNSAFE_SYNC_MAP:
		case HAZELCAST_REPLICATED_MAP:
			HazelcastManager.getInstance(this.type);
			break;
		case HAZELCAST_PNCOUNTER:
		case HAZELCAST_ATOMIC_LONG:
		case HAZELCAST_ATOMIC_LONG_ASYNC:
			HazelcastManager.getInstance(this.type);
			if(!OpenSPCoop2Startup.isStartedTimerHazelcastOrphanedProxiesCleanup()) {
				try {
					OpenSPCoop2Startup.startTimerHazelcastOrphanedProxiesCleanup();
				}catch(Exception e) {
					throw new PolicyException(e.getMessage(),e);
				}
			}
			break;
		case HAZELCAST_LOCAL_CACHE:
			HazelcastManager.getInstance(this.type);
			if(!OpenSPCoop2Startup.isStartedTimerClusteredRateLimitingLocalCache()) {
				try {
					OpenSPCoop2Startup.startTimerClusteredRateLimitingLocalCache(this);
				}catch(Exception e) {
					throw new PolicyException(e.getMessage(),e);
				}
			}
			break;

		case REDISSON_MAP:
		case REDISSON_ATOMIC_LONG:
		case REDISSON_LONGADDER:
			
			boolean throwInitializingException = true;
			if(isStartupGovWay) {
				throwInitializingException = OpenSPCoop2Properties.getInstance().isControlloTrafficoGestorePolicyInMemoryRedisThrowExceptionIfRedisNotReady();
			}
			
			try {
				RedissonManager.getRedissonClient(throwInitializingException);
			}catch(Exception e) {
				throw new PolicyException(e.getMessage(),e);
			}
			break;
		}
		
		if(this.type.isHazelcastCounters() || this.type.isRedisCounters()) {
			this.useCountersWithLock=OpenSPCoop2Properties.getInstance().isControlloTrafficoGestorePolicyInMemoryRemoteCountersUseLocalLock();
		}
	}
	
	private boolean isStop = false;
	
	
	@Override
	public PolicyGroupByActiveThreadsType getType() {
		return this.type;
	}
	
	@Override
	public IPolicyGroupByActiveThreads getActiveThreadsPolicy(ActivePolicy activePolicy,DatiTransazione datiTransazione, Object state) throws PolicyShutdownException,PolicyException {		
		
		String uniqueIdMap = UniqueIdentifierUtilities.getUniqueId(activePolicy.getInstanceConfiguration());
				
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("getActiveThreadsPolicy(ActivePolicy)");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			
			IPolicyGroupByActiveThreadsInMemory active = null;
			/**System.out.println("@@@ getActiveThreadsPolicy["+uniqueIdMap+"] contains["+this.mapActiveThreadsPolicy.containsKey(uniqueIdMap)+"]...");*/
			if(this.mapActiveThreadsPolicy.containsKey(uniqueIdMap)){
				active = this.mapActiveThreadsPolicy.get(uniqueIdMap);
				/**System.out.println("@@@ getActiveThreadsPolicy["+uniqueIdMap+"] GET");*/
			}
			else{
				active = newPolicyGroupByActiveThreadsInMemory(activePolicy, uniqueIdMap, datiTransazione, state);
				this.mapActiveThreadsPolicy.put(uniqueIdMap, active);
				/**System.out.println("@@@ getActiveThreadsPolicy["+uniqueIdMap+"] CREATE");*/
			}
			return active;
		}finally {
			this.lock.release(slock, "getActiveThreadsPolicy(ActivePolicy)");
		}
	}
	@Override
	public IPolicyGroupByActiveThreads getActiveThreadsPolicy(String uniqueIdMap) throws PolicyShutdownException,PolicyException,PolicyNotFoundException { // usata per la remove
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("getActiveThreadsPolicy(uniqueIdMap)");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			
			IPolicyGroupByActiveThreads active = null;
			/**System.out.println("@@@ getActiveThreadsPolicy["+uniqueIdMap+"] contains["+this.mapActiveThreadsPolicy.containsKey(uniqueIdMap)+"]...");*/
			if(this.mapActiveThreadsPolicy.containsKey(uniqueIdMap)){
				active = this.mapActiveThreadsPolicy.get(uniqueIdMap);
				/**System.out.println("@@@ getActiveThreadsPolicy["+uniqueIdMap+"] GET");*/
			}
			else{
				throw new PolicyNotFoundException("ActivePolicy ["+uniqueIdMap+"] notFound");
			}
			return active;
		}finally{
			this.lock.release(slock, "getActiveThreadsPolicy(uniqueIdMap)");
		}
	}
	
	@Override
	public long sizeActivePolicyThreads(boolean sum) throws PolicyShutdownException,PolicyException{
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("sizeActivePolicyThreads");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			
			if(sum){
				long sumLong = 0;
				if(this.mapActiveThreadsPolicy!=null && !this.mapActiveThreadsPolicy.isEmpty()) {
					for (String idPolicy : this.mapActiveThreadsPolicy.keySet()) {
						sumLong = sumLong +this.mapActiveThreadsPolicy.get(idPolicy).getActiveThreads();
					}
				}
				return sumLong;
			}else{
				return this.mapActiveThreadsPolicy.size();
			}
		}finally {
			this.lock.release(slock, "sizeActivePolicyThreads");
		}
	}
	
	@Override
	public String printKeysPolicy(String separator) throws PolicyShutdownException, PolicyException{
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("printKeysPolicy");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			
			StringBuilder bf = new StringBuilder();
			if(this.mapActiveThreadsPolicy!=null && !this.mapActiveThreadsPolicy.isEmpty()) {
				int i = 0;
				for (String idPolicy : this.mapActiveThreadsPolicy.keySet()) {
					String key = idPolicy;
					if(i>0){
						bf.append(separator);
					}
					bf.append("Cache-"+this.type+"["+i+"]=["+key+"]");
					i++;
				}
			}
			return bf.toString();
		}finally {
			this.lock.release(slock, "printKeysPolicy");
		}
	}
	
	@Override
	public String printInfoPolicy(String id, String separatorGroups) throws PolicyShutdownException,PolicyException,PolicyNotFoundException{
		IPolicyGroupByActiveThreadsInMemory activeThreads = (IPolicyGroupByActiveThreadsInMemory) this.getActiveThreadsPolicy(id);	
		try{
			return activeThreads.printInfos(this.log, separatorGroups);
		}catch(Exception e){
			throw new PolicyException(e.getMessage(),e);
		}
	}
	
	@Override
	public void removeActiveThreadsPolicy(String idActivePolicy) throws PolicyShutdownException, PolicyException{
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("removeActiveThreadsPolicy");
		try {

			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}

			IPolicyGroupByActiveThreadsInMemory policy = this.mapActiveThreadsPolicy.remove(idActivePolicy);
			if(policy!=null) {
				try {
					policy.remove();
				}catch(Throwable e) {
					this.log.error("removeActiveThreadsPolicy failed: "+e.getMessage(),e);
				}
			}
		}finally {
			this.lock.release(slock, "removeActiveThreadsPolicy");
		}
	}
	
	@Override
	public void removeActiveThreadsPolicyUnsafe(String idActivePolicy) throws PolicyShutdownException,PolicyException{
		if(this.isStop){
			throw new PolicyShutdownException("Policy Manager shutdown");
		}
		
		IPolicyGroupByActiveThreadsInMemory policy = this.mapActiveThreadsPolicy.remove(idActivePolicy);
		if(policy!=null) {
			try {
				policy.remove();
			}catch(Throwable e) {
				this.log.error("removeActiveThreadsPolicyUnsafe failed: "+e.getMessage(),e);
			}
		}
	}
	
	@Override
	public void removeAllActiveThreadsPolicy() throws PolicyShutdownException, PolicyException{
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("removeAllActiveThreadsPolicy");
		try {

			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}

			for (IPolicyGroupByActiveThreadsInMemory policy : this.mapActiveThreadsPolicy.values()) {
				try {
					policy.remove();
				}catch(Throwable e) {
					this.log.error("removeAllActiveThreadsPolicy (policy.remove) failed: "+e.getMessage(),e);
				}
			}
			this.mapActiveThreadsPolicy.clear();
		}finally {
			this.lock.release(slock, "removeAllActiveThreadsPolicy");
		}
	}
	
	@Override
	public void resetCountersActiveThreadsPolicy(String idActivePolicy) throws PolicyShutdownException, PolicyException{
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("resetCountersActiveThreadsPolicy");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			
			if(this.mapActiveThreadsPolicy.containsKey(idActivePolicy)){
				this.mapActiveThreadsPolicy.get(idActivePolicy).resetCounters();
			}
		}finally {
			this.lock.release(slock, "resetCountersActiveThreadsPolicy");
		}
	}
	
	@Override
	public void resetCountersAllActiveThreadsPolicy() throws PolicyShutdownException, PolicyException{
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = this.lock.acquireThrowRuntime("resetCountersAllActiveThreadsPolicy");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			
			if(this.mapActiveThreadsPolicy.size()>0){
				for (String key : this.mapActiveThreadsPolicy.keySet()) {
					this.mapActiveThreadsPolicy.get(key).resetCounters();
				}
			}
		}finally {
			this.lock.release(slock, "resetCountersAllActiveThreadsPolicy");
		}
	}
	
	public Set<Entry<String, IPolicyGroupByActiveThreadsInMemory>> entrySet() throws PolicyShutdownException, PolicyException{
		Set<Entry<String, IPolicyGroupByActiveThreadsInMemory>> activeThreadsPolicies;
		
		SemaphoreLock slock = this.lock.acquireThrowRuntime("updateLocalCacheMap");
		try {
			
			if(this.isStop){
				throw new PolicyShutdownException("Policy Manager shutdown");
			}
			activeThreadsPolicies = this.mapActiveThreadsPolicy.entrySet();
		} finally {
			this.lock.release(slock, "updateLocalCacheMap");
		}
		
		return activeThreadsPolicies;
	}
	
	
	// ---- Per salvare
	
	private static final String ZIP_POLICY_PREFIX = "policy-";
	private static final String ZIP_POLICY_ID_ACTIVE_SUFFIX = "-id-active.txt";
	private static final String ZIP_POLICY_CONFIGURAZIONE_POLICY_SUFFIX = "ConfigurazionePolicy.xml";
	private static final String ZIP_POLICY_ATTIVAZIONE_POLICY_SUFFIX = "AttivazionePolicy.xml";
	private static final String ZIP_POLICY_ID_DATI_COLLEZIONATI_POLICY_SUFFIX = "-id-datiCollezionati.txt";
	private static final String ZIP_POLICY_DATI_COLLEZIONATI_POLICY_SUFFIX = "-datiCollezionati.txt";
	
	@Override
	public void serialize(OutputStream out) throws PolicyException{
				
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = null;
		try {
			slock = this.lock.acquireThrowRuntime("serialize");
			
			if(this.isStop){
				throw new PolicyException("Already serialized");
			}
			this.isStop = true;
			
			if(this.mapActiveThreadsPolicy==null || this.mapActiveThreadsPolicy.size()<=0){
				return;
			}
			
			// Il codice dopo fissa il problema di inserire una directory nel package.
			String rootPackageDir = Costanti.OPENSPCOOP2_ARCHIVE_ROOT_DIR+File.separatorChar;
			
			try(ZipOutputStream zipOut = new ZipOutputStream(out)){
				
				// indice 
				int index = 1;
				
				// Chiavi possiedono la policy id
				for (Map.Entry<String, IPolicyGroupByActiveThreadsInMemory> entry : this.mapActiveThreadsPolicy.entrySet()) {
					
					// Le voci di una policy vengono preparate prima di essere scritte: una policy viene salvata solo se completa,
					// altrimenti al riavvio non sarebbe ripristinabile
					Map<String, byte[]> entries = buildPolicyZipEntries(ZIP_POLICY_PREFIX+index, entry.getKey(), entry.getValue());
					if(entries!=null) {
						for (Map.Entry<String, byte[]> zipEntry : entries.entrySet()) {
							zipOut.putNextEntry(new ZipEntry(rootPackageDir+zipEntry.getKey()));
							zipOut.write(zipEntry.getValue());
						}
						index++;
					}
				}
				
				zipOut.flush();

			}catch(Exception e){
				throw new PolicyException(e.getMessage(),e);
			}

		}finally {
			this.lock.release(slock, "serialize");
		}
	}
	
	/**
	 * Voci dell'immagine relative ad una policy attiva, nell'ordine atteso dal ripristino; null se la policy non è serializzabile.
	 * Vengono intercettati anche gli errori di caricamento delle classi (es. class loader dell'applicazione già rimosso in un redeploy).
	 */
	private Map<String, byte[]> buildPolicyZipEntries(String idFileActivePolicy, String idActivePolicy, IPolicyGroupByActiveThreadsInMemory active) {
		try {
			ActivePolicy activePolicy = active==null ? null : active.getActivePolicy();
			if(activePolicy==null || activePolicy.getConfigurazionePolicy()==null || activePolicy.getInstanceConfiguration()==null) {
				this.log.error("["+this.type+"] Serializzazione della policy attiva '"+idActivePolicy+"' non effettuata: configurazione non disponibile");
				return null;
			}
			JaxbSerializer serializer = new JaxbSerializer();
			Map<String, byte[]> entries = new LinkedHashMap<>();
			
			// File contenente l'identificativo della policy attivata
			entries.put(idFileActivePolicy+ZIP_POLICY_ID_ACTIVE_SUFFIX, idActivePolicy.getBytes());
			
			// ConfigurazionePolicy
			entries.put(idFileActivePolicy+File.separatorChar+ZIP_POLICY_CONFIGURAZIONE_POLICY_SUFFIX, serializer.toByteArray(activePolicy.getConfigurazionePolicy()));
			
			// AttivazionePolicy
			entries.put(idFileActivePolicy+File.separatorChar+ZIP_POLICY_ATTIVAZIONE_POLICY_SUFFIX, serializer.toByteArray(activePolicy.getInstanceConfiguration()));
			
			// Dati collezionati per ogni raggruppamento
			addDatiCollezionatiZipEntries(entries, idFileActivePolicy, active.getMapActiveThreads(), activePolicy);
			return entries;
		}catch(Exception | LinkageError e) {
			this.log.error("["+this.type+"] Serializzazione della policy attiva '"+idActivePolicy+"' fallita, la policy non verrà ripristinata al riavvio: "+e.getMessage(),e);
			return null;
		}
	}
	
	private void addDatiCollezionatiZipEntries(Map<String, byte[]> entries, String idFileActivePolicy, 
			Map<IDUnivocoGroupByPolicy, DatiCollezionati> map, ActivePolicy activePolicy) {
		if(map==null || map.isEmpty()){
			return;
		}
		
		// indice 
		int indexDatoCollezionato = 1;
		
		// Chiavi dei raggruppamenti
		for (Map.Entry<IDUnivocoGroupByPolicy, DatiCollezionati> entry : map.entrySet()) {
			
			String id = null;
			String dati = null;
			try {
				id = IDUnivocoGroupByPolicy.serialize(entry.getKey());
				dati = DatiCollezionati.serialize(entry.getValue());
			}catch(Exception e) {
				this.log.error("["+this.type+"] Serializzazione dati per idUnivocoGroupByPolicy ("+entry.getKey()+") della policy '"+activePolicy.getInstanceConfiguration().getAlias()+"' ("+activePolicy.getInstanceConfiguration().getIdActivePolicy()+") fallita: "+e.getMessage(),e);
			}
			if(id!=null && dati!=null) {
				// Id Raggruppamento
				String idFileRaggruppamento = idFileActivePolicy+File.separatorChar+"groupBy"+File.separatorChar+"groupBy-"+indexDatoCollezionato;
				
				// File contenente l'identificativo del raggruppamento
				entries.put(idFileRaggruppamento+ZIP_POLICY_ID_DATI_COLLEZIONATI_POLICY_SUFFIX, id.getBytes());
				
				// DatiCollezionati
				// NOTA: l'ulteriore directory serve a garantire il corretto ordine di ricostruzione
				entries.put(idFileRaggruppamento+File.separatorChar+"dati"+ZIP_POLICY_DATI_COLLEZIONATI_POLICY_SUFFIX, dati.getBytes());
				
				// increment
				indexDatoCollezionato++;
			}
		}
	}
	
	@Override
	public void initialize(InputStream in,ConfigurazioneControlloTraffico configurazioneControlloTraffico) throws PolicyException{
		
		/**synchronized (this.mapActiveThreadsPolicy) {*/
		SemaphoreLock slock = null;
		try {
			slock = this.lock.acquireThrowRuntime("initialize");
			
			if(in==null){
				return;
			}
			
			File f = null;
			try{
				
				// Leggo InputStream
				byte [] bytesIn = null;
				try(InputStream is = in){
					bytesIn = Utilities.getAsByteArray(is);
				}
				if(bytesIn==null || bytesIn.length<=0){
					return;
				}
				f = FileSystemUtilities.createTempFile("controlloTraffico", ".tmp");
				FileSystemUtilities.writeFile(f, bytesIn);
				
				ripristinaImmagine(f, configurazioneControlloTraffico);
				
			}catch(Exception e){
				throw new PolicyException(e.getMessage(),e);
			}
			finally{
				if(f!=null) {
					try{
						java.nio.file.Files.deleteIfExists(f.toPath());
					}catch(Exception eClose){
						// ignore
					}
				}
			}

		}finally {
			this.lock.release(slock, "initialize");
		}
	}
	
	/** Policy in corso di ricostruzione durante il ripristino dell'immagine. */
	private static final class PolicyInRipristino {
		private final String idActivePolicy;
		private ConfigurazionePolicy configurazionePolicy;
		private AttivazionePolicy attivazionePolicy;
		private final Map<IDUnivocoGroupByPolicy, DatiCollezionati> map = new HashMap<>();
		private IDUnivocoGroupByPolicy idDatiCollezionati;
		private boolean valida = true;
		private PolicyInRipristino(String idActivePolicy) {
			this.idActivePolicy = idActivePolicy;
		}
	}
	
	/**
	 * Ripristina le policy presenti nell'immagine salvata allo shutdown: una policy non ricostruibile (es. immagine incompleta)
	 * viene segnalata e non ripristinata, senza impedire il ripristino delle altre.
	 */
	private void ripristinaImmagine(File f, ConfigurazioneControlloTraffico configurazioneControlloTraffico) throws Exception {
		
		// Leggo Struttura ZIP
		ZipFile zipFile = null;
		try {
			zipFile = new ZipFile(f);
		}catch(Exception e) {
			this.log.error("Inizializzazione immagine ControlloTraffico precedente allo shutdown non ripristinabile, immagine corrotta: "+e.getMessage(),e);
			return;
		}
		
		try(ZipFile zip = zipFile){
			JaxbDeserializer deserializer = new JaxbDeserializer();
			String rootPackageDir = Costanti.OPENSPCOOP2_ARCHIVE_ROOT_DIR+File.separatorChar;
			
			PolicyInRipristino policy = null;
			Iterator<ZipEntry> it = ZipUtilities.entries(zip, true);
			while (it.hasNext()) {
				ZipEntry zipEntry = it.next();
				String entryName = ZipUtilities.operativeSystemConversion(zipEntry.getName());
				if(zipEntry.isDirectory()) {
					// directory
				}
				else if(entryName.startsWith(rootPackageDir+ZIP_POLICY_PREFIX) && entryName.endsWith(ZIP_POLICY_ID_ACTIVE_SUFFIX)){
					// inizio di una nuova policy: salvo la precedente
					addPolicyRipristinata(policy, configurazioneControlloTraffico);
					policy = new PolicyInRipristino(new String(readZipEntry(zip, zipEntry)));
				}
				else {
					readPolicyZipEntry(zip, zipEntry, entryName, rootPackageDir, policy, deserializer);
				}
			}
			addPolicyRipristinata(policy, configurazioneControlloTraffico);
		}
	}
	
	private static byte[] readZipEntry(ZipFile zip, ZipEntry zipEntry) throws Exception {
		try(InputStream is = zip.getInputStream(zipEntry)){
			return Utilities.getAsByteArray(is);
		}
	}
	
	private void readPolicyZipEntry(ZipFile zip, ZipEntry zipEntry, String entryName, String rootPackageDir,
			PolicyInRipristino policy, JaxbDeserializer deserializer) {
		if(policy==null) {
			this.log.error("["+this.type+"] Entry ["+entryName+"] dell'immagine ControlloTraffico non associata ad alcuna policy: ignorata");
			return;
		}
		if(!policy.valida) {
			return;
		}
		try {
			if(!entryName.startsWith(rootPackageDir+ZIP_POLICY_PREFIX)) {
				throw new PolicyException("Entry unknown");
			}
			byte[] content = readZipEntry(zip, zipEntry);
			if(entryName.endsWith(ZIP_POLICY_CONFIGURAZIONE_POLICY_SUFFIX)){
				policy.configurazionePolicy = deserializer.readConfigurazionePolicy(content);
			}
			else if(entryName.endsWith(ZIP_POLICY_ATTIVAZIONE_POLICY_SUFFIX)){
				policy.attivazionePolicy = deserializer.readAttivazionePolicy(content);
			}
			else if(entryName.endsWith(ZIP_POLICY_ID_DATI_COLLEZIONATI_POLICY_SUFFIX)){
				policy.idDatiCollezionati = IDUnivocoGroupByPolicy.deserialize( new String(content) );
			}
			else if(entryName.endsWith(ZIP_POLICY_DATI_COLLEZIONATI_POLICY_SUFFIX)){
				if(policy.idDatiCollezionati==null){
					throw new PolicyException("Identificativo di group by not found");
				}
				policy.map.put(policy.idDatiCollezionati, DatiCollezionati.deserialize( new String(content) ));
			}
			else {
				throw new PolicyException("Entry unknown");
			}
		}catch(Exception e) {
			this.log.error("["+this.type+"] Entry ["+entryName+"] dell'immagine ControlloTraffico non leggibile, la policy '"+policy.idActivePolicy+"' non viene ripristinata: "+e.getMessage(),e);
			policy.valida = false;
		}
	}
	
	private void addPolicyRipristinata(PolicyInRipristino policy, ConfigurazioneControlloTraffico configurazioneControlloTraffico) {
		if(policy==null || !policy.valida) {
			return;
		}
		try {
			this.mapActiveThreadsPolicy.put(policy.idActivePolicy, 
					this.buildPolicyGroupByActiveThreads(policy.configurazionePolicy, policy.attivazionePolicy, policy.map, configurazioneControlloTraffico));
		}catch(Exception e) {
			this.log.error("["+this.type+"] Policy '"+policy.idActivePolicy+"' presente nell'immagine ControlloTraffico non ripristinabile: "+e.getMessage(),e);
		}
	}
	
	@Override
	public void cleanOldActiveThreadsPolicy() throws PolicyException{
		SemaphoreLock slock =this.lock.acquireThrowRuntime("cleanOldActiveThreadsPolicy");
		try {
			if(this.mapActiveThreadsPolicy!=null && !this.mapActiveThreadsPolicy.isEmpty()) {
				for (String uniqueIdMap : this.mapActiveThreadsPolicy.keySet()) {
					for (PolicyGroupByActiveThreadsType tipo : GestorePolicyAttive.getTipiGestoriAttivi()) {
						if(!tipo.equals(this.type)) {
							/**System.out.println("======== RIPULISCO DALLA PARTENZA in '"+tipo+"' ["+uniqueIdMap+"] !!!");*/
							GestorePolicyAttive.getInstance(tipo).removeActiveThreadsPolicyUnsafe(uniqueIdMap);
						}
					}
				}
			}
		}catch(Exception e){
			throw new PolicyException(e.getMessage(),e);
		}	
		finally {
			this.lock.release(slock, "cleanOldActiveThreadsPolicy");
		}
	}
	
	private IPolicyGroupByActiveThreadsInMemory buildPolicyGroupByActiveThreads(ConfigurazionePolicy configurazionePolicy,
			AttivazionePolicy attivazionePolicy, Map<IDUnivocoGroupByPolicy, DatiCollezionati> map,
			ConfigurazioneControlloTraffico configurazioneControlloTraffico) throws Exception{
		
		if(configurazionePolicy==null){
			throw new PolicyException("ConfigurazionePolicy non presente");
		}
		if(attivazionePolicy==null){
			throw new PolicyException("AttivazionePolicy non presente");
		}
		if(configurazioneControlloTraffico==null){
			throw new PolicyException("ConfigurazioneControlloTraffico non presente");
		}
		
		ActivePolicy activePolicy = new ActivePolicy();
		activePolicy.setConfigurazioneControlloTraffico(configurazioneControlloTraffico);
		activePolicy.setConfigurazionePolicy(configurazionePolicy);
		activePolicy.setInstanceConfiguration(attivazionePolicy);
		activePolicy.setTipoRisorsaPolicy(TipoRisorsa.toEnumConstant(configurazionePolicy.getRisorsa(), true));		
		
		String uniqueIdMap = UniqueIdentifierUtilities.getUniqueId(activePolicy.getInstanceConfiguration());
		IPolicyGroupByActiveThreadsInMemory p = newPolicyGroupByActiveThreadsInMemory(activePolicy, uniqueIdMap,
				null, null);
		
		if(map!=null && map.size()>0){
			for (IDUnivocoGroupByPolicy id : map.keySet()) {
				map.get(id).initActiveRequestCounter();
			}
			p.initMap(map);
		}
		
		return p;
		
	}
	
	private IPolicyGroupByActiveThreadsInMemory newPolicyGroupByActiveThreadsInMemory(ActivePolicy activePolicy, String uniqueIdMap,
			DatiTransazione datiTransazione, Object state) throws PolicyException {
		switch (this.type) {
		case LOCAL:
			return new PolicyGroupByActiveThreads(activePolicy, this.type);
		case LOCAL_DIVIDED_BY_NODES:
			return new PolicyGroupByActiveThreads(activePolicy, this.type);
		case DATABASE:
			return new PolicyGroupByActiveThreadsDB(activePolicy, this.type, uniqueIdMap, 
					(state!=null && state instanceof IState) ? ((IState)state) : null, 
					datiTransazione!=null ? datiTransazione.getDominio() : null, 
				    datiTransazione!=null ? datiTransazione.getIdTransazione() : null);
		case HAZELCAST_LOCAL_CACHE:
			return new PolicyGroupByActiveThreadsDistributedLocalCache(activePolicy, uniqueIdMap, HazelcastManager.getInstance(this.type));
		case HAZELCAST_NEAR_CACHE:
			return new PolicyGroupByActiveThreadsDistributedNearCache(activePolicy, uniqueIdMap, HazelcastManager.getInstance(this.type));
		case HAZELCAST_NEAR_CACHE_UNSAFE_SYNC_MAP:
			return new PolicyGroupByActiveThreadsDistributedNearCacheWithoutEntryProcessorPutSync(activePolicy, uniqueIdMap, HazelcastManager.getInstance(this.type));
		case HAZELCAST_NEAR_CACHE_UNSAFE_ASYNC_MAP:
			return new PolicyGroupByActiveThreadsDistributedNearCacheWithoutEntryProcessorPutAsync(activePolicy, uniqueIdMap, HazelcastManager.getInstance(this.type));
		case HAZELCAST_MAP:
			return new PolicyGroupByActiveThreadsDistributedNoCache(activePolicy, uniqueIdMap, HazelcastManager.getInstance(this.type));
		case HAZELCAST_REPLICATED_MAP:
			return new PolicyGroupByActiveThreadsDistributedReplicatedMap(activePolicy, uniqueIdMap, HazelcastManager.getInstance(this.type));
  	  	case HAZELCAST_PNCOUNTER:
  	  	case HAZELCAST_ATOMIC_LONG:
  	  	case HAZELCAST_ATOMIC_LONG_ASYNC:
  	  	case REDISSON_ATOMIC_LONG:
  	  	case REDISSON_LONGADDER:
  	  		 BuilderDatiCollezionatiDistributed builder = BuilderDatiCollezionatiDistributed.getBuilder(this.type);
  	  		 if(this.useCountersWithLock) {
  	  			 return new PolicyGroupByActiveThreadsDistributedCountersWithLock(activePolicy, uniqueIdMap,  builder);
  	  		 }
  	  		 else {
  	  			 return new PolicyGroupByActiveThreadsDistributedCounters(activePolicy, uniqueIdMap,  builder);
  	  		 }
		case REDISSON_MAP:
			
			boolean throwInitializingException = true;
			RedissonClient redissonClient = null;
			try {
				redissonClient = RedissonManager.getRedissonClient(throwInitializingException);
			}catch(Exception e) {
				throw new PolicyException(e.getMessage(),e);
			}
			
			return new PolicyGroupByActiveThreadsDistributedRedis(activePolicy, uniqueIdMap, redissonClient);
		}
		throw new PolicyException("Unsupported type '"+this.type+"'");
	}

}


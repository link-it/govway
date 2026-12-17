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

package org.openspcoop2.utils.certificate.hsm;

import java.io.File;
import java.io.Serializable;
import java.security.Provider;
import java.security.Security;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.KeyStore;
import org.slf4j.Logger;

/**
 * HSMKeystore
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HSMKeystore implements Serializable {

	/**
	 * 
	 */
	private static final long serialVersionUID = -3572589461109860459L;

	/** Lock privato per la registrazione dei provider indicati con 'provider.class' (SEI CERT LCK00-J) */
	private static final Object REGISTER_LOCK = new Object();

	private transient Boolean uniqueProviderInstance;
	private transient Provider providerInstance;
		
	private String id;

	private String provider;
	private String providerClass;
	private boolean providerAdd = false;
	private String configFile;
	private String config;
	private String pin;
	private String keystoreTypeLabel;
	private String keystoreType;
	private boolean usableAsTrustStore = false;
	private boolean usableAsSecretKeyStore = false;
	
	protected HSMKeystore(String id, Properties p, Logger log, boolean accessKeystore) throws UtilsException {
		this.id = id;
		
		if(p==null || p.isEmpty()) {
			log.error("Properties is null");
		}
		
		String prefix = "Property '"+HSMCostanti.PROPERTY_PREFIX+id;
		String uncorrect = "' uncorrect: ";
		
		if(p==null || p.isEmpty()) {
			throw new UtilsException("Properties '"+HSMCostanti.PROPERTY_PREFIX+id+".*' undefined");
		}
		
		this.provider = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_PROVIDER, accessKeystore);	
		
		this.providerClass = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CLASS, false);
		
		String tmp = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_PROVIDER_ADD, false);
		if(tmp!=null) {
			try {
				this.providerAdd = Boolean.parseBoolean(tmp);
			}catch(Exception e) {
				throw new UtilsException(prefix+"."+HSMCostanti.PROPERTY_SUFFIX_PROVIDER_ADD+uncorrect+e.getMessage(),e);
			}
		}
		
		this.configFile = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG_FILE, false);
		this.config = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG, false);
		
		this.pin = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_PIN, accessKeystore);
		
		this.keystoreType = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_KEYSTORE_TYPE, accessKeystore);	
		this.keystoreTypeLabel = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_KEYSTORE_TYPE_LABEL, true);
		
		tmp = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_USABLE_AS_TRUST_STORE, false);
		if(tmp!=null) {
			try {
				this.usableAsTrustStore = Boolean.parseBoolean(tmp);
			}catch(Exception e) {
				throw new UtilsException(prefix+"."+HSMCostanti.PROPERTY_SUFFIX_USABLE_AS_TRUST_STORE+uncorrect+e.getMessage(),e);
			}
		}
		
		tmp = getProperty(id, p, HSMCostanti.PROPERTY_SUFFIX_USABLE_AS_SECRET_KEY_STORE, false);
		if(tmp!=null) {
			try {
				this.usableAsSecretKeyStore = Boolean.parseBoolean(tmp);
			}catch(Exception e) {
				throw new UtilsException(prefix+"."+HSMCostanti.PROPERTY_SUFFIX_USABLE_AS_SECRET_KEY_STORE+uncorrect+e.getMessage(),e);
			}
		}
	}

	private static String getProperty(String id, Properties p, String name, boolean required) throws UtilsException {
		String tmp = p.getProperty(name);
		if(tmp!=null) {
			return tmp.trim();
		}
		else {
			if(required) {
				throw new UtilsException("Property '"+HSMCostanti.PROPERTY_PREFIX+id+"."+name+"' notFound");
			}
			return null;
		}
	}
	
	public String getId() {
		return this.id;
	}
	
	public String getProvider() {
		return this.provider;
	}

	public String getProviderClass() {
		return this.providerClass;
	}

	public boolean isProviderAdd() {
		return this.providerAdd;
	}

	public String getConfigFile() {
		return this.configFile;
	}

	public String getConfig() {
		return this.config;
	}

	public String getKeystoreTypeLabel() {
		return this.keystoreTypeLabel;
	}

	public String getKeystoreType() {
		return this.keystoreType;
	}	
	
	public String getPrefixForLog() {
		return "[Keystore '"+this.getId()+"' type:"+this.getKeystoreTypeLabel()+"] ";
	}
	
	// ******* Keystore engine ********
	
	public void init(Logger log, boolean uniqueProviderInstance) throws UtilsException {
		if(this.uniqueProviderInstance==null) {
			initInstance(log, uniqueProviderInstance);
		}
	}
	private synchronized void initInstance(Logger log, boolean uniqueProviderInstance) throws UtilsException {
		if(this.uniqueProviderInstance==null) {
			registerProviderClass(log);
			Provider providerNew = newProviderInstance();
			if(this.isProviderAdd()) {
				Provider providerCheck = null;
				try {
					providerCheck = Security.getProvider(providerNew.getName());
				}catch(Throwable t) {
					// ignore
				}
				if(providerCheck==null) {
					Security.addProvider(providerNew);
					String d = "Registered provider: "+providerNew.getName();
					log.info(d);
				}
				else {
					String d = "Loaded provider (not registered, already exists): "+providerNew.getName();
					log.info(d);
				}
			}
			else {
				String d = "Loaded provider: "+providerNew.getName();
				log.info(d);
			}
			
			this.uniqueProviderInstance = uniqueProviderInstance;
			if(this.uniqueProviderInstance!=null && this.uniqueProviderInstance.booleanValue()) {
				this.providerInstance = providerNew;
			}
		}
	}
	/**
	 * Se indicata 'provider.class' e il provider non è registrato nella JVM (es. provider JCA non presente in java.security),
	 * la classe viene istanziata e registrata in fondo alla lista: i provider già presenti restano preferiti per le
	 * operazioni sulle chiavi software.
	 */
	private void registerProviderClass(Logger log) throws UtilsException {
		if(this.providerClass==null || Security.getProvider(this.getProvider())!=null) {
			return;
		}
		String prefix = this.getPrefixForLog();
		Object o = null;
		try {
			o = Class.forName(this.providerClass).getDeclaredConstructor().newInstance();
		}catch(ReflectiveOperationException | LinkageError e) {
			throw new UtilsException(prefix+"Provider class '"+this.providerClass+"' cannot be instantiated: "+e.getMessage(),e);
		}
		if(!(o instanceof Provider)) {
			throw new UtilsException(prefix+"Class '"+this.providerClass+"' is not a "+Provider.class.getName());
		}
		Provider p = (Provider) o;
		if(!this.getProvider().equals(p.getName())) {
			throw new UtilsException(prefix+"Provider class '"+this.providerClass+"' has name '"+p.getName()+"', expected '"+this.getProvider()+"'");
		}
		synchronized (REGISTER_LOCK) {
			if(Security.getProvider(p.getName())==null) {
				Security.addProvider(p);
				String d = prefix+"Registered provider class: "+this.providerClass+" (name: "+p.getName()+")";
				log.info(d);
			}
		}
	}
	private Provider newProviderInstance() throws UtilsException{
		Provider providerNew = Security.getProvider(this.getProvider());
		String prefix = this.getPrefixForLog();
		if(providerNew==null) {
			throw new UtilsException(prefix+"Provider '"+this.getProvider()+"' not registered (use '"+HSMCostanti.PROPERTY_PREFIX+this.getId()+"."+HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CLASS+"' or java.security)");
		}
		if(this.getConfigFile()!=null) {
			File f = new File(this.getConfigFile());
			if(!f.exists()) {
				throw new UtilsException(prefix+"Configuration file '"+f.getAbsolutePath()+"' not exists");
			}
			else {
				if(!f.canRead()) {
					throw new UtilsException(prefix+"Configuration file '"+f.getAbsolutePath()+"' cannot read");
				}
			}
			providerNew = providerNew.configure(this.getConfigFile());
		}
		else if(this.getConfig()!=null) {
			providerNew = providerNew.configure(this.getConfig());
		}
		return providerNew;
	}
	
	public KeyStore getInstance() throws UtilsException {
		String prefix = this.getPrefixForLog();
		
		Provider providerInstanceGet = null;
		if(this.uniqueProviderInstance==null) {
			throw new UtilsException(prefix+"Provider not initialized");
		}
		if(this.uniqueProviderInstance.booleanValue()) {
			if(this.providerInstance==null) {
				throw new UtilsException(prefix+"Provider not initialized");
			}
			providerInstanceGet = this.providerInstance;
		}
		else {
			providerInstanceGet = newProviderInstance();
		}
		
		java.security.KeyStore hsmKeyStore = null;
		try {
			hsmKeyStore = java.security.KeyStore.getInstance(this.keystoreType, providerInstanceGet);
			hsmKeyStore.load(null, this.pin.toCharArray());
		}catch(Throwable t) {
			throw new UtilsException(prefix+t.getMessage(),t);
		}
		return new KeyStore(hsmKeyStore, true);
	}
	
	public boolean isUsableAsTrustStore() {
		return this.usableAsTrustStore;
	}
	public boolean isUsableAsSecretKeyStore() {
		return this.usableAsSecretKeyStore;
	}
}

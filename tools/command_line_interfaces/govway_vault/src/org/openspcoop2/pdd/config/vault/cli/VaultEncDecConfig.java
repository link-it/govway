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
package org.openspcoop2.pdd.config.vault.cli;

import java.io.File;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.core.commons.CoreException;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKConfig;
import org.openspcoop2.utils.certificate.byok.BYOKCostanti;
import org.openspcoop2.utils.certificate.byok.BYOKEncryptionMode;
import org.openspcoop2.utils.certificate.byok.BYOKManager;

/**
* VaultEncDecConfig
*
* @author Poli Andrea (apoli@link.it)
* @author $Author$
* @version $Rev$, $Date$
*/
public class VaultEncDecConfig {
	
	public static final String SYSTEM_IN="-system_in";
	public static final String SYSTEM_OUT="-system_out";
	
	public static final String FILE_IN="-file_in";
	public static final String FILE_OUT="-file_out";
	
	public static final String SECURITY="-sec";
	public static final String KMS="-kms";
	public static final String KSM_DEPRECATED="-ksm";
	
	/** Encryption context aggiuntivo per la cifratura con un KMS 'aws-kms' (es. -context=ente=comune-x,uso=keystore) */
	public static final String CONTEXT="-context";
	private static final String CONTEXT_SEPARATOR=",";
	private static final String CONTEXT_KEY_VALUE_SEPARATOR="=";
	private static final String CONTEXT_OPTION_PREFIX="(option '"+CONTEXT+"'";
	private static final String CONTEXT_OPTION_ERROR="Option '"+CONTEXT+"' usable only ";
		
	public static String getUsage() {
		return SYSTEM_IN+"|"+FILE_IN+"=text|path "+SYSTEM_OUT+"|"+FILE_OUT+"=path ["+SECURITY+"|"+KMS+"=id] ["+CONTEXT+"=key=value[,key=value]*]";
	}
	
	private static final String UNKNOW_OPTION = "(unknown option '";
	
	private boolean encodingMode = false;
	
	private boolean inSystemMode = false;
	private String inText = null;
	private boolean inFileMode = false;
	private String inFilePath = null;
		
	private boolean outSystemMode = false;
	private boolean outFileMode = false;
	private String outFilePath = null;
	
	private boolean securityMode = true; // default
	private boolean kmsMode = false;
	private String id= null;
	
	private Map<String, String> context = null;
	
	public VaultEncDecConfig(String[] args, String utilizzoErrato, boolean encodingMode) throws CoreException{
		if(args.length<2 || args[0]==null || args[1]==null) {
			throw new CoreException(utilizzoErrato);
		}
			
		this.encodingMode = encodingMode;
		
		parseFirstArgument(args, utilizzoErrato);
		parseSecondArgument(args, utilizzoErrato);
		
		if(args.length>2 && args[2]!=null) {
			parseThirdArgument(args, utilizzoErrato);
		}
		
		if(args.length>3 && args[3]!=null) {
			parseFourthArgument(args, utilizzoErrato);
		}
		
		if(args.length>4) {
			throw new CoreException("(too many params) "+utilizzoErrato);
		}
	}
	
	private void parseFirstArgument(String[] args, String utilizzoErrato) throws CoreException {
		if(!(args[0].contains("="))) {
			throw new CoreException("(= not found in first param '"+args[0]+"') "+utilizzoErrato);
		}
		else {
			if(args[0].startsWith(SYSTEM_IN+"=") && args[0].length()>(SYSTEM_IN+"=").length()) {
				this.inSystemMode=true;
				this.inText = args[0].substring((SYSTEM_IN+"=").length());
			}
			else if(args[0].startsWith(FILE_IN+"=") && args[0].length()>(FILE_IN+"=").length()) {
				parseFirstArgumentFile(args, utilizzoErrato);
			}
			else {
				throw new CoreException(UNKNOW_OPTION+args[0]+"') "+utilizzoErrato);
			}
		}
	}
	private void parseFirstArgumentFile(String[] args, String utilizzoErrato) throws CoreException {
		this.inFileMode=true;
		this.inFilePath = args[0].substring((FILE_IN+"=").length());
		
		File fFilePath = new File(this.inFilePath);
		String prefix = "(File '"+fFilePath.getAbsolutePath()+"' ";
		if(!fFilePath.exists()) {
			throw new CoreException(prefix+"not exists) "+utilizzoErrato);
		}
		if(!fFilePath.canRead()) {
			throw new CoreException(prefix+"cannot read) "+utilizzoErrato);
		}
		if(!fFilePath.isFile()) {
			throw new CoreException(prefix+"is not a file) "+utilizzoErrato);
		}
	}
	
	private void parseSecondArgument(String[] args, String utilizzoErrato) throws CoreException {
		if(!(args[1].contains("="))) {
			if(SYSTEM_OUT.equals(args[1])) {
				this.outSystemMode=true;
			}
			else {
				throw new CoreException("(= not found in second param '"+args[1]+"') "+utilizzoErrato);
			}
		}
		else {
			if(args[1].startsWith(FILE_OUT+"=") && args[1].length()>(FILE_OUT+"=").length()) {
				this.outFileMode=true;
				this.outFilePath = args[1].substring((FILE_OUT+"=").length());
				
				File fFilePath = new File(this.outFilePath);
				String prefix = "(File '"+fFilePath.getAbsolutePath()+"' ";
				if(fFilePath.exists()) {
					throw new CoreException(prefix+"already exists) "+utilizzoErrato);
				}
			}
			else {
				throw new CoreException(UNKNOW_OPTION+args[1]+"') "+utilizzoErrato);
			}
		}
	}
	
	private void parseThirdArgument(String[] args, String utilizzoErrato) throws CoreException {
		if(args[2].startsWith(CONTEXT+"=")) {
			throw new CoreException(CONTEXT_OPTION_PREFIX+" requires '"+KMS+"=id' as third param) "+utilizzoErrato);
		}
		if(!(args[2].contains("="))) {
			throw new CoreException("(= not found in third param '"+args[2]+"') "+utilizzoErrato);
		}
		else {
			if(args[2].startsWith(SECURITY+"=") && args[2].length()>(SECURITY+"=").length()) {
				this.securityMode=true;
				this.id = args[2].substring((SECURITY+"=").length());
			}
			else if(args[2].startsWith(KMS+"=") && args[2].length()>(KMS+"=").length()) {
				this.securityMode=false;
				this.kmsMode=true;
				this.id = args[2].substring((KMS+"=").length());
			}
			else if(args[2].startsWith(KSM_DEPRECATED+"=") && args[2].length()>(KSM_DEPRECATED+"=").length()) {
				this.securityMode=false;
				this.kmsMode=true;
				this.id = args[2].substring((KSM_DEPRECATED+"=").length());
			}
			else {
				throw new CoreException(UNKNOW_OPTION+args[2]+"') "+utilizzoErrato);
			}
		}
	}
	
	private void parseFourthArgument(String[] args, String utilizzoErrato) throws CoreException {
		if(!args[3].startsWith(CONTEXT+"=") || args[3].length()<=(CONTEXT+"=").length()) {
			throw new CoreException(UNKNOW_OPTION+args[3]+"') "+utilizzoErrato);
		}
		this.context = parseContext(args[3].substring((CONTEXT+"=").length()), utilizzoErrato);
	}
	static Map<String, String> parseContext(String value, String utilizzoErrato) throws CoreException {
		Map<String, String> map = new TreeMap<>();
		for (String pair : value.split(CONTEXT_SEPARATOR, -1)) {
			int index = pair.indexOf(CONTEXT_KEY_VALUE_SEPARATOR);
			String key = index>0 ? pair.substring(0, index).trim() : "";
			String v = index>0 ? pair.substring(index+1).trim() : "";
			if(key.isEmpty() || v.isEmpty()) {
				throw new CoreException(CONTEXT_OPTION_PREFIX+": 'key=value' expected, found '"+pair+"') "+utilizzoErrato);
			}
			if(map.put(key, v)!=null) {
				throw new CoreException(CONTEXT_OPTION_PREFIX+": key '"+key+"' duplicated) "+utilizzoErrato);
			}
		}
		return Collections.unmodifiableMap(map);
	}
	
	public boolean isEncode() {
		return this.encodingMode;
	}

	public boolean isInSystemMode() {
		return this.inSystemMode;
	}

	public String getInText() {
		return this.inText;
	}

	public boolean isInFileMode() {
		return this.inFileMode;
	}

	public String getInFilePath() {
		return this.inFilePath;
	}

	public boolean isOutSystemMode() {
		return this.outSystemMode;
	}

	public boolean isOutFileMode() {
		return this.outFileMode;
	}

	public String getOutFilePath() {
		return this.outFilePath;
	}	

	public boolean isSecurityMode() {
		return this.securityMode;
	}

	public boolean isKmsMode() {
		return this.kmsMode;
	}

	public String getId() {
		return this.id;
	}
	
	/** Encryption context aggiuntivo (opzione '-context'), null se non indicato */
	public Map<String, String> getContext() {
		return this.context;
	}
	
	public void validate(BYOKManager byokManager) throws CoreException {
		
		String kmsPrefix = "Kms '";
		
		if(this.securityMode){
			validateSecurityMode(byokManager);
		}
		if(this.kmsMode && !byokManager.existsKMSConfigByType(this.id)) {
			throw new CoreException(kmsPrefix+this.id+"' not exists");
		}
		else if(this.kmsMode && !this.encodingMode && !byokManager.getUnwrapTypes().contains(this.id)) {
			throw new CoreException(kmsPrefix+this.id+"' unusable for unwrap operation");
		}
		else if(this.kmsMode && this.encodingMode && !byokManager.getWrapTypes().contains(this.id)) {
			throw new CoreException(kmsPrefix+this.id+"' unusable for wrap operation");
		}
		
		if(this.context!=null) {
			validateContext(byokManager, kmsPrefix);
		}
	}
	private void validateContext(BYOKManager byokManager, String kmsPrefix) throws CoreException {
		if(!this.kmsMode) {
			throw new CoreException(CONTEXT_OPTION_ERROR+"with '"+KMS+"=id'");
		}
		// il context è registrato nel contenuto cifrato: in decifratura viene letto da lì
		if(!this.encodingMode) {
			throw new CoreException(CONTEXT_OPTION_ERROR+"for encrypt operation (in decrypt the context is read from the encrypted content)");
		}
		BYOKConfig config = null;
		try {
			config = byokManager.getKMSConfigByType(this.id);
		}catch(UtilsException e) {
			throw new CoreException(e.getMessage(),e);
		}
		if(!BYOKEncryptionMode.AWS_KMS.equals(config.getEncryptionMode())) {
			throw new CoreException(CONTEXT_OPTION_ERROR+"with a kms in '"+BYOKCostanti.PROPERTY_ENCRYPTION_MODE_AWS_KMS+"' encryption mode ("+kmsPrefix+this.id+"' is '"+config.getEncryptionMode()+"')");
		}
	}
	public void validateSecurityMode(BYOKManager byokManager) throws CoreException {
		String policy = this.id;
		if(policy==null || StringUtils.isEmpty(policy)) {
			policy = BYOKManager.getSecurityRemoteEngineGovWayPolicy();
		}
		if(policy==null || StringUtils.isEmpty(policy)) {
			policy = BYOKManager.getSecurityEngineGovWayPolicy();
		}
		if(policy==null || StringUtils.isEmpty(policy)) {
			throw new CoreException("Security policy default undefined (BYOK Disabled?)");
		}
		if(!byokManager.existsSecurityEngineByType(policy)) {
			throw new CoreException("Security policy '"+policy+"' not found");
		}
	}
}

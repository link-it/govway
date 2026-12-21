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
package org.openspcoop2.web.monitor.core.bean;

import java.io.IOException;
import java.sql.Connection;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import javax.faces.application.FacesMessage;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.event.ActionEvent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.core.commons.search.IdSoggetto;
import org.openspcoop2.core.commons.search.Soggetto;
import org.openspcoop2.core.commons.search.constants.TipoPdD;
import org.openspcoop2.core.config.Configurazione;
import org.openspcoop2.core.id.IDSoggetto;
import org.openspcoop2.generic_project.exception.NotFoundException;
import org.openspcoop2.generic_project.exception.ServiceException;
import org.openspcoop2.generic_project.utils.ServiceManagerProperties;
import org.openspcoop2.protocol.engine.ProtocolFactoryManager;
import org.openspcoop2.protocol.engine.utils.NamingUtils;
import org.openspcoop2.protocol.sdk.IProtocolFactory;
import org.openspcoop2.protocol.sdk.ProtocolException;
import org.openspcoop2.protocol.utils.ProtocolUtils;
import org.openspcoop2.utils.IVersionInfo;
import org.openspcoop2.utils.Semaphore;
import org.openspcoop2.utils.SemaphoreLock;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.crypt.PasswordVerifier;
import org.openspcoop2.utils.oauth2.OAuth2Costanti;
import org.openspcoop2.utils.oauth2.OAuth2Utilities;
import org.openspcoop2.utils.resources.MapReader;
import org.openspcoop2.web.lib.mvc.ServletUtils;
import org.openspcoop2.web.lib.mvc.login.LoginException;
import org.openspcoop2.web.lib.users.DriverUsersDBException;
import org.openspcoop2.web.lib.users.dao.RicercaUtente;
import org.openspcoop2.web.lib.users.dao.Stato;
import org.openspcoop2.web.lib.users.dao.User;
import org.openspcoop2.web.monitor.core.constants.Costanti;
import org.openspcoop2.web.monitor.core.core.PddMonitorProperties;
import org.openspcoop2.web.monitor.core.core.Utility;
import org.openspcoop2.web.monitor.core.core.Utils;
import org.openspcoop2.web.monitor.core.dao.DBLoginDAO;
import org.openspcoop2.web.monitor.core.dao.RicercheUtenteService;
import org.openspcoop2.web.monitor.core.exception.UserInvalidException;
import org.openspcoop2.web.monitor.core.filters.ContentAuthorizationFilter;
import org.openspcoop2.web.monitor.core.filters.CsrfFilter;
import org.openspcoop2.web.monitor.core.filters.HeadersFilter;
import org.openspcoop2.web.monitor.core.logger.LoggerManager;
import org.openspcoop2.web.monitor.core.ricerche.ModuloRicerca;
import org.openspcoop2.web.monitor.core.ricerche.SalvaRicercaForm;
import org.openspcoop2.web.monitor.core.utils.DynamicPdDBeanUtils;
import org.openspcoop2.web.monitor.core.utils.MessageManager;
import org.openspcoop2.web.monitor.core.utils.MessageUtils;
import org.openspcoop2.web.monitor.core.utils.MonitorCoreAuditManager;
import org.slf4j.Logger;
import org.springframework.http.HttpStatus;

import jakarta.servlet.http.HttpServletResponse;

/****
 * LoginBean
 * 
 * @author Pintori Giuliano (pintori@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 *
 */
public class LoginBean extends AbstractLoginBean {

	private static final String ERROR_MSG_IL_SISTEMA_NON_RIESCE_AD_AUTENTICARE_L_UTENTE_0_UTENTE_NON_REGISTRATO = "Il sistema non riesce ad autenticare l''utente {0}: Utente non registrato.";
	private static final String ERROR_MSG_SI_E_VERIFICATO_UN_ERRORE_DURANTE_IL_LOGIN_IMPOSSIBILE_AUTENTICARE_L_UTENTE_0_1 = "Si e'' verificato un errore durante il login, impossibile autenticare l''utente {0}: {1}";
	private static final String ERROR_MSG_SI_E_VERIFICATO_UN_ERRORE_DURANTE_IL_LOGIN_IMPOSSIBILE_AUTENTICARE_L_UTENTE_0 = "Si e'' verificato un errore durante il login, impossibile autenticare l''utente {0}.";
	private static final String ERROR_MSG_IL_SISTEMA_NON_RIESCE_AD_AUTENTICARE_L_UTENTE_0_USERNAME_O_PASSWORD_NON_VALIDI = "Il sistema non riesce ad autenticare l''utente {0}: Username o password non validi.";
	public static final String SEMAPHORE_GET_WIDTH_VOCI_MENU_SOGGETTO = "getWidthVociMenuSoggetto";
	public static final String SEMAPHORE_GET_VOCI_MENU_SOGGETTO = "getVociMenuSoggetto";
	public static final String SEMAPHORE_GET_VOCI_MENU_MODALITA = "getVociMenuModalita";
	private static final String SEMAPHORE_GET_WIDTH_VOCI_MENU_MODALITA = "getWidthVociMenuModalita";

	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	private transient Logger log = LoggerManager.getPddMonitorCoreLogger();

	private String loginErrorMessage = null;

	private volatile boolean showLogout = true;

	private String logoutDestinazione = null;

	private String logoHeaderImage = null;
	private String logoHeaderTitolo = null;
	private String logoHeaderLink = null;
	private String title = null;
	private volatile boolean showExtendedInfo = false;

	private String modalita = null;
	private Boolean visualizzaMenuModalita = null;
	private Boolean visualizzaSezioneModalita = null;
	private List<MenuModalitaItem> vociMenuModalita = null;
	private transient Semaphore vociMenuModalitaSemaphore = new Semaphore("LoginBean.vociMenuModalita");
	
	private String soggettoPddMonitor = null;
	private Boolean visualizzaMenuSoggetto = null;
	private Boolean visualizzaSezioneSoggetto = null;
	private List<MenuModalitaItem> vociMenuSoggetto = null;
	private transient Semaphore vociMenuSoggettoSemaphore = new Semaphore("LoginBean.vociMenuSoggetto");
	private Boolean visualizzaLinkSelezioneSoggetto = null;
	
	private Configurazione configurazioneGenerale = null;
	
	private IVersionInfo vInfo;
	// titolo scomposto per poter colorare il solo suffisso (avviso) nell'header
	private String titleBase;
	private String titleSuffix;
	private String titleSeverityClass;
	// popup post-login: true quando c'e' un popup da mostrare e non ancora chiuso dall'utente
	// volatile: il bean e' di sessione e puo' essere letto/scritto da richieste concorrenti su thread diversi
	private volatile boolean licensePopupPending;
	private List<String> listaNomiGruppi = null;
	private List<Soggetto> listaSoggettiDisponibiliUtente = null;
	private Boolean showFiltroSoggettoLocale = null;
	
	private PasswordVerifier passwordVerifier = null;
	private String userToUpdate = null;
	
	private boolean checkPasswordExpire = false;
	
	private boolean salvaModificheProfiloSuDB = false;
	
	private Properties loginProperties = null;
	private boolean loginApplication = false;
	private boolean loginOAuth2Enabled = false;

	private Map<String, String> filtersErrorMsg;
	private Map<String, Integer> filtersErrorStatus;

	private transient SalvaRicercaForm salvaRicercaForm;
	
	public LoginBean(boolean initDao){
		super(initDao);
		this.caricaProperties();
	}

	public LoginBean(){
		super();
		this.caricaProperties();
	}

	public LoginBean(Connection con, boolean autoCommit, ServiceManagerProperties serviceManagerProperties, Logger log) {
		super(con,autoCommit,serviceManagerProperties,log);
		this.caricaProperties();
	}
	
	private void caricaProperties(){
		try {
			PddMonitorProperties pddMonitorProperties = PddMonitorProperties.getInstance(this.log);
			
			this.showLogout = pddMonitorProperties.isMostraButtonLogout();
			this.logoutDestinazione = pddMonitorProperties.getLogoutUrlDestinazione();

			this.setLogoHeaderImage(pddMonitorProperties.getLogoHeaderImage());
			this.setLogoHeaderLink(pddMonitorProperties.getLogoHeaderLink());
			this.setLogoHeaderTitolo(pddMonitorProperties.getLogoHeaderTitolo()); 
			this.setTitle(pddMonitorProperties.getPddMonitorTitle());
			this.setShowExtendedInfo(pddMonitorProperties.visualizzaPaginaAboutExtendedInfo());

			String utentiPasswordConfig = pddMonitorProperties.getUtentiPassword();

			if(utentiPasswordConfig!=null){
				this.passwordVerifier = new PasswordVerifier(utentiPasswordConfig);
				if(!this.passwordVerifier.existsRestrictionUpdate()){
					this.passwordVerifier = null;
				}
			}

			this.checkPasswordExpire = pddMonitorProperties.isCheckPasswordExpire(this.passwordVerifier);

			this.salvaModificheProfiloSuDB = pddMonitorProperties.isModificaProfiloUtenteDaLinkAggiornaDB();

			this.loginProperties = pddMonitorProperties.getLoginProperties();

			this.loginApplication = pddMonitorProperties.isLoginApplication(); 

			this.loginOAuth2Enabled = pddMonitorProperties.isLoginOAuth2Enabled();			

			this.salvaRicercaForm = new SalvaRicercaForm();

		} catch (Exception e) {
			this.log.error("Errore durante la configurazione del logout: " + e.getMessage(),e);
		}
	}

	@Override
	protected void init() {
		super.init();

		if(this.isInitDao()){
			this.setLoginDao(new DBLoginDAO());
			this.setRicercheUtenteService(new RicercheUtenteService());
		}
		
		this.filtersErrorMsg = new HashMap<>();
		this.filtersErrorStatus = new HashMap<>();
	}

	@Override
	public String login() {
		if(this.isApplicationLogin()){
			return loginApplicationEngine();
		}else{
			this.log.info("Verifico il ticket per l'utente [{}]", this.getUsername());
			this.loginErrorMessage = null;
			try{
				this.setLoggedUser(this.getLoginDao().loadUserByUsername(this.getUsername()));
				if(this.getLoggedUser() != null){
					this.setDettaglioUtente(this.getLoggedUser().getUtente());
					this.setModalita(this.getLoggedUser().getUtente().getProtocolloSelezionatoPddMonitor()); 
					this.setSoggettoPddMonitor(this.getLoggedUser().getUtente().getSoggettoSelezionatoPddMonitor());
					this.setLoggedIn(true);
					this.setvInfo(this.getLoginDao().readVersionInfo());
					this.log.info("Utente [{}] autenticato con successo", this.getUsername());
					return LoginBean.getOutcomeLoginSuccess(this.getLoggedUser().getUtente());
				}
			} catch (ServiceException | UtilsException e) {
				this.loginErrorMessage = MessageFormat.format(ERROR_MSG_SI_E_VERIFICATO_UN_ERRORE_DURANTE_IL_LOGIN_IMPOSSIBILE_AUTENTICARE_L_UTENTE_0, this.getUsername()); 
				this.log.error(this.loginErrorMessage);
				return Costanti.OUTCOME_LOGIN_ERROR;
			} catch (NotFoundException e) {
				this.loginErrorMessage = MessageFormat.format(ERROR_MSG_IL_SISTEMA_NON_RIESCE_AD_AUTENTICARE_L_UTENTE_0_UTENTE_NON_REGISTRATO, this.getUsername());
				this.log.debug(this.loginErrorMessage);
				return Costanti.OUTCOME_LOGIN;
			} catch (UserInvalidException e) {
				this.loginErrorMessage = MessageFormat.format(ERROR_MSG_SI_E_VERIFICATO_UN_ERRORE_DURANTE_IL_LOGIN_IMPOSSIBILE_AUTENTICARE_L_UTENTE_0_1, this.getUsername(), e.getMessage());
				this.log.debug(this.loginErrorMessage);
				return Costanti.OUTCOME_LOGIN_USER_INVALID;
			}
		}
		return Costanti.OUTCOME_LOGIN; 
	}

	public String loginApplicationEngine() {
		this.userToUpdate = null;

		if(null == this.getUsername() && this.getPwd() == null){
			return Costanti.OUTCOME_LOGIN;
		}

		// Annullo quanto letto sull'auditing
		MonitorCoreAuditManager.clearAuditManager();

		try{
			this.log.info("Verifico le credenziali per l'utente [{}]", this.getUsername());

			if(this.getLoginDao().login(this.getUsername(),this.getPwd())){

				// controllo validita' password
				UserDetailsBean loadUserByUsername = this.getLoginDao().loadUserByUsername(this.getUsername());

				// session fixation - recupera la nuova sessione
				ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
				HttpSession session = (HttpSession) ec.getSession(true);
				HttpServletRequest request = (HttpServletRequest) ec.getRequest();
				session = ServletUtils.sessionFixation(this.log, request, session);

				if(this.passwordVerifier != null && this.checkPasswordExpire) {
					User user = loadUserByUsername.getUtente();
					StringBuilder bfMotivazioneErrore = new StringBuilder();
					if(user.isCheckLastUpdatePassword() && this.passwordVerifier.isPasswordExpire(user.getLastUpdatePassword(), bfMotivazioneErrore)) {
						MessageUtils.addErrorMsg(bfMotivazioneErrore.toString());
						this.userToUpdate = this.getUsername();
						this.nuovoTokenCsrfListener(null); // genero un token csrf per l'operazione
						return "utentePasswordChange";
					}
				}

				this.setLoggedIn(true);
				this.setLoggedUser(loadUserByUsername);
				this.setDettaglioUtente(this.getLoggedUser().getUtente());
				this.setModalita(this.getLoggedUser().getUtente().getProtocolloSelezionatoPddMonitor());
				this.setSoggettoPddMonitor(this.getLoggedUser().getUtente().getSoggettoSelezionatoPddMonitor());
				this.setvInfo(this.getLoginDao().readVersionInfo());
				this.log.info("Utente [{}] autenticato con successo", this.getUsername());
				return LoginBean.getOutcomeLoginSuccess(this.getLoggedUser().getUtente());
			}else{
				MessageUtils.addErrorMsg(MessageFormat.format(ERROR_MSG_IL_SISTEMA_NON_RIESCE_AD_AUTENTICARE_L_UTENTE_0_USERNAME_O_PASSWORD_NON_VALIDI, this.getUsername()));
			}
		} catch (ServiceException | UtilsException e) {
			MessageUtils.addErrorMsg(MessageFormat.format(ERROR_MSG_SI_E_VERIFICATO_UN_ERRORE_DURANTE_IL_LOGIN_IMPOSSIBILE_AUTENTICARE_L_UTENTE_0, this.getUsername()));
		} catch (NotFoundException e) {
			MessageUtils.addErrorMsg(MessageFormat.format(ERROR_MSG_IL_SISTEMA_NON_RIESCE_AD_AUTENTICARE_L_UTENTE_0_USERNAME_O_PASSWORD_NON_VALIDI, this.getUsername()));
		} catch (UserInvalidException | LoginException e) {
			MessageUtils.addErrorMsg(MessageFormat.format(ERROR_MSG_SI_E_VERIFICATO_UN_ERRORE_DURANTE_IL_LOGIN_IMPOSSIBILE_AUTENTICARE_L_UTENTE_0_1, this.getUsername(), e.getMessage()));
		}
		return Costanti.OUTCOME_LOGIN; 
	}

	@Override
	public String logout() {

		try {
			ApplicationBean.getInstance().resetAllCache();
		}catch(Throwable t) {/* donothing */}

		String idToken = null;
		String oauth2LogoutUrl = this.loginProperties.getProperty(OAuth2Costanti.PROP_OAUTH2_LOGOUT_ENDPOINT);
		HttpServletRequest httpServletRequest = null;
		try{
			FacesContext fc = FacesContext.getCurrentInstance();
			httpServletRequest = (HttpServletRequest) fc.getExternalContext().getRequest();
			fc.getExternalContext().getSessionMap().put(org.openspcoop2.web.monitor.core.bean.AbstractLoginBean.LOGIN_BEAN_SESSION_ATTRIBUTE_NAME, null);
			HttpSession session = (HttpSession)fc.getExternalContext().getSession(false);
			idToken = (String) session.getAttribute(OAuth2Costanti.ATTRIBUTE_NAME_ID_TOKEN);
			session.setAttribute(org.openspcoop2.web.monitor.core.bean.AbstractLoginBean.LOGIN_BEAN_SESSION_ATTRIBUTE_NAME, null);
			// Non serve fare sessionFixation prima dell'invalidate, la sessione viene comunque invalidata
			session.invalidate();
		}catch(Exception e){
			this.log.error("Si e' verificato un errore durante il logout: "+ e.getMessage(), e);
		}

		try{
			if(idToken != null && oauth2LogoutUrl != null) {
				// preparazione dei parametri
				String redirPageUrl = StringUtils.isNotEmpty(this.logoutDestinazione) ? 
						this.logoutDestinazione : Utility.buildInternalRedirectUrl(httpServletRequest, "/public/login.jsf"); // equivalente della chiamata normale


				String logoutUrl = OAuth2Utilities.creaUrlLogout(idToken, oauth2LogoutUrl, redirPageUrl);

				// se mi sono loggato con oauth2 e la configurazione oauth2 prevede un logoutUrl
				FacesContext fc = FacesContext.getCurrentInstance();
				ExternalContext externalContext = fc.getExternalContext();
				externalContext.redirect(logoutUrl);
				fc.responseComplete();
				return null;
			}
		} catch (IOException e) {
			this.log.error("Si e' verificato un errore durante il logout verso l'oauth2 logoutUrl: " + e.getMessage(), e);
		}

		if(StringUtils.isEmpty(this.logoutDestinazione) 
				||
				(this.loginApplication && (idToken == null))
		){
			if(this.isApplicationLogin()) {
				return Costanti.OUTCOME_LOGIN;
			} else 
				return Costanti.OUTCOME_LOGOUT_AS;
		}else {
			try{
				FacesContext fc = FacesContext.getCurrentInstance();
				ExternalContext externalContext = fc.getExternalContext();
				externalContext.redirect(this.logoutDestinazione);
				fc.responseComplete();
			}catch(Exception e ){
				this.log.error("Si e' verificato un errore durante il logout verso un url custom: "+ e.getMessage(), e);
			}
			return null;
		}

	}

	public static String getOutcomeLoginSuccess(User user) {
		String homePage = null;
		for (Stato stato : user.getStati()) {
			if(stato.getOggetto().equals(Costanti.OGGETTO_STATO_UTENTE_HOME_PAGE)) {		
				homePage = Utils.extractValoreStato(stato.getStato());
				break;
			}
		}

		if(homePage != null) {
			if(homePage.equals(Costanti.VALUE_PARAMETRO_UTENTI_HOME_PAGE_MONITORAGGIO_STATISTICHE)) {
				return Costanti.OUTCOME_LOGIN_SUCCESS;
			}
			else if(homePage.equals(Costanti.VALUE_PARAMETRO_UTENTI_HOME_PAGE_MONITORAGGIO_TRANSAZIONI)) {
				return Costanti.OUTCOME_TRANSAZIONI_START;
			}
			else if(homePage.equals(Costanti.VALUE_PARAMETRO_UTENTI_HOME_PAGE_MONITORAGGIO_CONFIGURAZIONI_GENERALI)) {
				return Costanti.OUTCOME_CONFIGURAZIONI_GENERALI;
			}
		}

		return Costanti.OUTCOME_TRANSAZIONI_START;

	}


	public Soggetto getSoggetto(IdSoggetto idSog){
		String key = idSog.getTipo() + "/" + idSog.getNome();
		if(!this.getMapSoggetti().containsKey(key)) {
			this.getMapSoggetti().put(key, this.loginDao.getSoggetto(idSog));
		}

		return this.getMapSoggetti().get(key);
	}

	public List<String> getIdentificativiPorta(User user){
		List<String> lst = new ArrayList<>();

		for (IDSoggetto idSog : user.getSoggetti()) {
			IdSoggetto idsoggetto = new IdSoggetto();
			idsoggetto.setNome(idSog.getNome());
			idsoggetto.setTipo(idSog.getTipo());
			Soggetto s = this.getSoggetto(idsoggetto);

			lst.add(s.getIdentificativoPorta());
		}

		return lst;
	}

	public User getUtente(){
		return this.getDettaglioUtente();
	}

	public String getLoginErrorMessage() {
		return this.loginErrorMessage;
	}

	public void setLoginErrorMessage(String loginErrorMessage) {
		this.loginErrorMessage = loginErrorMessage;
	}

	@Override
	public void logoutListener(ActionEvent ae) {
		/* donothing */
	}

	public boolean isShowLogout() {
		return this.showLogout;
	}

	public void setShowLogout(boolean showLogout) {
		this.showLogout = showLogout;
	}

	public int getColonneUserInfo() {
		if(this.colonneUserInfo == null) {
			// visualizzazione icona stato (spostata a sx)
			int v1 = 0; //(admin || operatore) ? 1 : 0

			//2 visualizzazione modalita'
			int v2 = this.isVisualizzaSezioneModalita() ? 1 : 0;

			//3 visualizzazione tendina selezione soggetto'
			int v3 = this.isVisualizzaSezioneSoggetto() ? 1 : 0;

			// numero colonne = profiloutente+modalita+statopdd+soggetto
			this.colonneUserInfo = 1 + v1 + v2 + v3;
		}
		return this.colonneUserInfo;
	}

	public void setColonneUserInfo(int colonneUserInfo) {
		this.colonneUserInfo = colonneUserInfo;
	}

	private Integer colonneUserInfo = null;

	public String getLogoHeaderImage() {
		return this.logoHeaderImage;
	}

	public void setLogoHeaderImage(String logoHeaderImage) {
		this.logoHeaderImage = logoHeaderImage;
	}

	public String getLogoHeaderTitolo() {
		return this.logoHeaderTitolo;
	}

	public void setLogoHeaderTitolo(String logoHeaderTitolo) {
		this.logoHeaderTitolo = logoHeaderTitolo;
	}

	public String getLogoHeaderLink() {
		return this.logoHeaderLink;
	}

	public void setLogoHeaderLink(String logoHeaderLink) {
		this.logoHeaderLink = logoHeaderLink;
	}

	public String getTitle(){
		return this.title;
	}
	public void setTitle(String title) {
		this.title = title;
	}
	public String getTitleBase(){
		return (this.titleBase!=null) ? this.titleBase : this.title;
	}
	public String getTitleSuffix(){
		return this.titleSuffix;
	}
	public String getTitleSeverityClass(){
		return (this.titleSeverityClass!=null) ? this.titleSeverityClass : "";
	}
	public boolean isShowExtendedInfo() {
		return this.showExtendedInfo;
	}

	public void setShowExtendedInfo(boolean showExtendedInfo) {
		this.showExtendedInfo = showExtendedInfo;
	}

	public String getModalita() {
		if(this.modalita == null) {
			try {
				List<String> listaNomiProtocolli = this.listaProtocolliDisponibilePerUtentePddMonitor();

				if(listaNomiProtocolli.size() == 1) {
					return listaNomiProtocolli.get(0); 
				}
			}catch(ProtocolException e) {
				return Costanti.VALUE_PARAMETRO_MODALITA_ALL;
			}

			return Costanti.VALUE_PARAMETRO_MODALITA_ALL;
		}

		return this.modalita;
	}

	public void setModalita(String modalita) {
		this.modalita = modalita;

		if(Costanti.VALUE_PARAMETRO_MODALITA_ALL.equals(this.modalita))
			this.modalita = null;
	}

	public boolean isVisualizzaSezioneModalita()  {
		if(this.visualizzaSezioneModalita == null) {
			try {
				List<String> listaNomiProtocolli = this.listaProtocolliDisponibilePerUtentePddMonitor();

				this.visualizzaSezioneModalita = !listaNomiProtocolli.isEmpty();

			}catch(ProtocolException e) {
				this.visualizzaSezioneModalita = false;
			}
		}
		return this.visualizzaSezioneModalita;
	}

	public boolean isVisualizzaMenuModalita()  {
		if(this.visualizzaMenuModalita == null) {
			try {
				List<String> listaNomiProtocolli = this.listaProtocolliDisponibilePerUtentePddMonitor();

				this.visualizzaMenuModalita = listaNomiProtocolli.size() > 1;

			}catch(ProtocolException e) {
				this.visualizzaMenuModalita = false;
			}
		}
		return this.visualizzaMenuModalita;
	}

	public List<String> listaProtocolliDisponibilePerUtentePddMonitor() throws ProtocolException {
		ProtocolFactoryManager pfManager = org.openspcoop2.protocol.engine.ProtocolFactoryManager.getInstance();
		MapReader<String,IProtocolFactory<?>> protocolFactories = pfManager.getProtocolFactories();	
		return Utility.getProtocolli(this.getUtente(), pfManager, protocolFactories, true);
	}

	public void setVisualizzaMenuModalita(boolean visualizzaMenuModalita) {
		this.visualizzaMenuModalita = visualizzaMenuModalita;
	}

	public String cambiaModalita() {
		this.getLoggedUser().getUtente().setProtocolloSelezionatoPddMonitor(this.modalita);
		try {
			if(this.salvaModificheProfiloSuDB) {
				this.loginDao.salvaModalita(this.getLoggedUser().getUtente());
			}
		} catch (Exception e) {
			String errorMessage = "Si e' verificato un errore durante il cambio della modalita', si prega di riprovare piu' tardi.";
			this.log.error(e.getMessage(),e);
			MessageUtils.addErrorMsg(errorMessage);
		}

		// cambio della modalita' provoca il reset del soggetto
		this.colonneUserInfo = null;
		this.listaSoggettiDisponibiliUtente = null;
		this.showFiltroSoggettoLocale = null;
		this.setSoggettoPddMonitor(null);
		this.cambiaSoggetto();


		return Costanti.OUTCOME_MODALITA;
	}

	public String getLabelModalita() {
		// prelevo l'eventuale protocollo selezionato
		String labelSelezionato = "";
		try {
			if(this.modalita == null) {
				try {
					List<String> listaNomiProtocolli = this.listaProtocolliDisponibilePerUtentePddMonitor();

					if(listaNomiProtocolli.size() == 1) {
						labelSelezionato = NamingUtils.getLabelProtocollo(listaNomiProtocolli.get(0));  
					} else {
						labelSelezionato = Costanti.LABEL_PARAMETRO_MODALITA_ALL;
					}
				}catch(Exception e) {
					labelSelezionato = Costanti.LABEL_PARAMETRO_MODALITA_ALL;
				}

			} else {
				labelSelezionato = NamingUtils.getLabelProtocollo(this.modalita);
			}
		} catch (Exception e) {
			this.log.error(e.getMessage(), e);
		}
		return MessageFormat.format(Costanti.LABEL_MENU_MODALITA_CORRENTE_WITH_PARAM, labelSelezionato);
	}

	public void setLabelModalita(String labelModalita) { /* donothing */
	}

	public List<MenuModalitaItem> getVociMenuModalita() {

		Semaphore semaphore = getVociMenuModalitaSemaphore();
		SemaphoreLock lock = semaphore.acquireThrowRuntime(SEMAPHORE_GET_VOCI_MENU_MODALITA);
		try {

			// la lista viene costruita in locale e pubblicata solo alla fine: chi la legge (anche durante il rendering
			// di richieste concorrenti della stessa sessione) non la vede mai mentre viene modificata
			List<MenuModalitaItem> voci = new ArrayList<>();
			try {
				List<String> listaNomiProtocolli = this.listaProtocolliDisponibilePerUtentePddMonitor();

				if(listaNomiProtocolli != null && listaNomiProtocolli.size() > 1) {
					// prelevo l'eventuale protocollo selezionato
					String protocolloSelezionato = this.getUtente().getProtocolloSelezionatoPddMonitor();
					if(listaNomiProtocolli.size()==1) {
						protocolloSelezionato = listaNomiProtocolli.get(0); // forzo
					}

					// prelevo l'eventuale protocollo selezionato
					// popolo la tendina con i protocolli disponibili
					for (String protocolloDisponibile : ProtocolUtils.orderProtocolli(listaNomiProtocolli) ) {
						// String iconProt = this.modalita == null ? Costanti.ICONA_MENU_UTENTE_UNCHECKED : (protocolloDisponibile.equals(this.modalita) ? Costanti.ICONA_MENU_UTENTE_CHECKED : Costanti.ICONA_MENU_UTENTE_UNCHECKED);
						
						String labelProtocollo = NamingUtils.getLabelProtocollo(protocolloDisponibile); 
						Integer labelProtocolloWidth = DynamicPdDBeanUtils.getInstance(this.log).getFontWidth(labelProtocollo); 
						MenuModalitaItem menuItem = new MenuModalitaItem(protocolloDisponibile, labelProtocollo, null); 
						menuItem.setLabelWidth(labelProtocolloWidth); 
						if(protocolloSelezionato != null && protocolloSelezionato.equals(protocolloDisponibile))
							menuItem.setDisabled(true); 
						voci.add(menuItem);
					}

					// seleziona tutti
					// (this.modalita == null) ? Costanti.ICONA_MENU_UTENTE_CHECKED : Costanti.ICONA_MENU_UTENTE_UNCHECKED
					String labelTutti = Costanti.LABEL_PARAMETRO_MODALITA_ALL;
					Integer labelTuttiWidth = DynamicPdDBeanUtils.getInstance(this.log).getFontWidth(labelTutti); 
					MenuModalitaItem menuItem = new MenuModalitaItem(Costanti.VALUE_PARAMETRO_MODALITA_ALL, labelTutti, null);
					menuItem.setLabelWidth(labelTuttiWidth); 
					if((protocolloSelezionato == null)) 
						menuItem.setDisabled(true);

					voci.add(menuItem);
				}

			}catch(ProtocolException e) {
				voci = new ArrayList<>();
			}

			this.vociMenuModalita = voci;
			return voci;
		}finally {
			semaphore.release(lock, SEMAPHORE_GET_VOCI_MENU_MODALITA);
		}
	}

	public int getWidthVociMenuModalita() {

		// stesso semaforo di getVociMenuModalita (un blocco synchronized sull'oggetto Semaphore non lo acquisisce)
		Semaphore semaphore = getVociMenuModalitaSemaphore();
		SemaphoreLock lock = semaphore.acquireThrowRuntime(SEMAPHORE_GET_WIDTH_VOCI_MENU_MODALITA);
		try {

			if(this.vociMenuModalita==null || this.vociMenuModalita.isEmpty())
				return 0;

			int max = 0;
			for (MenuModalitaItem menuModalitaItem : this.vociMenuModalita) {
				if(menuModalitaItem.getLabelWidth() > max)
					max = menuModalitaItem.getLabelWidth();

			}

			return 44 + max;

		}finally {
			semaphore.release(lock, SEMAPHORE_GET_WIDTH_VOCI_MENU_MODALITA);
		}
	}

	/** Il semaforo è transient: dopo la deserializzazione della sessione viene ricreato. */
	private synchronized Semaphore getVociMenuModalitaSemaphore() {
		if(this.vociMenuModalitaSemaphore==null) {
			this.vociMenuModalitaSemaphore = new Semaphore("LoginBean.vociMenuModalita");
		}
		return this.vociMenuModalitaSemaphore;
	}

	public void setVociMenuModalita(List<MenuModalitaItem> vociMenuModalita) { /* donothing */
	}	

	public List<String> getProtocolliSelezionati() {
		List<String> protocolliList = new ArrayList<>();
		try{
			User utente = this.getUtente();

			if(utente.getProtocolloSelezionatoPddMonitor()!=null) {
				protocolliList.add(utente.getProtocolloSelezionatoPddMonitor());
				return protocolliList;
			}

			if(utente.getProtocolliSupportati()!=null && !utente.getProtocolliSupportati().isEmpty()) {
				return utente.getProtocolliSupportati();
			}


			return this.listaProtocolliDisponibilePerUtentePddMonitor();

		}catch (Exception e) {
			this.log.error(e.getMessage(),e);
			protocolliList = new ArrayList<>();
			return protocolliList;
		}
	}

	public List<InformazioniProtocollo> getListaInformazioniProtocollo() {
		List<InformazioniProtocollo> listaInformazioniProtocollo = new ArrayList<>();

		List<String> protocolli = this.getProtocolliSelezionati();

		for (String protocollo : protocolli) {
			try{
				InformazioniProtocollo informazioniProtocollo = new InformazioniProtocollo();
				String descrizioneProtocollo = NamingUtils.getDescrizioneProtocollo(protocollo);
				String webSiteProtocollo = NamingUtils.getWebSiteProtocollo(protocollo);
				String labelProtocollo = NamingUtils.getLabelProtocollo(protocollo);

				informazioniProtocollo.setDescrizioneProtocollo(descrizioneProtocollo);
				informazioniProtocollo.setLabelProtocollo(labelProtocollo);
				informazioniProtocollo.setWebSiteProtocollo(webSiteProtocollo);

				listaInformazioniProtocollo.add(informazioniProtocollo);
			}catch (Exception e) {
				this.log.error("Impossibile caricare le informazioni del protocollo ["+protocollo+"]: " + e.getMessage(),e);
			}
		}

		return listaInformazioniProtocollo;
	}

	public void setListaInformazioniProtocollo(List<InformazioniProtocollo> listaInformazioniProtocollo) { /* donothing */
	}

	public Configurazione getConfigurazioneGenerale(){
		if(this.configurazioneGenerale == null) {
			try {
				this.configurazioneGenerale = this.loginDao.readConfigurazioneGenerale();
			} catch (ServiceException e) {
				this.log.error("Impossibile caricare la configurazione generale: " + e.getMessage(),e);
			}
		}
		return this.configurazioneGenerale;
	}

	public String getSoggettoPddMonitor() {
		if(this.soggettoPddMonitor == null) {
			return Costanti.VALUE_PARAMETRO_MODALITA_ALL;
		}

		return this.soggettoPddMonitor;
	}

	public void setSoggettoPddMonitor(String modalita) {
		this.soggettoPddMonitor = modalita;

		if(Costanti.VALUE_PARAMETRO_MODALITA_ALL.equals(this.soggettoPddMonitor))
			this.soggettoPddMonitor = null;
	}

	public boolean isVisualizzaSezioneSoggetto()  {
		if(this.visualizzaSezioneSoggetto == null) {
			try {
				List<Soggetto> listaSoggetti = this.listaSoggettiDisponibilePerUtentePddMonitor();

				this.visualizzaSezioneSoggetto = !listaSoggetti.isEmpty();

			}catch(Exception e) {
				this.visualizzaSezioneSoggetto = false;
			}
		}
		return this.visualizzaSezioneSoggetto;
	}

	public boolean isVisualizzaMenuSoggetto()  {
		if(this.visualizzaMenuSoggetto == null) {
			try {
				List<Soggetto> listaNomiProtocolli = this.listaSoggettiDisponibilePerUtentePddMonitor();

				this.visualizzaMenuSoggetto = listaNomiProtocolli.size() > 1;

			}catch(ProtocolException e) {
				this.visualizzaMenuSoggetto = false;
			}
		}
		return this.visualizzaMenuSoggetto;
	}

	public void setVisualizzaMenuSoggetto(boolean visualizzaMenuSoggetto) {
		this.visualizzaMenuSoggetto = visualizzaMenuSoggetto;
	}

	public Boolean getVisualizzaLinkSelezioneSoggetto() {
		if(this.visualizzaLinkSelezioneSoggetto == null) {
			try {
				List<Soggetto> listaNomiProtocolli = this.listaSoggettiDisponibilePerUtentePddMonitor();

				Integer numeroMassimoSoggettiSelectListSoggettiOperatiti = PddMonitorProperties.getInstance(this.log).getNumeroMassimoSoggettiOperativiMenuUtente();

				this.visualizzaLinkSelezioneSoggetto = listaNomiProtocolli.size() > numeroMassimoSoggettiSelectListSoggettiOperatiti;

			}catch(ProtocolException | UtilsException e) {
				this.visualizzaLinkSelezioneSoggetto = false;
			}
		}
		return this.visualizzaLinkSelezioneSoggetto;
	}

	public void setVisualizzaLinkSelezioneSoggetto(Boolean visualizzaLinkSelezioneSoggetto) {
		this.visualizzaLinkSelezioneSoggetto = visualizzaLinkSelezioneSoggetto;
	}

	public String cambiaSoggetto() {
		this.getLoggedUser().getUtente().setSoggettoSelezionatoPddMonitor(this.soggettoPddMonitor);

		try {
			if(this.salvaModificheProfiloSuDB) {
				this.loginDao.salvaSoggettoPddMonitor(this.getLoggedUser().getUtente());
			}
		} catch (Exception e) {
			String errorMessage = "Si e' verificato un errore durante il cambio del soggetto, si prega di riprovare piu' tardi.";
			this.log.error(e.getMessage(),e);
			MessageUtils.addErrorMsg(errorMessage);
		}

		this.visualizzaSezioneSoggetto = null;
		this.visualizzaMenuSoggetto = null;	
		this.visualizzaLinkSelezioneSoggetto = null;

		return Costanti.OUTCOME_SOGGETTO_PDD_MONITOR;
	}

	public void soggettoAutocompleteSelected(ActionEvent ae) { /* donothing */ }

	public void setSoggettoPddMonitorAutocomplete(String modalita) {
		this.soggettoPddMonitor = modalita;

		if(Costanti.VALUE_PARAMETRO_MODALITA_ALL.equals(this.soggettoPddMonitor))
			this.soggettoPddMonitor = null;

		this.getLoggedUser().getUtente().setSoggettoSelezionatoPddMonitor(this.soggettoPddMonitor);

		try {
			if(this.salvaModificheProfiloSuDB) {
				this.loginDao.salvaSoggettoPddMonitor(this.getLoggedUser().getUtente());
			}
		} catch (Exception e) {
			String errorMessage = "Si e' verificato un errore durante il cambio del soggetto, si prega di riprovare piu' tardi.";
			this.log.error(e.getMessage(),e);
			MessageUtils.addErrorMsg(errorMessage);
		}

		this.visualizzaSezioneSoggetto = null;
		this.visualizzaMenuSoggetto = null;	
		this.visualizzaLinkSelezioneSoggetto = null;
	}

	public String getLabelSoggettoNormalized() throws UtilsException {
		return getLabelSoggettoNormalizedImpl(true);
	}
	
	public String getLabelSoggettoNormalizedSenzaPrefisso() throws UtilsException {
		return getLabelSoggettoNormalizedImpl(false);
	}
	
	public String getLabelSoggettoNormalizedImpl(boolean addPrefix) throws UtilsException {
		String label = getLabelSoggettoImpl(addPrefix);
		
		if(label.length() > PddMonitorProperties.getInstance(this.log).getLunghezzaMassimaLabelSelectListSoggettiOperativiMenuUtente()) {
			return Utility.normalizeLabel(label, PddMonitorProperties.getInstance(this.log).getLunghezzaMassimaLabelSelectListSoggettiOperativiMenuUtente());
		}
		
		return null;
	}

	public String getLabelSoggetto() {
		return getLabelSoggettoImpl(true);
	}
	
	public String getLabelSoggettoSenzaPrefisso() {
		return getLabelSoggettoImpl(false);
	}

	private String getLabelSoggettoImpl(boolean addPrefix) {
		// prelevo l'eventuale protocollo selezionato
		String labelSelezionato = "";
		try {
			if(this.soggettoPddMonitor == null) {
				labelSelezionato = getLabelSoggettoEngineInner();

			} else {
				String tipoSoggettoOperativoSelezionato = Utility.parseTipoSoggetto(this.soggettoPddMonitor);
				String nomeSoggettoOperativoSelezionato = Utility.parseNomeSoggetto(this.soggettoPddMonitor);
				IDSoggetto idSoggetto = new IDSoggetto(tipoSoggettoOperativoSelezionato, nomeSoggettoOperativoSelezionato);
				labelSelezionato = NamingUtils.getLabelSoggetto(idSoggetto);
			}
		} catch (ProtocolException e) {
			this.log.error(e.getMessage(), e);
		}
		return addPrefix ? MessageFormat.format(Costanti.LABEL_MENU_SOGGETTO_CORRENTE_WITH_PARAM, labelSelezionato) : labelSelezionato;
	}

	private String getLabelSoggettoEngineInner() {
		String labelSelezionato = "";
		try {
			List<Soggetto> listaNomiSoggetti = this.listaSoggettiDisponibilePerUtentePddMonitor();

			if(listaNomiSoggetti.size() == 1) {
				IDSoggetto idSoggetto = new IDSoggetto(listaNomiSoggetti.get(0).getTipoSoggetto(), listaNomiSoggetti.get(0).getNomeSoggetto()); 
				labelSelezionato = NamingUtils.getLabelSoggetto(idSoggetto);  
			} else {
				labelSelezionato = Costanti.LABEL_PARAMETRO_MODALITA_ALL;
			}
		}catch(ProtocolException e) {
			labelSelezionato = Costanti.LABEL_PARAMETRO_MODALITA_ALL;
		}
		return labelSelezionato;
	}

	public void setLabelSoggetto(String labelSoggetto) { /* donothing */
	}

	public void setLabelSoggettoSenzaPrefisso(String labelSoggetto) { /* donothing */
	}

	/* Label mostrata nel campo di selezione del soggetto con autocompletamento dell'header.
	 * Il campo viene inviato con la form dell'header: la proprietà deve essere scrivibile,
	 * condizione non soddisfatta da un'espressione EL ternaria su Tomcat ("Illegal Syntax for Set Operation"). */
	public String getLabelSoggettoAutocomplete() throws UtilsException {
		String labelNormalized = getLabelSoggettoNormalizedSenzaPrefisso();
		return StringUtils.isNotEmpty(labelNormalized) ? labelNormalized : getLabelSoggettoSenzaPrefisso();
	}

	public void setLabelSoggettoAutocomplete(String labelSoggetto) { /* donothing */
	}

	public List<Soggetto> listaSoggettiDisponibilePerUtentePddMonitor() throws ProtocolException {
		if(this.listaSoggettiDisponibiliUtente == null) {
			this.listaSoggettiDisponibiliUtente = getlistaSoggettiDisponibilePerUtentePddMonitorImpl();
		}

		return this.listaSoggettiDisponibiliUtente;
	}
	
	private List<Soggetto> getlistaSoggettiDisponibilePerUtentePddMonitorImpl() throws ProtocolException {
		User utente = this.getUtente();
		List<String> protocolliDispondibili = this.listaProtocolliDisponibilePerUtentePddMonitor();
		String protocolloSelezionato = utente.getProtocolloSelezionatoPddMonitor();
		if(protocolliDispondibili.size()==1) {
			protocolloSelezionato = protocolliDispondibili.get(0); // forzo
		}
		return listaSoggettiDisponibiliPerProtocollo(this.getLoggedUser(), protocolloSelezionato);
	}

	public static List<Soggetto> listaSoggettiDisponibiliPerProtocollo(UserDetailsBean userDetailsBean, String protocolloSelezionato) {
		List<Soggetto> soggettiOperativiDisponibiliUtente = new ArrayList<>();
		List<Soggetto> soggettiOperativi = DynamicPdDBeanUtils.getInstance(LoggerManager.getPddMonitorCoreLogger()).getListaSoggetti(protocolloSelezionato, TipoPdD.OPERATIVO);

		if(protocolloSelezionato!=null && !"".equals(protocolloSelezionato) && soggettiOperativi != null && !soggettiOperativi.isEmpty()) {
			List<Soggetto> soggettiAssociatiUtente = Utility.getSoggettiOperativiAssociatiAlProfilo(userDetailsBean, protocolloSelezionato);  

			if(soggettiAssociatiUtente.isEmpty())
				return soggettiOperativi;
			else 
				return soggettiAssociatiUtente;
		}
		return soggettiOperativiDisponibiliUtente;
	}

	public List<org.openspcoop2.web.monitor.core.bean.SelectItem> soggettoPddMonitorAutoComplete(Object val) {
		List<org.openspcoop2.web.monitor.core.bean.SelectItem> listaGruppi = new ArrayList<>();
		if(val==null || StringUtils.isEmpty((String)val)) {
			//donothing
		}else{
			List<MenuModalitaItem>  listaVociMenuSoggetto  = this.getVociMenuSoggetto();
			
			for (MenuModalitaItem menuModalitaItem : listaVociMenuSoggetto) {
				if(menuModalitaItem.getLabel().toUpperCase().contains(((String)val).toUpperCase())) {
					listaGruppi.add(new org.openspcoop2.web.monitor.core.bean.SelectItem(menuModalitaItem.getValue(), menuModalitaItem.getLabel()));
				}
			}
		}
		return listaGruppi;
	}

	public List<MenuModalitaItem> getVociMenuSoggetto() {

		SemaphoreLock lock = this.vociMenuSoggettoSemaphore.acquireThrowRuntime(SEMAPHORE_GET_VOCI_MENU_SOGGETTO); 
		try{

			List<MenuModalitaItem> elencoVociMenuSoggetto = new ArrayList<>();
			try {
				User utente = this.getUtente();
				List<String> protocolliDispondibili = this.listaProtocolliDisponibilePerUtentePddMonitor();
				String protocolloSelezionato = utente.getProtocolloSelezionatoPddMonitor();
				if(protocolliDispondibili.size()==1) {
					protocolloSelezionato = protocolliDispondibili.get(0); // forzo
				}

				// prelevo il soggetto selezionato
				String soggettoOperativoSelezionato = utente.getSoggettoSelezionatoPddMonitor();
				IDSoggetto idSoggettoOperativo = null;
				if(soggettoOperativoSelezionato!=null) {
					String tipoSoggettoOperativoSelezionato = Utility.parseTipoSoggetto(soggettoOperativoSelezionato);
					String nomeSoggettoOperativoSelezionato = Utility.parseNomeSoggetto(soggettoOperativoSelezionato);
					idSoggettoOperativo = new IDSoggetto(tipoSoggettoOperativoSelezionato, nomeSoggettoOperativoSelezionato);
				}

				List<Soggetto> soggettiOperativi = listaSoggettiDisponibilePerUtentePddMonitor();

				// visualizzo il menu' soggetti solo se e' stato selezionato un protocollo 
				if(protocolloSelezionato!=null && !"".equals(protocolloSelezionato) &&
						soggettiOperativi != null && !soggettiOperativi.isEmpty()) {

					if(soggettoOperativoSelezionato==null && soggettiOperativi.size()==1) {
						Soggetto soggetto = soggettiOperativi.get(0);
						IDSoggetto idSoggetto = new IDSoggetto(soggetto.getTipoSoggetto(), soggetto.getNomeSoggetto()); 
						soggettoOperativoSelezionato = idSoggetto.toString(); // forzo
					}

					if(soggettiOperativi.size()>1) {
						List<String> listaLabel = new ArrayList<>();
						Map<String, IDSoggetto> mapLabelIds = new HashMap<>();
						for (Soggetto soggetto : soggettiOperativi) {
							IDSoggetto idSoggetto = new IDSoggetto(soggetto.getTipoSoggetto(), soggetto.getNomeSoggetto()); 
							String labelSoggetto = NamingUtils.getLabelSoggetto(idSoggetto);
							if(!listaLabel.contains(labelSoggetto)) {
								listaLabel.add(labelSoggetto);
								mapLabelIds.put(labelSoggetto, idSoggetto);
							}
						}

						// Per ordinare in maniera case insensistive
						Collections.sort(listaLabel, new Comparator<>() {
							@Override
							public int compare(String o1, String o2) {
								return o1.toLowerCase().compareTo(o2.toLowerCase());
							}
						});

						int i = 1;
						for (String label : listaLabel) {
							String labelSoggetto = NamingUtils.getLabelSoggetto(mapLabelIds.get(label)); 
							MenuModalitaItem menuItem = new MenuModalitaItem(mapLabelIds.get(label).toString(), labelSoggetto, null); 

							if(soggettoOperativoSelezionato != null && mapLabelIds.get(label).toString().equals(idSoggettoOperativo.toString()))
								menuItem.setDisabled(true);

							Integer labelSoggettoWidth = DynamicPdDBeanUtils.getInstance(this.log).getFontWidth(menuItem.getLabel()); 
							if(labelSoggetto.length() > PddMonitorProperties.getInstance(this.log).getLunghezzaMassimaLabelSelectListSoggettiOperativiMenuUtente()) {
								menuItem.setTooltip(labelSoggetto);
								menuItem.setLabel(Utility.normalizeLabel(labelSoggetto, PddMonitorProperties.getInstance(this.log).getLunghezzaMassimaLabelSelectListSoggettiOperativiMenuUtente()));
								// per misurare la dimensione utilizzo solo la prima linea
								labelSoggettoWidth = DynamicPdDBeanUtils.getInstance(this.log).getFontWidth(Utility.normalizeLabel(labelSoggetto, 
										PddMonitorProperties.getInstance(this.log).getLunghezzaMassimaLabelSelectListSoggettiOperativiMenuUtente())); 
							}

							menuItem.setLabelWidth(labelSoggettoWidth); 

							menuItem.setId("voceSoggetto_"+ (i++));

							elencoVociMenuSoggetto.add(menuItem);
						}

						// seleziona tutti
						// (this.modalita == null) ? Costanti.ICONA_MENU_UTENTE_CHECKED : Costanti.ICONA_MENU_UTENTE_UNCHECKED
						String labelTutti = Costanti.LABEL_PARAMETRO_MODALITA_ALL;
						Integer labelTuttiWidth = DynamicPdDBeanUtils.getInstance(this.log).getFontWidth(labelTutti); 
						MenuModalitaItem menuItem = new MenuModalitaItem(Costanti.VALUE_PARAMETRO_MODALITA_ALL, labelTutti, null);
						menuItem.setLabelWidth(labelTuttiWidth); 
						if((soggettoOperativoSelezionato == null)) 
							menuItem.setDisabled(true);

						menuItem.setId("voceSoggetto_"+ (i++));

						elencoVociMenuSoggetto.add(menuItem);
					}
				}

			}catch(ProtocolException | UtilsException e) {
				elencoVociMenuSoggetto = new ArrayList<>();
			}

			this.vociMenuSoggetto = elencoVociMenuSoggetto;
			return elencoVociMenuSoggetto;

		}finally {
			this.vociMenuSoggettoSemaphore.release(lock, SEMAPHORE_GET_VOCI_MENU_SOGGETTO); 
		}
	}

	public int getWidthVociMenuSoggetto() {

		SemaphoreLock lock = this.vociMenuSoggettoSemaphore.acquireThrowRuntime(SEMAPHORE_GET_WIDTH_VOCI_MENU_SOGGETTO); 
		try{

			if(this.vociMenuSoggetto.isEmpty())
				return 0;

			int max = 0;
			for (MenuModalitaItem menuModalitaItem : this.vociMenuSoggetto) {
				if(menuModalitaItem.getLabelWidth() > max)
					max = menuModalitaItem.getLabelWidth();

			}

			return 44 + max;

		}finally {
			this.vociMenuSoggettoSemaphore.release(lock, SEMAPHORE_GET_WIDTH_VOCI_MENU_SOGGETTO); 
		}
	}

	public void setVociMenuSoggetto(List<MenuModalitaItem> vociMenuModalita) { /* donothing */ }

	public boolean isShowFiltroSoggettoLocale(){
		if(this.showFiltroSoggettoLocale == null) {
			this.showFiltroSoggettoLocale =  isShowFiltroSoggettoLocaleImpl();
		}

		return this.showFiltroSoggettoLocale;
	}

	private boolean isShowFiltroSoggettoLocaleImpl() {
		try {
			User utente = Utility.getLoggedUtente();

			String soggettoOperativoSelezionato = utente.getSoggettoSelezionatoPddMonitor();
			// utente ha selezionato un soggetto
			if(soggettoOperativoSelezionato != null) {
				return false;
			}

			List<String> protocolliDispondibili = this.listaProtocolliDisponibilePerUtentePddMonitor();
			String protocolloSelezionato = utente.getProtocolloSelezionatoPddMonitor();
			if(protocolliDispondibili.size()==1) {
				protocolloSelezionato = protocolliDispondibili.get(0); // forzo
			}

			int numeroSoggettiDisponibili = Utility.getLoggedUser().getUtenteSoggettoProtocolliMap().containsKey(protocolloSelezionato) ? Utility.getLoggedUser().getUtenteSoggettoProtocolliMap().get(protocolloSelezionato).size() : 0;

			if(numeroSoggettiDisponibili == 1)
				return false;

			List<Soggetto> soggettiOperativi = DynamicPdDBeanUtils.getInstance(this.log).getListaSoggetti(protocolloSelezionato, TipoPdD.OPERATIVO);
			numeroSoggettiDisponibili = soggettiOperativi != null ? soggettiOperativi.size() : 0;

			if(numeroSoggettiDisponibili == 1)
				return false;
		} catch (ProtocolException e) {
			this.log.error("Si e' verificato un errore durante il caricamento della lista protocolli: " + e.getMessage(), e);
		}
		return true;
	}


	public IVersionInfo getvInfo() {
		return this.vInfo;
	}

	public void setvInfo(IVersionInfo vInfo) throws UtilsException {
		this.vInfo = vInfo;
		if(this.vInfo!=null) {
			String soggettoSelezionato = Utility.getSoggettoSelezionatoPerVersionInfo();
			String base = PddMonitorProperties.getInstance(this.log).getPddMonitorTitle();
			this.titleBase = base;
			this.titleSuffix = null;
			this.titleSeverityClass = null;
			String errorSuffix = this.vInfo.getErrorTitleSuffix(soggettoSelezionato);
			String warningSuffix = this.vInfo.getWarningTitleSuffix(soggettoSelezionato);
			if(!StringUtils.isEmpty(errorSuffix)) {
				this.titleSuffix = errorSuffix.trim();
				this.titleSeverityClass = "title-suffix-error";
			}
			else if(!StringUtils.isEmpty(warningSuffix)) {
				this.titleSuffix = warningSuffix.trim();
				this.titleSeverityClass = "title-suffix-warning";
			}
			String titolo = base;
			if(this.titleSuffix!=null) {
				titolo = base + " " + this.titleSuffix;
			}
			this.setTitle(titolo);

			// arma il popup post-login se il plugin lo fornisce (mostrato una volta, finche' non chiuso dall'utente)
			this.licensePopupPending = (this.vInfo.getPostLoginPopup(soggettoSelezionato)!=null);
		}
	}
	public boolean isShowLicensePopup() {
		return this.licensePopupPending;
	}
	/** Invocato alla chiusura del popup (lato utente): evita che riappaia nelle navigazioni successive. */
	public void dismissLicensePopup() {
		this.licensePopupPending = false;
	}
	public List<String> getListaNomiGruppi(){
		if(this.listaNomiGruppi == null) {
		try {
			this.listaNomiGruppi = DynamicPdDBeanUtils.getInstance(LoggerManager.getPddMonitorCoreLogger()).getListaNomiGruppi();
		} catch (Exception e) {
			this.listaNomiGruppi =new ArrayList<>();
		}
		} 
		return this.listaNomiGruppi;
	}

	public boolean isAmministratore() {
		return this.getLoggedUser().isAdmin();
	}

	public String ricaricaUtenteDopoCambioPasswordScaduta() {

		this.log.info("Ricarico Profilo per l'utente [{}]", this.getUsername());
		this.loginErrorMessage = null;
		this.userToUpdate = null;
		try{
			this.setLoggedUser(this.getLoginDao().loadUserByUsername(this.getUsername()));
			if(this.getLoggedUser() != null){
				this.setDettaglioUtente(this.getLoggedUser().getUtente());
				this.setModalita(this.getLoggedUser().getUtente().getProtocolloSelezionatoPddMonitor()); 
				this.setSoggettoPddMonitor(this.getLoggedUser().getUtente().getSoggettoSelezionatoPddMonitor());
				this.setLoggedIn(true);
				this.setvInfo(this.getLoginDao().readVersionInfo());
				this.log.info("Profilo Utente [{}] caricato con successo", this.getUsername());
				return LoginBean.getOutcomeLoginSuccess(this.getLoggedUser().getUtente());
			}
			return Costanti.OUTCOME_LOGIN;
		} catch (ServiceException | UtilsException e) {
			this.loginErrorMessage = "Si e' verificato un errore durante il caricamento del profilo utente, impossibile autenticare l'utente "+this.getUsername()+"."; 
			this.log.error(this.loginErrorMessage);
			return Costanti.OUTCOME_LOGIN_ERROR;
		} catch (NotFoundException e) {
			this.loginErrorMessage = "Il sistema non riesce a caricare il profilo utente "+this.getUsername()+": Utente non registrato.";
			this.log.debug(this.loginErrorMessage);
			return Costanti.OUTCOME_LOGIN;
		} catch (UserInvalidException e) {
			this.loginErrorMessage = "Si e' verificato un errore durante il caricamento del profilo utente, impossibile autenticare l'utente "+this.getUsername()+": " + e.getMessage();
			this.log.debug(this.loginErrorMessage);
			return Costanti.OUTCOME_LOGIN_USER_INVALID;
		}
	}

	public String getUserToUpdate() {
		return this.userToUpdate;
	}

	public void resetUserToUpdate() {
		this.userToUpdate = null;
	}

	public String getCsrf() {
		FacesContext fc = FacesContext.getCurrentInstance();
		ExternalContext extCtx = fc.getExternalContext();
		HttpSession session = (HttpSession)extCtx.getSession(false);
		String tokenCSRF = CsrfFilter.leggiTokenCSRF(session);
		this.log.debug("Letto Token CSRF: [{}]", tokenCSRF); 
		return tokenCSRF;
	}

	public void nuovoTokenCsrfListener(ActionEvent ae) {
		FacesContext fc = FacesContext.getCurrentInstance();
		ExternalContext extCtx = fc.getExternalContext();
		HttpSession session = (HttpSession)extCtx.getSession(false);
		String nuovoTokenCSRF = CsrfFilter.generaESalvaTokenCSRF(session);
		this.log.debug("Generato Nuovo Token CSRF: [{}]", nuovoTokenCSRF);
	}

	public void setCsrf(String csrf) { /* donothing*/}
	
	// dati per impostare messaggi di errore e return code custom
	public void setFilterResult(String filterName, String message, Integer statusCode) {
		if(statusCode != null) {
			this.filtersErrorStatus.put(filterName, statusCode);
		} else {
			this.filtersErrorStatus.remove(filterName);
		}
		
		if(message != null) {
			this.filtersErrorMsg.put(filterName, message);	
		} else {
			this.filtersErrorMsg.remove(filterName);
		}
	}
	
	public void setMsgException(String msg) {
		// donothing
	}
	
    public String getMsgException() {
    	FacesContext facesContext = FacesContext.getCurrentInstance();
        ExternalContext externalContext = facesContext.getExternalContext();
    	HttpServletRequest request = (HttpServletRequest) externalContext.getRequest();
    	String urlRichiesta = request.getServletPath();

    	Integer errorStatus = null;
    	String msgException = null;
    	
    	// all'interno della pagina chiamata nel redirect mostro il messaggio di info.
		if (urlRichiesta.indexOf("/pages/welcome.jsf") != -1) {
			errorStatus = this.filtersErrorStatus.get(HeadersFilter.class.getName());
	    	msgException = this.filtersErrorMsg.get(HeadersFilter.class.getName());
		}
		
		// redirect alla pagina di login.
		if (urlRichiesta.indexOf("/public/login.jsf") != -1) {
			errorStatus = this.filtersErrorStatus.get(ContentAuthorizationFilter.class.getName());
        	msgException = this.filtersErrorMsg.get(ContentAuthorizationFilter.class.getName());
		}
		
		// redirect alla pagina di timeout.
		if (urlRichiesta.indexOf("/public/timeoutPage.jsf") != -1) {
			// view non valida rilevata nel CsrfFilter
			errorStatus = this.filtersErrorStatus.get(CsrfFilter.class.getName());
	    	msgException = this.filtersErrorMsg.get(CsrfFilter.class.getName());
	    	
	    	// in alternativa questa pagina e' sempre una pagina di sessione scaduta forzo il 401
	    	if(errorStatus == null) {
	    		errorStatus = HttpStatus.UNAUTHORIZED.value();
	    	}
		}
    	
    	if(errorStatus != null) {
    		HttpServletResponse response = (HttpServletResponse) externalContext.getResponse();
            response.setStatus(errorStatus);
    	}
		
    	return msgException;
    }

	public void setErrorStatus(Integer errorStatus) {
		// donothing
	}

	public SalvaRicercaForm getSalvaRicercaForm() {
		return this.salvaRicercaForm;
	}

	public void setSalvaRicercaForm(SalvaRicercaForm salvaRicercaForm) {
		this.salvaRicercaForm = salvaRicercaForm;
	}

	public List<RicercaUtenteBean> getRicerchePersonalizzate(ModuloRicerca modulo, String modalitaRicerca, String protocollo, String soggetto) {
		String moduloS = modulo != null ? modulo.toString() : null;
		// se nel menu' utente non e' selezionata una modalita' allora non filtro per modalita'
		if(protocollo != null && protocollo.equals(Costanti.VALUE_PARAMETRO_MODALITA_ALL)) {		
			protocollo = null;
		}
		
		// se nel menu' utente non e' selezionata un soggetto allora non filtro per soggetto
		if(soggetto != null && soggetto.equals(Costanti.VALUE_PARAMETRO_MODALITA_ALL)) {
			soggetto = null;
		}
		
		List<String> protocolliUtente = new ArrayList<String>();
		try {
			protocolliUtente = Utility.getProtocolli(this.getUtente());
		} catch (ProtocolException e) {
			protocolliUtente = new ArrayList<String>();
		}
		
		List<RicercaUtenteBean> listaRicercheDisponibiliPerUtente = this.ricercheUtenteService.listaRicercheDisponibiliPerUtente(this.getUtente().getLogin(), moduloS, modalitaRicerca, protocollo, soggetto);
		
		List<RicercaUtenteBean> listaRicercheDisponibiliPerUtenteFiltrate = new ArrayList<>();
		
		// filtrare per protocolli e soggetti disponibili
		for (RicercaUtenteBean ricercaUtenteBean : listaRicercheDisponibiliPerUtente) {
			boolean protocolloOk = true;
			boolean soggettoOk = true;
			// protocollo selezionato
			if(ricercaUtenteBean.getProtocollo() != null) {
				// protocollo ok se disponibile all'utente
				protocolloOk = protocolliUtente.contains(ricercaUtenteBean.getProtocollo());

				// soggetto selezionato
				if(ricercaUtenteBean.getSoggetto() != null) {

					// Il filtro per soggetto si applica solo agli utenti con restrizioni esplicite sui soggetti.
					// Un utente senza soggetti associati (es. amministratore / accesso globale) ha visibilita' su
					// tutti i soggetti: in tal caso non va filtrato, altrimenti verrebbero nascoste anche le sue
					// ricerche salvate che contengono un soggetto (cfr. UserDetailsBean: admin = (foundServizi + foundSoggetti) == 0).
					boolean utenteRistrettoSuiSoggetti = Utility.getLoggedUser().getUtenteSoggettoList() != null
							&& !Utility.getLoggedUser().getUtenteSoggettoList().isEmpty();

					if(utenteRistrettoSuiSoggetti) {
						String tipoSoggettoOperativoSelezionato = Utility.parseTipoSoggetto(ricercaUtenteBean.getSoggetto());
						String nomeSoggettoOperativoSelezionato = Utility.parseNomeSoggetto(ricercaUtenteBean.getSoggetto());

						List<Soggetto> soggettiOperativiAssociatiAlProfilo = Utility.getSoggettiOperativiAssociatiAlProfilo(Utility.getLoggedUser(), ricercaUtenteBean.getProtocollo());

						soggettoOk = false;
						for (Soggetto soggettoObj : soggettiOperativiAssociatiAlProfilo) {
							if(soggettoObj.getTipoSoggetto().equals(tipoSoggettoOperativoSelezionato) && soggettoObj.getNomeSoggetto().equals(nomeSoggettoOperativoSelezionato)) {
								soggettoOk = true;
								break;
							}
						}
					}
				}
			}
			
			if(protocolloOk && soggettoOk) {
				listaRicercheDisponibiliPerUtenteFiltrate.add(ricercaUtenteBean);
			}
		}
		
		return listaRicercheDisponibiliPerUtenteFiltrate;
	}
	
	public RicercaUtenteBean getRicercaPersonalizzata(long idUtente, long idRicerca) {
		return this.ricercheUtenteService.leggiRicercaUtente(idUtente, idRicerca); 
	}
	
	public String salvaRicercaCorrente() {
		// reset errori rilevati 
		this.salvaRicercaForm.setSalvaRicercaErrorMessage(null);
		
		if(this.salvaRicercaForm.eseguiValidazioneForm()) {
		
			RicercaUtente nuovaRicerca = null;
			try {
				nuovaRicerca = this.salvaRicercaForm.getRicerca();
				
				// controllo duplicati
				
				// 1. l'utente non deve averne un'altra con lo stesso nome di qualsiasi visibilità sia
				if(this.ricercheUtenteService.esisteRicerca(this.getUtente().getLogin(), false,
						nuovaRicerca.getLabel(), nuovaRicerca.getModulo(), nuovaRicerca.getModalitaRicerca(),
						null // qualsiasi visibilita
						)) {
					this.salvaRicercaForm.setSalvaRicercaErrorMessage(MessageManager.getInstance().getMessage(Costanti.RICERCHE_UTENTE_SALVA_RICERCA_MESSAGGIO_ERRORE_RICERCA_DUPLICATA_LABEL_KEY));
					return null;
				}
				
				//2. non deve esisterne un'altra ricerca con lo stesso nome associato ad una ricerca pubblica di un altro utente
				if(this.ricercheUtenteService.esisteRicercaPubblicaAltroUtente(this.getUtente().getLogin(), nuovaRicerca.getLabel(), nuovaRicerca.getModulo(), nuovaRicerca.getModalitaRicerca())) {
					this.salvaRicercaForm.setSalvaRicercaErrorMessage(MessageManager.getInstance().getMessage(Costanti.RICERCHE_UTENTE_SALVA_RICERCA_MESSAGGIO_ERRORE_RICERCA_PUBBLICA_DUPLICATA_LABEL_KEY));
					return null;
				}
				
				this.ricercheUtenteService.insertRicerca(this.getUtente().getLogin(), nuovaRicerca);
				
				// imposto la ricerca form di ricerca
				this.salvaRicercaForm.impostaIdRicercaSalvata(this.getUtente().getId(),nuovaRicerca.getId());
				
				FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(MessageManager.getInstance().getMessageWithParamsFromResourceBundle(Costanti.RICERCHE_UTENTE_SALVA_RICERCA_OK_LABEL_KEY, this.salvaRicercaForm.getLabel()))); 
			} catch (UtilsException e) {
				this.log.error("Errore durante il salvataggio della ricerca corrente: "+e.getMessage(),e);
				this.salvaRicercaForm.setSalvaRicercaErrorMessage(MessageManager.getInstance().getMessage(Costanti.RICERCHE_UTENTE_SALVA_RICERCA_MESSAGGIO_ERRORE_LABEL_KEY));
			} catch (DriverUsersDBException e) {
				this.log.error("Si e' verificato un errore in fase di salvataggio: " + e.getMessage(), e);
				this.salvaRicercaForm.setSalvaRicercaErrorMessage(MessageManager.getInstance().getMessage(Costanti.RICERCHE_UTENTE_MESSAGGIO_ERRORE_OPERAZIONE_NON_ESEGUITA));
			}
		}
		
		return null;
	}

	public String avviaLoginOAuth2() {

		String state = UUID.randomUUID().toString();

		// Genera code_verifier e code_challenge se PKCE è abilitato
		String codeChallenge = null;
		String codeChallengeMethod = null;
		if (OAuth2Utilities.isPkceEnabled(this.loginProperties)) {
			try {
				String codeVerifier = OAuth2Utilities.generateCodeVerifier();
				codeChallengeMethod = OAuth2Utilities.getPkceMethod(this.loginProperties);
				codeChallenge = OAuth2Utilities.generateCodeChallenge(codeVerifier, codeChallengeMethod);

				// Memorizza code_verifier in sessione per il callback
				ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
				ec.getSessionMap().put(OAuth2Costanti.ATTRIBUTE_NAME_CODE_VERIFIER, codeVerifier);

				this.log.debug("PKCE abilitato: metodo={}, code_verifier generato e memorizzato in sessione", codeChallengeMethod);
			} catch (UtilsException e) {
				this.loginErrorMessage = "Si e' verificato un errore durante la generazione PKCE per il login OAuth2";
				this.log.error(this.loginErrorMessage, e);
				return Costanti.OUTCOME_LOGIN_ERROR;
			}
		}

		// Costruisci l'URL di autorizzazione OAuth2 con parametri PKCE se abilitati
		String authorizationUrl = null;
		try {
			authorizationUrl = OAuth2Utilities.getURLLoginOAuth2(this.loginProperties, state, codeChallenge, codeChallengeMethod);
		} catch (Exception e) {
			this.loginErrorMessage = "Si e' verificato un errore il login OAuth2";
			this.log.error(this.loginErrorMessage);
			return Costanti.OUTCOME_LOGIN_ERROR;
		}

		this.log.debug("Invio richiesta di autorizzazione alla URL: [{}]", authorizationUrl);

		ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
		try {
			// salvataggio dello state per fare il check nella callback
			ec.getSessionMap().put(OAuth2Costanti.ATTRIBUTE_NAME_OAUTH2_STATE, state);

			ec.redirect(authorizationUrl);
			FacesContext.getCurrentInstance().responseComplete();
		} catch (IOException e) {
			this.loginErrorMessage = "Si e' verificato un errore il login OAuth2, impossibile autenticare l'utente.";
			this.log.error(this.loginErrorMessage);
			return Costanti.OUTCOME_LOGIN_ERROR;
		}
		return null;
	}

	public boolean isLoginApplication() {
		return this.loginApplication;
	}
	
	public boolean isLoginOAuth2Enabled() {
		return this.loginOAuth2Enabled;
	}

	public boolean isMultiLoginEnabled() {
		return this.isLoginApplication() && this.isLoginOAuth2Enabled();
	}

	public boolean isUtenteLoggatoOAuth2() {
		FacesContext fc = FacesContext.getCurrentInstance();
		ExternalContext extCtx = fc.getExternalContext();
		HttpSession session = (HttpSession)extCtx.getSession(false);
		return ServletUtils.isUtenteLoggatoConOAuth2(session);
	}
}

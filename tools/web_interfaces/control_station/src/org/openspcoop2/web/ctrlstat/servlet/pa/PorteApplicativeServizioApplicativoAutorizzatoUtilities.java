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

package org.openspcoop2.web.ctrlstat.servlet.pa;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openspcoop2.core.commons.Filtri;
import org.openspcoop2.core.commons.Liste;
import org.openspcoop2.core.config.PortaApplicativa;
import org.openspcoop2.core.config.PortaApplicativaAutorizzazioneServiziApplicativi;
import org.openspcoop2.core.config.PortaApplicativaAutorizzazioneServizioApplicativo;
import org.openspcoop2.core.config.TrasformazioneRegola;
import org.openspcoop2.core.config.TrasformazioneRegolaApplicabilitaRichiesta;
import org.openspcoop2.core.config.TrasformazioneRegolaApplicabilitaServizioApplicativo;
import org.openspcoop2.core.config.constants.CredenzialeTipo;
import org.openspcoop2.core.config.driver.DriverConfigurazioneException;
import org.openspcoop2.core.config.driver.FiltroRicercaProtocolPropertyConfig;
import org.openspcoop2.core.config.driver.db.IDServizioApplicativoDB;
import org.openspcoop2.core.constants.CostantiDB;
import org.openspcoop2.core.id.IDAccordo;
import org.openspcoop2.core.id.IDServizio;
import org.openspcoop2.core.id.IDServizioApplicativo;
import org.openspcoop2.core.id.IDSoggetto;
import org.openspcoop2.core.registry.AccordoServizioParteComune;
import org.openspcoop2.core.registry.AccordoServizioParteSpecifica;
import org.openspcoop2.core.registry.constants.PddTipologia;
import org.openspcoop2.core.registry.driver.DriverRegistroServiziException;
import org.openspcoop2.core.registry.driver.DriverRegistroServiziNotFound;
import org.openspcoop2.core.registry.driver.IDAccordoFactory;
import org.openspcoop2.core.registry.driver.IDServizioFactory;
import org.openspcoop2.core.registry.driver.db.IDSoggettoDB;
import org.openspcoop2.protocol.sdk.registry.ProtocolFiltroRicercaServiziApplicativi;
import org.openspcoop2.web.ctrlstat.core.ConsoleSearch;
import org.openspcoop2.web.ctrlstat.driver.DriverControlStationException;
import org.openspcoop2.web.ctrlstat.driver.DriverControlStationNotFound;
import org.openspcoop2.web.ctrlstat.servlet.ApiKeyState;
import org.openspcoop2.web.ctrlstat.servlet.ConsoleHelper;
import org.openspcoop2.web.ctrlstat.servlet.apc.AccordiServizioParteComuneCore;
import org.openspcoop2.web.ctrlstat.servlet.aps.AccordiServizioParteSpecificaCore;
import org.openspcoop2.web.ctrlstat.servlet.sa.ServiziApplicativiCore;
import org.openspcoop2.web.ctrlstat.servlet.sa.ServiziApplicativiCostanti;
import org.openspcoop2.web.ctrlstat.servlet.soggetti.SoggettiCore;
import org.openspcoop2.web.lib.mvc.ServletUtils;

/**
 * PorteApplicativeServizioApplicativoAutorizzatoUtilities
 * 
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 * 
 */
public class PorteApplicativeServizioApplicativoAutorizzatoUtilities {

	public String[] soggettiList = null;
	public String[] soggettiListLabel = null;
	public Map<String,List<IDServizioApplicativoDB>> listServiziApplicativi = new HashMap<>();
	public String idSoggettoToAdd = null;
	public int saSize;
	public PortaApplicativaAutorizzazioneServiziApplicativi saAutorizzatiList;
	public TrasformazioneRegolaApplicabilitaRichiesta saTrasformazioniList;
	
	public List<IDSoggettoDB> soggettiDBList_trasformazioniSoggettiToken = null;
	
	public void buildList(PortaApplicativa pa, boolean modipa, String protocollo, boolean escludiSoggettoErogatore,
			String idSoggettoToAdd,
			PorteApplicativeCore paCore, ConsoleHelper porteApplicativeHelper, boolean escludiSAServer,
			boolean isSupportatoAutenticazioneApplicativiEsterni,
			boolean isAutorizzazioneToken,
			boolean isModiSicurezzaMessaggio) throws DriverControlStationException, DriverRegistroServiziException, DriverControlStationNotFound, DriverConfigurazioneException, DriverRegistroServiziNotFound {
		buildList(pa, modipa, protocollo, escludiSoggettoErogatore,
				idSoggettoToAdd,
				paCore, porteApplicativeHelper, escludiSAServer,
				isSupportatoAutenticazioneApplicativiEsterni,
				null,
				isAutorizzazioneToken,
				isModiSicurezzaMessaggio);
	}
	
	public void buildListTrasformazioni(PortaApplicativa pa, boolean modipa, String protocollo, boolean escludiSoggettoErogatore,
			String idSoggettoToAdd,
			PorteApplicativeCore paCore, ConsoleHelper porteApplicativeHelper, boolean escludiSAServer,
			boolean isSupportatoAutenticazioneApplicativiEsterni,
			TrasformazioneRegola regola) throws DriverControlStationException, DriverRegistroServiziException, DriverControlStationNotFound, DriverConfigurazioneException, DriverRegistroServiziNotFound {
		buildList(pa, modipa, protocollo, escludiSoggettoErogatore,
				idSoggettoToAdd,
				paCore, porteApplicativeHelper, escludiSAServer,
				isSupportatoAutenticazioneApplicativiEsterni,
				regola,
				false,
				false);
	}
	
	public void buildListTrasformazioniSoggettiToken(PortaApplicativa pa, boolean modipa, String protocollo, boolean escludiSoggettoErogatore,
			String idSoggettoToAdd,
			PorteApplicativeCore paCore, ConsoleHelper porteApplicativeHelper, boolean escludiSAServer,
			boolean isSupportatoAutenticazioneApplicativiEsterni) throws DriverControlStationException, DriverRegistroServiziException, DriverControlStationNotFound, DriverConfigurazioneException, DriverRegistroServiziNotFound {
		this.soggettiDBList_trasformazioniSoggettiToken = new ArrayList<>();
		buildList(pa, modipa, protocollo, escludiSoggettoErogatore,
				idSoggettoToAdd,
				paCore, porteApplicativeHelper, escludiSAServer,
				isSupportatoAutenticazioneApplicativiEsterni,
				null,
				true,
				false);
	}
	
	private boolean isSicurezzaMessaggioRiferimentoX509Required(AccordoServizioParteComune aspc, String portType) throws DriverControlStationException {
		try {
			Class<?> modiPropertiesClass = Class.forName("org.openspcoop2.protocol.utils.ModISecurityUtils");
			Method mGetMethod = modiPropertiesClass.getMethod("isSicurezzaMessaggioRiferimentoX509Required", AccordoServizioParteComune.class, String.class);
			Object oValue = mGetMethod.invoke(null, aspc, portType);
			if(oValue instanceof Boolean) {
				return ((Boolean)oValue).booleanValue();
			}
			throw new DriverControlStationException("Type '"+oValue.getClass().getName()+"' not expected");
		}catch(Exception e) {
			throw new DriverControlStationException(e.getMessage(),e);
		}
	}

	private void buildList(PortaApplicativa pa, boolean modipa, String protocollo, boolean escludiSoggettoErogatore,
			String idSoggettoToAdd,
			PorteApplicativeCore paCore, ConsoleHelper porteApplicativeHelper, boolean escludiSAServer,
			boolean isSupportatoAutenticazioneApplicativiEsterni,
			TrasformazioneRegola regola,
			boolean isAutorizzazioneToken,
			boolean isModiSicurezzaMessaggio) throws DriverControlStationException, DriverRegistroServiziException, DriverControlStationNotFound, DriverConfigurazioneException, DriverRegistroServiziNotFound {
		
		if(pa==null) {
			throw new DriverControlStationException("Param pa is null");
		}
		
		this.idSoggettoToAdd = idSoggettoToAdd;
		
		boolean isModiSicurezzaMessaggioRichiedeX509 = false;
		if(modipa && isModiSicurezzaMessaggio) {
			
			if(isAutorizzazioneToken) {
				IDServizio idServizio = IDServizioFactory.getInstance().getIDServizioFromValues(pa.getServizio().getTipo(), pa.getServizio().getNome(),
					pa.getTipoSoggettoProprietario(), pa.getNomeSoggettoProprietario(),
					pa.getServizio().getVersione());
				AccordiServizioParteSpecificaCore aspsCore = new AccordiServizioParteSpecificaCore(paCore);
				AccordoServizioParteSpecifica asps = aspsCore.getServizio(idServizio, false);
				if(asps!=null) {
					IDAccordo idAccordo = IDAccordoFactory.getInstance().getIDAccordoFromUri(asps.getAccordoServizioParteComune());
					AccordiServizioParteComuneCore aspcCore = new AccordiServizioParteComuneCore(paCore);
					AccordoServizioParteComune aspc = aspcCore.getAccordoServizioFull(idAccordo, false);
					isModiSicurezzaMessaggioRichiedeX509 = isSicurezzaMessaggioRiferimentoX509Required(aspc, asps.getPortType());
				}
			}
			else {
				isModiSicurezzaMessaggioRichiedeX509 = true;
			}
		}
		
		CredenzialeTipo tipoAutenticazione = null;
		boolean tokenWithHttpsEnabled = false;
		Boolean appId = null;
		String tokenPolicy = null;
		boolean tokenPolicyOR = false;
		if(isAutorizzazioneToken) {
			tipoAutenticazione = CredenzialeTipo.TOKEN;
			if(isModiSicurezzaMessaggioRichiedeX509) {
				tokenWithHttpsEnabled=true;
			}
			if(pa.getGestioneToken()!=null && pa.getGestioneToken().getPolicy()!=null) {
				tokenPolicy = pa.getGestioneToken().getPolicy();
			}
		}
		else {
			tipoAutenticazione = CredenzialeTipo.toEnumConstant(pa.getAutenticazione());
			if(CredenzialeTipo.APIKEY.equals(tipoAutenticazione)) {
				ApiKeyState apiKeyState =  new ApiKeyState(paCore.getParametroAutenticazione(pa.getAutenticazione(), pa.getProprietaAutenticazioneList()));
				appId = apiKeyState.appIdSelected;
			}
			if(regola!=null &&
				pa.getGestioneToken()!=null && pa.getGestioneToken().getPolicy()!=null) {
				tokenPolicy = pa.getGestioneToken().getPolicy();
				if(tokenPolicy!=null && !"".equals(tokenPolicy)) {
					if(tipoAutenticazione!=null && !CredenzialeTipo.TOKEN.equals(tipoAutenticazione)) {
						tokenPolicyOR = true;
					}
					else {
						tipoAutenticazione = CredenzialeTipo.TOKEN;
					}
				}
			}
		}
		
		SoggettiCore soggettiCore = new SoggettiCore(paCore);
		ServiziApplicativiCore saCore = new ServiziApplicativiCore(paCore);
		
		String userLogin = ServletUtils.getUserLoginFromSession(porteApplicativeHelper.getSession());	
		
		boolean autenticazioneToken = pa!=null && pa.getGestioneToken()!=null && pa.getGestioneToken().getPolicy()!=null && !"".equals(pa.getGestioneToken().getPolicy());
		
		String filtroTipoSA = escludiSAServer ? ServiziApplicativiCostanti.VALUE_SERVIZI_APPLICATIVI_TIPO_CLIENT : null;
		boolean bothSslAndToken = modipa && isModiSicurezzaMessaggioRichiedeX509 && isAutorizzazioneToken;
		
		// Calcolo dei soggetti candidati.
		// In precedenza venivano letti tutti i soggetti del protocollo (lista soggetta al limite 'showAllResult', con lettura del connettore per ogni soggetto)
		// e per ognuno venivano letti la PdD e gli applicativi (2 query per soggetto).
		// Ora:
		// - i soggetti operativi (pochi) vengono letti con la lista leggera; con ModI (e senza regola di trasformazione) vengono gestiti nel ramo dedicato ai soggetti interni;
		// - se sono ammessi tutti i soggetti del protocollo, gli applicativi compatibili degli altri soggetti vengono letti con un'unica query
		//   e i soggetti candidati sono quelli che possiedono almeno un applicativo compatibile (gli altri verrebbero comunque scartati).
		boolean tuttiISoggettiDelProtocollo = isSupportatoAutenticazioneApplicativiEsterni || isAutorizzazioneToken || (regola!=null && autenticazioneToken);
		boolean gestioneSoggettiInterniModI = regola==null && modipa;
		
		Map<String, IDSoggettoDB> mapSoggettiCandidati = new HashMap<>(); // chiave: tipo/nome
		Set<String> soggettiInterniModI = new HashSet<>();
		Map<String, List<IDServizioApplicativoDB>> mapServiziApplicativiPreCaricati = new HashMap<>();
		
		ConsoleSearch searchSoggettiOperativi = new ConsoleSearch(true);
		searchSoggettiOperativi.addFilter(Liste.SOGGETTI, Filtri.FILTRO_PROTOCOLLO, protocollo);
		searchSoggettiOperativi.addFilter(Liste.SOGGETTI, Filtri.FILTRO_DOMINIO, PddTipologia.OPERATIVO.toString());
		List<IDSoggettoDB> listSoggettiOperativi = soggettiCore.idSoggettiRegistroListConId(null, searchSoggettiOperativi);
		if(listSoggettiOperativi!=null) {
			for (IDSoggettoDB soggettoOperativo : listSoggettiOperativi) {
				String key = new IDSoggetto(soggettoOperativo.getTipo(), soggettoOperativo.getNome()).toString();
				mapSoggettiCandidati.put(key, soggettoOperativo);
				if(gestioneSoggettiInterniModI) {
					soggettiInterniModI.add(key);
				}
			}
		}
		
		if(tuttiISoggettiDelProtocollo) {
			Map<String, Long> idSoggetti = new HashMap<>();
			List<IDServizioApplicativoDB> listServiziApplicativiProtocollo = saCore.serviziApplicativiListByTipiSoggetto(soggettiCore.getTipiSoggettiGestitiProtocollo(protocollo), idSoggetti,
					userLogin, tipoAutenticazione, appId, filtroTipoSA, bothSslAndToken, tokenPolicy, tokenPolicyOR);
			if(listServiziApplicativiProtocollo!=null) {
				for (IDServizioApplicativoDB sa : listServiziApplicativiProtocollo) {
					String key = sa.getIdSoggettoProprietario().toString();
					if(soggettiInterniModI.contains(key)) {
						continue; // gestiti nel ramo dedicato ai soggetti interni
					}
					mapServiziApplicativiPreCaricati.computeIfAbsent(key, k -> new ArrayList<>()).add(sa);
					if(!mapSoggettiCandidati.containsKey(key)) {
						IDSoggettoDB idSoggettoDB = new IDSoggettoDB(sa.getIdSoggettoProprietario().getTipo(), sa.getIdSoggettoProprietario().getNome());
						idSoggettoDB.setId(idSoggetti.get(key));
						mapSoggettiCandidati.put(key, idSoggettoDB);
					}
				}
			}
		}
		
		// stesso ordinamento della lista dei soggetti (nome, tipo)
		List<IDSoggettoDB> listSoggetti = new ArrayList<>(mapSoggettiCandidati.values());
		listSoggetti.sort(Comparator.comparing(IDSoggettoDB::getNome).thenComparing(IDSoggettoDB::getTipo));
		
		if(!listSoggetti.isEmpty() && escludiSoggettoErogatore) {
			for (int i = 0; i < listSoggetti.size(); i++) {
				IDSoggettoDB soggettoCheck = listSoggetti.get(i);
				if(soggettoCheck.getTipo().equals(pa.getTipoSoggettoProprietario()) && soggettoCheck.getNome().equals(pa.getNomeSoggettoProprietario())) {
					listSoggetti.remove(i);
					break;
				}
			}
		}
		
		if(regola!=null) {
			this.saTrasformazioniList = regola.getApplicabilita();
			this.saSize = this.saTrasformazioniList!=null ? this.saTrasformazioniList.sizeServizioApplicativoList() : 0;
		}
		else {
			if(isAutorizzazioneToken && !modipa) {
				if(pa.getAutorizzazioneToken()!=null) {
					this.saAutorizzatiList = pa.getAutorizzazioneToken().getServiziApplicativi();
				}
			}
			else {
				this.saAutorizzatiList = pa.getServiziApplicativiAutorizzati();
			}
			this.saSize = this.saAutorizzatiList!=null ? this.saAutorizzatiList.sizeServizioApplicativoList() : 0;
		}

		this.listServiziApplicativi = new HashMap<>();
		
		if(!listSoggetti.isEmpty()) {
			List<String> soggettiListBuild = new ArrayList<>();
			List<String> soggettiLabelListBuild = new ArrayList<>();
			
			for (IDSoggettoDB soggetto : listSoggetti) {
				IDSoggetto idSoggetto = new IDSoggetto(soggetto.getTipo(), soggetto.getNome());
				List<IDServizioApplicativoDB> listServiziApplicativiTmp = null;
				if(!soggettiInterniModI.contains(idSoggetto.toString())) {
					
					if(tuttiISoggettiDelProtocollo) {
						// applicativi gia' letti con un'unica query
						listServiziApplicativiTmp = mapServiziApplicativiPreCaricati.get(idSoggetto.toString());
					}
					else {
						// soli soggetti operativi (pochi)
						listServiziApplicativiTmp = saCore.soggettiServizioApplicativoList(idSoggetto,userLogin,tipoAutenticazione, appId, filtroTipoSA, bothSslAndToken, tokenPolicy, tokenPolicyOR);
					}
					
					if(tokenWithHttpsEnabled) {
						// nop: il metodo sopra già recupera tutti gli applicativi che hanno definito un token o un ssl che contiene a sua volta un token se gli si passa tipoAutenticazione=TOKEN
					}
				}
				else {
					// modipa, soggetto interno
					
					if(isModiSicurezzaMessaggioRichiedeX509 && isAutorizzazioneToken) {
						ProtocolFiltroRicercaServiziApplicativi filtro = new ProtocolFiltroRicercaServiziApplicativi();
						filtro.setTipoSoggetto(idSoggetto.getTipo());
						filtro.setNomeSoggetto(idSoggetto.getNome());
						filtro.setProtocolProperties(new ArrayList<>());
						filtro.setTipo(filtroTipoSA);
						
						FiltroRicercaProtocolPropertyConfig ppSicMsg = new FiltroRicercaProtocolPropertyConfig();
						ppSicMsg.setName(CostantiDB.MODIPA_SICUREZZA_MESSAGGIO);
						ppSicMsg.setValueAsBoolean(true);
						filtro.getProtocolProperties().add(ppSicMsg);
						
						FiltroRicercaProtocolPropertyConfig ppSicToken = new FiltroRicercaProtocolPropertyConfig();
						ppSicToken.setName(CostantiDB.MODIPA_SICUREZZA_TOKEN);
						ppSicToken.setValueAsBoolean(true);
						filtro.getProtocolProperties().add(ppSicToken);
						
						List<IDServizioApplicativo> list = saCore.getAllIdServiziApplicativi(filtro); 
						if(list!=null && !list.isEmpty()) {
							listServiziApplicativiTmp = new ArrayList<>();
							for (IDServizioApplicativo idSA : list) {
								IDServizioApplicativoDB idSADB = new IDServizioApplicativoDB(idSA);
								idSADB.setId(saCore.getIdServizioApplicativo(idSA.getIdSoggettoProprietario(), idSA.getNome()));
								listServiziApplicativiTmp.add(idSADB);	
							}
						}
					}
					else {
					
						if(isModiSicurezzaMessaggioRichiedeX509) {
							ProtocolFiltroRicercaServiziApplicativi filtro = new ProtocolFiltroRicercaServiziApplicativi();
							filtro.setTipoSoggetto(idSoggetto.getTipo());
							filtro.setNomeSoggetto(idSoggetto.getNome());
							filtro.setProtocolProperties(new ArrayList<>());
							filtro.setTipo(filtroTipoSA);
							FiltroRicercaProtocolPropertyConfig pp = new FiltroRicercaProtocolPropertyConfig();
							pp.setName(CostantiDB.MODIPA_SICUREZZA_MESSAGGIO);
							pp.setValueAsBoolean(true);
							filtro.getProtocolProperties().add(pp);
							List<IDServizioApplicativo> list = saCore.getAllIdServiziApplicativi(filtro); 
							if(list!=null && !list.isEmpty()) {
								listServiziApplicativiTmp = new ArrayList<>();
								for (IDServizioApplicativo idSA : list) {
									IDServizioApplicativoDB idSADB = new IDServizioApplicativoDB(idSA);
									idSADB.setId(saCore.getIdServizioApplicativo(idSA.getIdSoggettoProprietario(), idSA.getNome()));
									listServiziApplicativiTmp.add(idSADB);	
								}
							}
						}
						
						if(isAutorizzazioneToken) {
							ProtocolFiltroRicercaServiziApplicativi filtro = new ProtocolFiltroRicercaServiziApplicativi();
							filtro.setTipoSoggetto(idSoggetto.getTipo());
							filtro.setNomeSoggetto(idSoggetto.getNome());
							filtro.setProtocolProperties(new ArrayList<>());
							filtro.setTipo(filtroTipoSA);
							FiltroRicercaProtocolPropertyConfig pp = new FiltroRicercaProtocolPropertyConfig();
							pp.setName(CostantiDB.MODIPA_SICUREZZA_TOKEN);
							pp.setValueAsBoolean(true);
							filtro.getProtocolProperties().add(pp);
							List<IDServizioApplicativo> list = saCore.getAllIdServiziApplicativi(filtro); 
							if(list!=null && !list.isEmpty()) {
								if(listServiziApplicativiTmp==null) {
									listServiziApplicativiTmp = new ArrayList<>();
								}
								for (IDServizioApplicativo idSA : list) {
									IDServizioApplicativoDB idSADB = new IDServizioApplicativoDB(idSA);
									idSADB.setId(saCore.getIdServizioApplicativo(idSA.getIdSoggettoProprietario(), idSA.getNome()));
									if(!listServiziApplicativiTmp.contains(idSADB)) {
										listServiziApplicativiTmp.add(idSADB);
									}
								}
							}
						}
					}
				}
				List<IDServizioApplicativoDB> listServiziApplicativiTmpUnique = new ArrayList<>();
				
				// scarto i sa già associati
				if(listServiziApplicativiTmp!=null && !listServiziApplicativiTmp.isEmpty()) {
					for (IDServizioApplicativoDB sa : listServiziApplicativiTmp) {
						boolean found = false;
						if(regola!=null) {
							if(this.saTrasformazioniList!=null && this.saTrasformazioniList.sizeServizioApplicativoList()>0) {
								for (TrasformazioneRegolaApplicabilitaServizioApplicativo saAssociatoPA : this.saTrasformazioniList.getServizioApplicativoList()) { 
									if(saAssociatoPA.getNome().equals(sa.getNome()) && 
											saAssociatoPA.getTipoSoggettoProprietario().equals(soggetto.getTipo()) && 
											saAssociatoPA.getNomeSoggettoProprietario().equals(soggetto.getNome())) {
										found = true;
										break;
									}
								}
							}
						}
						else {
							if(this.saAutorizzatiList!=null && this.saAutorizzatiList.sizeServizioApplicativoList()>0) {
								for (PortaApplicativaAutorizzazioneServizioApplicativo saAssociatoPA : this.saAutorizzatiList.getServizioApplicativoList()) { 
									if(saAssociatoPA.getNome().equals(sa.getNome()) && 
											saAssociatoPA.getTipoSoggettoProprietario().equals(soggetto.getTipo()) && 
											saAssociatoPA.getNomeSoggettoProprietario().equals(soggetto.getNome())) {
										found = true;
										break;
									}
								}
							}
						}
						if(!found) {
							listServiziApplicativiTmpUnique.add(sa);
						}
					}
				}

				if(listServiziApplicativiTmpUnique!=null && !listServiziApplicativiTmpUnique.isEmpty()) {
					String id = soggetto.getId().toString();
					soggettiListBuild.add(id);
					soggettiLabelListBuild.add(porteApplicativeHelper.getLabelNomeSoggetto(protocollo, soggetto.getTipo() , soggetto.getNome()));
					this.listServiziApplicativi.put(id, listServiziApplicativiTmpUnique);
					if(this.idSoggettoToAdd==null || "".equals(this.idSoggettoToAdd)) {
						this.idSoggettoToAdd = id;
					}
					if(this.soggettiDBList_trasformazioniSoggettiToken!=null) {
						IDSoggettoDB idS = new IDSoggettoDB(soggetto.getTipo(), soggetto.getNome());
						idS.setId(soggetto.getId());
						this.soggettiDBList_trasformazioniSoggettiToken.add(idS);
					}
				}
			}
			
			if(soggettiListBuild!=null && !soggettiListBuild.isEmpty()) {
				this.soggettiList = soggettiListBuild.toArray(new String[1]);
				this.soggettiListLabel = soggettiLabelListBuild.toArray(new String[1]);
			}
		}
	}
}

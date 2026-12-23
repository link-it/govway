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
package org.openspcoop2.pdd.services.connector.messages;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.openspcoop2.core.transazioni.constants.TipoMessaggio;
import org.openspcoop2.message.OpenSPCoop2Message;
import org.openspcoop2.message.OpenSPCoop2MessageFactory;
import org.openspcoop2.message.OpenSPCoop2MessageParseResult;
import org.openspcoop2.message.constants.MessageRole;
import org.openspcoop2.message.constants.MessageType;
import org.openspcoop2.message.exception.MessageContentCompressedException;
import org.openspcoop2.message.exception.ParseExceptionUtils;
import org.openspcoop2.message.soap.SoapUtils;
import org.openspcoop2.message.soap.reader.OpenSPCoop2MessageSoapStreamReader;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.pdd.core.CostantiPdD;
import org.openspcoop2.pdd.core.connettori.ContentEncodingUtilities;
import org.openspcoop2.pdd.core.controllo_traffico.DimensioneMessaggiUtils;
import org.openspcoop2.pdd.core.controllo_traffico.LimitExceededNotifier;
import org.openspcoop2.pdd.core.controllo_traffico.SogliaDimensioneMessaggio;
import org.openspcoop2.pdd.core.controllo_traffico.SogliaReadTimeout;
import org.openspcoop2.pdd.core.controllo_traffico.TimeoutNotifier;
import org.openspcoop2.pdd.core.controllo_traffico.TimeoutNotifierType;
import org.openspcoop2.pdd.logger.DiagnosticInputStream;
import org.openspcoop2.pdd.logger.MsgDiagnosticiProperties;
import org.openspcoop2.pdd.logger.MsgDiagnostico;
import org.openspcoop2.pdd.logger.OpenSPCoop2Logger;
import org.openspcoop2.pdd.services.connector.ConnectorException;
import org.openspcoop2.protocol.sdk.Context;
import org.openspcoop2.protocol.sdk.IProtocolFactory;
import org.openspcoop2.protocol.sdk.ProtocolException;
import org.openspcoop2.protocol.sdk.constants.IDService;
import org.openspcoop2.protocol.sdk.state.RequestInfo;
import org.openspcoop2.protocol.sdk.state.URLProtocolContext;
import org.openspcoop2.utils.LimitExceededIOException;
import org.openspcoop2.utils.LimitedInputStream;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.TimeoutInputStream;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.UtilsRuntimeException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.io.DumpByteArrayOutputStream;
import org.openspcoop2.utils.io.notifier.NotifierInputStreamParams;
import org.openspcoop2.utils.transport.Credential;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.transport.TransportUtils;
import org.openspcoop2.utils.transport.http.ContentEncodingDecoder;
import org.openspcoop2.utils.transport.http.ContentEncodingDecoder.ContentEncodingType;
import org.openspcoop2.utils.transport.http.ContentEncodingWireDigest;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.slf4j.Logger;

/**
 * HttpServletConnectorInMessage
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HttpServletConnectorInMessage implements ConnectorInMessage {

	protected RequestInfo requestInfo;
	protected HttpServletRequest req;
	protected OpenSPCoop2Properties openspcoopProperties;
	protected OpenSPCoop2Message message;
	protected InputStream is;
	protected LimitedInputStream internalLimitedIS;
	protected TimeoutInputStream internalTimeoutIS;
	protected DiagnosticInputStream internalDiagnosticIS;
	protected DumpByteArrayOutputStream buffer;
	protected boolean buffered = false;
	protected OpenSPCoop2MessageSoapStreamReader soapReader;
	protected Logger log;
	protected String idModulo;
	private IDService idModuloAsIDService;
	private MessageType requestMessageType;
	/**
	 * Content-Type override utilizzato esclusivamente in fase di parsing, quando non si vuole
	 * alterare l'header originale della richiesta nel {@link RequestInfo#getProtocolContext()}
	 * (preservando il valore originale per dump, FileTrace e logging).
	 */
	protected String contentTypeForParser = null;
	protected Date dataIngressoRichiesta;

	private Context context;
	private String idTransazione;
	private int soglia;
	private File repositoryFile;
	
	private SogliaReadTimeout requestReadTimeout;
	private SogliaDimensioneMessaggio requestLimitSize;
	private boolean requestLimitSizeDisabled = false;
	
	private boolean useDiagnosticInputStream;
	private MsgDiagnostico msgDiagnostico;

	/**
	 * Decompressione automatica del body della richiesta in ingresso. Inizializzato dal default
	 * globale di {@link OpenSPCoop2Properties} (servizio ricezioneBuste o ricezioneContenutiApplicativi
	 * a seconda di {@code idModuloAsIDService}) ed eventualmente sovrascritto per-API tramite
	 * {@link #setDecompressRequestContentEncoding(boolean)} chiamato dal servizio di ricezione
	 * dopo aver risolto la PA/PD (override property {@code connettori.contentEncoding.request.decompress}
	 * con fallback {@code connettori.contentEncoding.decompress}).
	 */
	private boolean decompressRequestContentEncoding;

	public HttpServletConnectorInMessage(RequestInfo requestInfo, HttpServletRequest req,
			IDService idModuloAsIDService, String idModulo) throws ConnectorException{
		try{
			this.requestInfo = requestInfo;
			this.req = req;
			this.openspcoopProperties = OpenSPCoop2Properties.getInstance();
			this.is = this.req.getInputStream();

			this.log = OpenSPCoop2Logger.getLoggerOpenSPCoopCore();
			if(this.log==null)
				this.log = LoggerWrapperFactory.getLogger(HttpServletConnectorInMessage.class);

			this.idModuloAsIDService = idModuloAsIDService;
			this.idModulo = idModulo;

			if(IDService.PORTA_APPLICATIVA.equals(idModuloAsIDService) || IDService.PORTA_APPLICATIVA_NIO.equals(idModuloAsIDService)){
				this.requestMessageType = this.getRequestInfo().getProtocolRequestMessageType();
			}
			else{
				this.requestMessageType = this.getRequestInfo().getIntegrationRequestMessageType();
			}

			if(this.openspcoopProperties!=null) {
				if(IDService.PORTA_APPLICATIVA.equals(idModuloAsIDService) || IDService.PORTA_APPLICATIVA_NIO.equals(idModuloAsIDService)){
					this.useDiagnosticInputStream = this.openspcoopProperties.isConnettoriUseDiagnosticInputStreamRicezioneBuste();
					this.decompressRequestContentEncoding = this.openspcoopProperties.isContentEncodingDecompressRicezioneBuste();
				}
				else {
					this.useDiagnosticInputStream = this.openspcoopProperties.isConnettoriUseDiagnosticInputStreamRicezioneContenutiApplicativi();
					this.decompressRequestContentEncoding = this.openspcoopProperties.isContentEncodingDecompressRicezioneContenutiApplicativi();
				}
			}

		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}
	}

	/**
	 * Setter usato dal servizio di ricezione (RicezioneContenutiApplicativiService /
	 * RicezioneBusteService) per applicare l'override per-API risolto da CostantiProprieta.
	 * Va invocato <strong>prima</strong> di {@link #buildInputStream()} affinche' il flag valga
	 * sul wrap di decompressione.
	 */
	public void setDecompressRequestContentEncoding(boolean decompressRequestContentEncoding) {
		this.decompressRequestContentEncoding = decompressRequestContentEncoding;
	}
	
	@Override
	public void setThresholdContext(Context context,
			int soglia, File repositoryFile) {
		this.context = context;
		if(this.context!=null) {
			this.idTransazione = (String) this.context.getObject(org.openspcoop2.core.constants.Costanti.ID_TRANSAZIONE);
		}
		this.soglia = soglia;
		this.repositoryFile = repositoryFile;
		
		if(this.internalTimeoutIS!=null && this.context!=null) {
			this.internalTimeoutIS.updateContext(this.context);
		}
		if(this.internalLimitedIS!=null && this.context!=null) {
			this.internalLimitedIS.updateContext(this.context);
		}
	}
	
	@Override
	public void setRequestReadTimeout(SogliaReadTimeout timeout) {
		this.requestReadTimeout = timeout;
		if(this.internalTimeoutIS!=null) {
			try {
				this.internalTimeoutIS.updateThreshold(this.requestReadTimeout.getSogliaMs());
			}catch(Exception e) {
				throw new UtilsRuntimeException(e.getMessage(),e); // non dovrebbe mai succedere essendo chiamato il metodo solo se timeout e' maggiore di 0
			}
			TimeoutNotifier notifier = new TimeoutNotifier(this.context, this.getProtocolFactory(), 
					this.requestReadTimeout, TimeoutNotifierType.REQUEST, this.log, true);
			this.internalTimeoutIS.updateNotifier(notifier);
		}
	}
	@Override
	public void disableReadTimeout() {
		if(this.internalTimeoutIS!=null) {
			this.internalTimeoutIS.disableCheckTimeout();
		}
	}
	@Override
	public void setRequestLimitedStream(SogliaDimensioneMessaggio requestLimitSize) {
		this.requestLimitSize = requestLimitSize;
		if(this.internalLimitedIS!=null && this.requestLimitSize!=null && this.requestLimitSize.getSogliaKb()>0) {
			try {
				long limitBytes = this.requestLimitSize.getSogliaKb()*1024; // trasformo kb in bytes
				this.internalLimitedIS.updateThreshold(limitBytes);
			}catch(Exception e) {
				throw new UtilsRuntimeException(e.getMessage(),e); // non dovrebbe mai succedere essendo chiamato il metodo solo se la soglia e' maggiore di 0
			}
			LimitExceededNotifier notifier = new LimitExceededNotifier(this.context, this.requestLimitSize, this.log);
			this.internalLimitedIS.updateNotifier(notifier);
		}
	}
	@Override
	public void disableLimitedStream() {
		if(this.internalLimitedIS!=null) {
			this.internalLimitedIS.disableCheck();
		}
		this.requestLimitSizeDisabled = true;
	}
	@Override
	public void checkContentLengthLimit() throws LimitExceededIOException {
		// !NOTA!
		// devo comunque verificare l'input stream per evitare che una informazione sbagliata nell'header faccia superare la policy
		// quindi questo controllo non è alternativo a quello sullo stream
		if(!this.requestLimitSizeDisabled && this.requestLimitSize!=null && this.requestLimitSize.getSogliaKb()>0 && this.requestLimitSize.isUseContentLengthHeader()) {
			List<String> l = TransportUtils.getHeaderValues(this.req, HttpConstants.CONTENT_LENGTH);
			if(l!=null && !l.isEmpty()) {
				LimitExceededNotifier notifier = new LimitExceededNotifier(this.context, this.requestLimitSize, this.log);
				DimensioneMessaggiUtils.verifyByContentLength(this.log, l, this.requestLimitSize, notifier, this.context, DimensioneMessaggiUtils.REQUEST);
			}
		}
	}
	@Override
	public void setDiagnosticProducer(Context context, MsgDiagnostico msgDiag) {
		if(this.context==null) {
			this.context = context;
		}
		this.msgDiagnostico = msgDiag;
	}
	private InputStream buildInputStream() throws IOException {

		if(this.buffered &&
			this.buffer!=null && this.buffer.size()>0) {
			return new ByteArrayInputStream(this.buffer.toByteArray());
		}

		if(this.is!=null && this.soapReader!=null) {
			return this.is; // stream timeout gia' utilizzato per il soapReader
		}

		/*
		 * Decompressione automatica opt-in del body in ingresso. Wrap eseguito come PRIMO
		 * decoratore (prima di LimitedInputStream/TimeoutInputStream/DiagnosticInputStream)
		 * per due ragioni:
		 *  1) protezione zip-bomb: il LimitedInputStream conta cosi' i byte decompressi e
		 *     blocca espansioni eccessive (un body gzippato piccolo che si espande in
		 *     centinaia di MB);
		 *  2) il TimeoutInputStream misura il tempo di lettura del payload "logico" e non
		 *     quello del wire raw.
		 */
		applyContentEncodingDecompressionRequest();

		if(this.is!=null && this.requestLimitSize!=null && this.requestLimitSize.getSogliaKb()>0) {
			LimitExceededNotifier notifier = new LimitExceededNotifier(this.context, this.requestLimitSize, this.log);
			long limitBytes = this.requestLimitSize.getSogliaKb()*1024; // trasformo kb in bytes
			this.internalLimitedIS = new LimitedInputStream(this.is, limitBytes,
					CostantiPdD.PREFIX_LIMITED_REQUEST,
					this.context,
					notifier);
			this.is = this.internalLimitedIS;
		}
		if(this.is!=null && this.requestReadTimeout!=null && this.requestReadTimeout.getSogliaMs()>0) {
			TimeoutNotifier notifier = new TimeoutNotifier(this.context, this.getProtocolFactory(), 
					this.requestReadTimeout, TimeoutNotifierType.REQUEST, this.log, true);
			this.internalTimeoutIS = new TimeoutInputStream(this.is, this.requestReadTimeout.getSogliaMs(),
					CostantiPdD.PREFIX_TIMEOUT_REQUEST,
					this.context,
					notifier);
			this.is = this.internalTimeoutIS;
		}
		if(this.is!=null && this.useDiagnosticInputStream && this.msgDiagnostico!=null) {
			String idModuloFunzionale =
					IDService.PORTA_APPLICATIVA.equals(this.idModuloAsIDService) ?
							MsgDiagnosticiProperties.MSG_DIAG_RICEZIONE_BUSTE : MsgDiagnosticiProperties.MSG_DIAG_RICEZIONE_CONTENUTI_APPLICATIVI;
			this.internalDiagnosticIS = new DiagnosticInputStream(this.is, idModuloFunzionale, "letturaPayloadRichiesta", true, this.msgDiagnostico,
					(this.log!=null) ? this.log : OpenSPCoop2Logger.getLoggerOpenSPCoopCore(),
					this.context);
			this.is = this.internalDiagnosticIS;
		}
		return this.is;
	}

	/**
	 * Flag impostato a true dopo che {@link #applyContentEncodingDecompressionRequest()} ha
	 * effettivamente applicato la decompressione (cioe' l'header 'Content-Encoding' della
	 * richiesta era supportato e lo stream e' stato wrappato). Usato da {@code DumpRaw.serializeRequest}
	 * per decidere se eseguire il snapshot/restore degli header originali attorno al dump binario
	 * della richiesta in ingresso.
	 */
	private boolean requestContentEncodingDecompressionApplied = false;

	/**
	 * @return true se la decompressione automatica del body della richiesta e' stata applicata
	 *  durante la lettura dello stream (i.e. encoding gestito ricevuto dal client). Usato da
	 *  {@code DumpRaw.serializeRequest} per attivare lo snapshot/restore degli header originali
	 *  attorno al dump binario della richiesta in ingresso.
	 */
	public boolean isRequestContentEncodingDecompressionApplied() {
		return this.requestContentEncodingDecompressionApplied;
	}

	/**
	 * Se {@link #decompressRequestContentEncoding} e' attivo e l'header 'Content-Encoding'
	 * presente in richiesta corrisponde a uno degli encoding gestiti (gzip, x-gzip, deflate),
	 * wrappa {@link #is} con uno stream decomprimente, marca la transazione come "decompressa"
	 * via {@link #requestContentEncodingDecompressionApplied} e rimuove subito 'Content-Encoding'
	 * e 'Content-Length' dalla mappa header del protocol context: i moduli a valle (validazione,
	 * trasformazione, connettore in uscita) devono vedere la mappa pulita perche' il body e' ora
	 * decompresso e la length wire non e' piu' significativa.
	 * <p>
	 * La preservazione degli header originali nel dump in ingresso e' invece responsabilita' di
	 * {@code DumpRaw.serializeRequest(...)}, che effettua uno snapshot della mappa prima di
	 * triggerare la lettura dello stream e ripristina la mappa originale durante la registrazione
	 * del dump binario.
	 * <p>
	 * Encoding non gestiti producono IOException con diagnostico contentEncoding.unsupported.
	 */
	private void applyContentEncodingDecompressionRequest() throws IOException {
		if(!this.decompressRequestContentEncoding || this.is==null) {
			return;
		}
		// tutte le righe dell'header: con più righe (es. 'deflate' e 'gzip') le codifiche sono multiple e non gestibili
		String contentEncoding = getRequestContentEncoding();
		ContentEncodingType type = ContentEncodingDecoder.classify(contentEncoding);
		if(ContentEncodingType.NONE.equals(type)) {
			return;
		}
		if(!ContentEncodingType.SUPPORTED.equals(type)) {
			emitDecompressionUnsupportedDiagnostic(contentEncoding);
			throw new IOException(ContentEncodingDecoder.getNotManageableReason(contentEncoding));
		}
		String contentLengthWire = TransportUtils.getHeaderFirstValue(this.req, HttpConstants.CONTENT_LENGTH);
		ContentEncodingWireDigest wireDigest = newRequestWireDigest();
		try {
			this.is = ContentEncodingDecoder.decode(this.is, contentEncoding, wireDigest);
		} catch(UtilsException e) {
			throw new IOException("Errore durante la decompressione del body della richiesta (Content-Encoding: "+contentEncoding+"): "+e.getMessage(), e);
		}
		if(wireDigest!=null) {
			// completato quando il contenuto decompresso viene letto fino alla fine
			this.context.addObject(org.openspcoop2.core.constants.Costanti.CONTENT_ENCODING_WIRE_DIGEST_REQUEST, wireDigest);
		}
		this.requestContentEncodingDecompressionApplied = true;
		cleanupRequestContentEncodingHeaders();
		emitDecompressionDecompressedDiagnostic(contentEncoding, contentLengthWire);
	}

	/** Valore dell'header 'Content-Encoding' della richiesta, con le eventuali righe multiple unite da virgola. */
	private String getRequestContentEncoding() {
		return ContentEncodingDecoder.toHeaderValue(TransportUtils.getHeaderValues(this.req, HttpConstants.CONTENT_ENCODING));
	}

	/**
	 * Se il protocollo verifica un digest del contenuto (vedi {@link org.openspcoop2.protocol.sdk.config.IProtocolManager#getHttpDigestHeaderName()})
	 * e l'header è presente nella richiesta, restituisce l'oggetto su cui calcolare il digest dei byte ricevuti durante la decompressione:
	 * dopo la decompressione i byte ricevuti non sono più disponibili e il digest non potrebbe più essere verificato.
	 */
	private ContentEncodingWireDigest newRequestWireDigest() {
		if(this.context==null || this.requestInfo==null || this.requestInfo.getProtocolFactory()==null) {
			return null;
		}
		try {
			String digestHeaderName = this.requestInfo.getProtocolFactory().createProtocolManager().getHttpDigestHeaderName();
			if(digestHeaderName==null) {
				return null;
			}
			return ContentEncodingWireDigest.newInstance(TransportUtils.getHeaderFirstValue(this.req, digestHeaderName));
		} catch(ProtocolException e) {
			if(this.log!=null) {
				this.log.error("Lettura dell'header digest del protocollo fallita: "+e.getMessage(),e);
			}
			return null;
		}
	}

	/**
	 * Rimuove 'Content-Encoding' e 'Content-Length' dalla mappa header del
	 * {@link RequestInfo#getProtocolContext()}, una volta che il dump in ingresso li ha gia'
	 * registrati. Invocazione idempotente: il chiamante puo' chiamarla incondizionatamente,
	 * funziona come no-op se la decompressione non e' stata applicata.
	 */
	public void cleanupRequestContentEncodingHeaders() {
		if(!this.requestContentEncodingDecompressionApplied) {
			return;
		}
		if(this.requestInfo==null || this.requestInfo.getProtocolContext()==null) {
			return;
		}
		Map<String, List<String>> headers = this.requestInfo.getProtocolContext().getHeaders();
		if(headers==null) {
			return;
		}
		TransportUtils.removeObject(headers, HttpConstants.CONTENT_ENCODING);
		TransportUtils.removeObject(headers, HttpConstants.CONTENT_LENGTH);
	}

	private void emitDecompressionDecompressedDiagnostic(String contentEncoding, String contentLengthWire) {
		if(this.msgDiagnostico==null) {
			return;
		}
		String wireDesc = (contentLengthWire!=null && !contentLengthWire.trim().isEmpty())
				? "size: "+contentLengthWire.trim()+" bytes"
				: "transfer-encoding: chunked";
		try {
			this.msgDiagnostico.addKeyword(CostantiPdD.KEY_CONTENT_ENCODING, contentEncoding);
			this.msgDiagnostico.addKeyword(CostantiPdD.KEY_CONTENT_LENGTH_WIRE, wireDesc);
			this.msgDiagnostico.logPersonalizzato("contentEncoding.decompressed");
		} catch(Exception diagEx) {
			if(this.log!=null) {
				this.log.warn("Emissione diagnostico 'contentEncoding.decompressed' fallita: "+diagEx.getMessage(),diagEx);
			}
		}
	}

	private void emitDecompressionUnsupportedDiagnostic(String contentEncoding) {
		if(this.msgDiagnostico==null) {
			return;
		}
		try {
			this.msgDiagnostico.addKeyword(CostantiPdD.KEY_CONTENT_ENCODING, contentEncoding);
			this.msgDiagnostico.addKeyword(CostantiPdD.KEY_SUPPORTED_ENCODINGS, ContentEncodingDecoder.getSupportedDecompressList());
			this.msgDiagnostico.logPersonalizzato(ContentEncodingUtilities.getDiagnosticoNonGestibile(contentEncoding));
		} catch(Exception diagEx) {
			if(this.log!=null) {
				this.log.warn("Emissione diagnostico sul Content-Encoding non gestibile fallita: "+diagEx.getMessage(),diagEx);
			}
		}
	}
	
	@Override
	public IDService getIdModuloAsIDService(){
		return this.idModuloAsIDService;
	}
	
	@Override
	public String getIdModulo(){
		return this.idModulo;
	}
	
	@Override
	public void updateRequestInfo(RequestInfo requestInfo) throws ConnectorException{
		this.requestInfo = requestInfo;
		if(IDService.PORTA_APPLICATIVA.equals(this.idModuloAsIDService)){
			this.requestMessageType = this.getRequestInfo().getProtocolRequestMessageType();
		}
		else{
			this.requestMessageType = this.getRequestInfo().getIntegrationRequestMessageType();
		}
	}
	
	@Override
	public RequestInfo getRequestInfo(){
		return this.requestInfo;
	}
	
	@Override
	public MessageType getRequestMessageType() {
		return this.requestMessageType;
	}
	
	@Override
	public Object getAttribute(String key) throws ConnectorException {
		return this.req.getAttribute(key);
	}
	
	@Override
	public List<String> getHeaderValues(String key) throws ConnectorException{
		return TransportUtils.getHeaderValues(this.req, key);
	}
	
	@Override
	public List<String> getParameterValues(String key) throws ConnectorException{
		return TransportUtils.getParameterValues(this.req, key);
	}

	@Override
	public IProtocolFactory<?> getProtocolFactory() {
		return this.requestInfo.getProtocolFactory();
	}
	
	@Override
	public String getContentType() throws ConnectorException{
		try{
			return this.requestInfo.getProtocolContext().getContentType(true);
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}
	}
	
	@Override
	public String getSOAPAction() throws ConnectorException{
		try{
			String contentType = this.getContentType();
			return SoapUtils.getSoapAction(this.requestInfo.getProtocolContext(), this.requestMessageType, contentType);
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}
	}
	
	// Controllo completo della struttura dell'Envelope SOAP nel reader: se non impostato vale il default di govway.properties
	private Boolean soapEnvelopeStructureFullCheck = null;
	/**
	 * Va impostato prima della creazione del reader ({@link #getSoapReader()}).
	 */
	public void setSoapEnvelopeStructureFullCheck(boolean soapEnvelopeStructureFullCheck) {
		this.soapEnvelopeStructureFullCheck = soapEnvelopeStructureFullCheck;
	}
	
	@Override
	public OpenSPCoop2MessageSoapStreamReader getSoapReader() throws ConnectorException{
		try{
			if(this.openspcoopProperties.useSoapMessageReader()) {
				if(this.buffered) {
					return null; // deve essere chiamato prima
				}
				
				if(this.soapReader!=null) {
					return this.soapReader;
				}
				
				if(!this.decompressRequestContentEncoding &&
						MessageContentCompressedException.getCompressedContentEncoding(getRequestContentEncoding())!=null) {
					// Contenuto compresso senza decompressione: il lettore fallirebbe sui byte compressi perdendo quelli già letti.
					// Senza lettore lo stream resta integro e la costruzione del messaggio segnala esplicitamente il contenuto compresso.
					// Se la decompressione viene abilitata successivamente (proprietà dell'API) viene applicata alla lettura del messaggio.
					return null;
				}

				String contentType = getContentType();
				if(contentType!=null) {
					this.soapReader = new OpenSPCoop2MessageSoapStreamReader(OpenSPCoop2MessageFactory.getDefaultMessageFactory(), contentType, 
							this.buildInputStream(), this.openspcoopProperties.getSoapMessageReaderBufferThresholdKb());
					this.soapReader.setEnvelopeStructureFullCheck(this.soapEnvelopeStructureFullCheck!=null ? 
							this.soapEnvelopeStructureFullCheck : this.openspcoopProperties.isSoapMessageEnvelopeStructureReaderFullCheck());
					try {
						this.soapReader.read();
					}finally {
						// anche in caso di eccezione devo cmq aggiornare is
						this.is = this.soapReader.getBufferedInputStream();
					}
				}
				return this.soapReader;
			}
			return null;
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}
	}
	
	@Override
	public OpenSPCoop2MessageParseResult getRequest(NotifierInputStreamParams notifierInputStreamParams) throws ConnectorException{
		Map<String, List<String>> savedHeaders = applyContentTypeOverrideForParser();
		try{
			OpenSPCoop2MessageParseResult pr = org.openspcoop2.pdd.core.Utilities.getOpenspcoop2MessageFactory(this.log,this.requestInfo, MessageRole.REQUEST).createMessage(this.requestMessageType,
					this.requestInfo.getProtocolContext(),
					this.buildInputStream(),notifierInputStreamParams, this.soapReader,
					this.openspcoopProperties.getAttachmentsProcessingMode());
			this.dataIngressoRichiesta = DateManager.getDate();
			return pr;
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}finally{
			restoreContentTypeOverrideForParser(savedHeaders);
		}
	}

	// Metodo utile per il dump
	public OpenSPCoop2MessageParseResult getRequest(DumpByteArrayOutputStream buffer,NotifierInputStreamParams notifierInputStreamParams) throws ConnectorException{
		try{
			InputStream in = null;
			try{
				Utilities.writeAsByteArrayOuputStream(buffer, this.buildInputStream(),false); // se l'input stream is empty ritorna null grazie al parametro false
				if(buffer.size()>0) {
					if(buffer.isSerializedOnFileSystem()) {
						// Lo stream non va chiuso qui: viene consegnato al messaggio creato da createMessage, che lo legge in modo
						// differito (parsing lazy) e lo chiude al termine della lettura
						in = new FileInputStream(buffer.getSerializedFile()); // NOSONAR chiusura a carico del messaggio
					}
					else {
						in = new ByteArrayInputStream(buffer.toByteArray());
					}
				}
			}catch(Throwable t){
				OpenSPCoop2MessageParseResult result = new OpenSPCoop2MessageParseResult();
				result.setParseException(ParseExceptionUtils.buildParseException(t,MessageRole.REQUEST));
				return result;
			}
			Map<String, List<String>> savedHeaders = applyContentTypeOverrideForParser();
			try{
				OpenSPCoop2MessageParseResult pr = org.openspcoop2.pdd.core.Utilities.getOpenspcoop2MessageFactory(this.log,this.requestInfo, MessageRole.REQUEST).createMessage(this.requestMessageType,
					this.requestInfo.getProtocolContext(),
					in,notifierInputStreamParams,this.soapReader,
					this.openspcoopProperties.getAttachmentsProcessingMode());
				this.dataIngressoRichiesta = DateManager.getDate();
				return pr;
			}finally{
				restoreContentTypeOverrideForParser(savedHeaders);
			}
		}catch(Throwable t){
			/**throw new ConnectorException(e.getMessage(),e);*/
			OpenSPCoop2MessageParseResult result = new OpenSPCoop2MessageParseResult();
			result.setParseException(ParseExceptionUtils.buildParseException(t,MessageRole.REQUEST));
			return result;
		}	
	}

	@Override
	public DumpByteArrayOutputStream getRequest() throws ConnectorException{
		return getRequest(true);
	}
	
	@Override
	public DumpByteArrayOutputStream getRequest(boolean consume) throws ConnectorException{
		if(this.buffered) {
			return this.buffer;
		}
		DumpByteArrayOutputStream bout = null; 
		try{
			this.dataIngressoRichiesta = DateManager.getDate();
			
			bout = new DumpByteArrayOutputStream(this.soglia, this.repositoryFile, this.idTransazione, 
					TipoMessaggio.RICHIESTA_INGRESSO_DUMP_BINARIO.getValue());
			Utilities.writeAsByteArrayOuputStream(bout, this.buildInputStream(),false); // se l'input stream is empty ritorna null grazie al parametro false
			bout.flush();
			return bout;
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}finally {
			try {
				if(bout!=null) {
					bout.close();
				}
			}catch(Throwable t) {
				// ignore
			}
			if(!consume) {
				this.buffer = bout;
				this.buffered = true;
			}
		}
	}
	
	@Override
	public Date getDataIngressoRichiesta(){	
		return this.dataIngressoRichiesta;
	}
	
	@Override
	public URLProtocolContext getURLProtocolContext() throws ConnectorException{
		try{
			return this.requestInfo.getProtocolContext();
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}
	}
	
	@Override
	public Credential getCredential() throws ConnectorException{
		try{
			return this.requestInfo.getProtocolContext().getCredential();
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}	
	}
	
	@Override
	public String getSource() throws ConnectorException{
		try{
			 return this.requestInfo.getProtocolContext().getSource();
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}	
	}
	
	@Override
	public String getProtocol() throws ConnectorException{
		return this.req.getProtocol();
	}
	
	@Override
	public int getContentLength() throws ConnectorException{
		return this.req.getContentLength();
	}
	
	@Override
	public void close() throws ConnectorException{
		try{
			if(this.is!=null){
				isCloseSafe();
			}
		}catch(Exception e){
			throw new ConnectorException(e.getMessage(),e);
		}	
	}
	private void isCloseSafe() {
		try{
			this.is.close();
			this.is = null;
		}catch(Exception e){
			// ignore
		}
	}
	
	@Override
	public String getRemoteAddress() throws ConnectorException{
		return this.req.getRemoteAddr();
	}
	
	public HttpServletRequest getHttpServletRequest(){
		return this.req;
	}


	/**
	 * Se è valorizzato {@link #contentTypeForParser}, sostituisce temporaneamente la Map degli header
	 * del {@link RequestInfo#getProtocolContext()} con una copia che riporta il Content-Type override.
	 *
	 * @return riferimento alla Map originale, da passare a {@link #restoreContentTypeOverrideForParser(Map)}
	 *         per il ripristino, oppure null se nessuna sostituzione è avvenuta.
	 */
	private Map<String, List<String>> applyContentTypeOverrideForParser() {
		if(this.contentTypeForParser==null || this.requestInfo==null || this.requestInfo.getProtocolContext()==null) {
			return null;
		}
		Map<String, List<String>> original = this.requestInfo.getProtocolContext().getHeaders();
		if(original==null) {
			return null;
		}
		Map<String, List<String>> patched = new HashMap<>(original);
		TransportUtils.removeObject(patched, HttpConstants.CONTENT_TYPE);
		TransportUtils.addHeader(patched, HttpConstants.CONTENT_TYPE, this.contentTypeForParser);
		this.requestInfo.getProtocolContext().setHeaders(patched);
		return original;
	}

	/**
	 * Ripristina la Map degli header del {@link RequestInfo#getProtocolContext()} al valore precedente
	 * la chiamata a {@link #applyContentTypeOverrideForParser()}.
	 */
	private void restoreContentTypeOverrideForParser(Map<String, List<String>> savedHeaders) {
		if(savedHeaders!=null && this.requestInfo!=null && this.requestInfo.getProtocolContext()!=null) {
			this.requestInfo.getProtocolContext().setHeaders(savedHeaders);
		}
	}
}

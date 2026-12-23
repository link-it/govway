from mitmproxy import http
import base64

USERNAME = "UTENTEGOVWAY"
PASSWORD = "PASSWORDGOVWAY"
AUTH_HEADER = f"Basic {base64.b64encode(f'{USERNAME}:{PASSWORD}'.encode()).decode()}"
PROXY_AUTHORIZATION = "Proxy-Authorization"

try:
    # Tentativo di utilizzare HTTPResponse (per versioni più recenti)
    from mitmproxy.http import HTTPResponse
    ResponseClass = HTTPResponse
except ImportError:
    # Fallback a Response (per versioni più vecchie)
    from mitmproxy.http import Response
    ResponseClass = Response


def proxy_authentication_required():
    return ResponseClass.make(
        407,  # Codice di errore per autenticazione richiesta
        b"",
        {
            "Proxy-Authenticate": 'Basic realm="Access to proxy"'
        }
    )


def http_connect(flow: http.HTTPFlow) -> None:
    # Backend https: come un proxy reale, le credenziali vengono verificate sul CONNECT che apre il tunnel,
    # l'unica richiesta che il proxy riceve in chiaro
    if flow.request.headers.get(PROXY_AUTHORIZATION) != AUTH_HEADER:
        flow.response = proxy_authentication_required()


def request(flow: http.HTTPFlow) -> None:
    if flow.request.method == "CONNECT":
        return
    if flow.request.scheme == "https":
        # Richiesta all'interno del tunnel (visibile solo perche' mitmproxy decifra il traffico): le credenziali del proxy
        # non devono essere inoltrate al backend
        if PROXY_AUTHORIZATION in flow.request.headers:
            flow.response = ResponseClass.make(
                400,
                b"Header Proxy-Authorization inoltrato al backend all'interno del tunnel https",
                {
                    "Content-Type": "text/plain"
                }
            )
        return
    # Backend http: le credenziali sono nella richiesta inviata al proxy
    if flow.request.headers.get(PROXY_AUTHORIZATION) != AUTH_HEADER:
        flow.response = proxy_authentication_required()

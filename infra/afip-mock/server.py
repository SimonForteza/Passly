"""Servicio AFIP de demostración, sin dependencias de terceros."""

import hashlib
import os
import re
import shutil
import time
from decimal import Decimal, InvalidOperation
from http.server import BaseHTTPRequestHandler, ThreadingHTTPSServer
from pathlib import Path
from xml.etree import ElementTree
from xml.parsers import expat

SOAP = "http://schemas.xmlsoap.org/soap/envelope/"
AFIP = "urn:passly:afip:v1"
WSDL = Path(__file__).resolve().parents[2] / "backend/src/main/resources/afip/afip.wsdl"
MODE = os.getenv("AFIP_MOCK_MODO", "normal")
SLOW_SECONDS = float(os.getenv("AFIP_MOCK_DEMORA_SEGUNDOS", "5"))
MAX_BODY = 16_384


def reject_doctype(*_args):
    raise ValueError("DTD deshabilitado")


def parse_request(xml):
    parser = expat.ParserCreate()
    parser.StartDoctypeDeclHandler = reject_doctype
    parser.Parse(xml, True)
    envelope = ElementTree.fromstring(xml)
    if envelope.tag != f"{{{SOAP}}}Envelope":
        raise ValueError("Envelope SOAP incorrecto")
    body = envelope.find(f"{{{SOAP}}}Body")
    if body is None or len(body) != 1 or body[0].tag != f"{{{AFIP}}}AutorizarRequest":
        raise ValueError("Operación SOAP inválida")
    request = body[0]
    order = int(request.findtext(f"{{{AFIP}}}ordenId", ""))
    total = Decimal(request.findtext(f"{{{AFIP}}}total", ""))
    if order <= 0 or not total.is_finite() or total < 0:
        raise ValueError("Importe u orden inválidos")
    return order, request.findtext(f"{{{AFIP}}}cuit", "")


def cuit_valido(cuit):
    if not re.fullmatch(r"[0-9]{11}", cuit):
        return False
    weights = (5, 4, 3, 2, 7, 6, 5, 4, 3, 2)
    check = (11 - sum(int(digit) * weight for digit, weight in zip(cuit, weights))) % 11
    return check == int(cuit[-1])


def cae(orden, cuit):
    # La misma orden obtiene el mismo CAE incluso si se pierde el ACK JMS.
    digest = hashlib.sha256(f"{cuit}:{orden}".encode()).digest()
    return f"{int.from_bytes(digest, 'big') % 10**14:014d}"


class AfipHandler(BaseHTTPRequestHandler):
    def reply(self, status, xml):
        self.send_response(status)
        self.send_header("Content-Type", "text/xml; charset=utf-8")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Content-Length", str(len(xml)))
        self.end_headers()
        try:
            self.wfile.write(xml)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def soap(self, status, body):
        self.reply(status, (
            f'<s:Envelope xmlns:s="{SOAP}" xmlns:a="{AFIP}">'
            f'<s:Body>{body}</s:Body></s:Envelope>'
        ).encode())

    def fault(self, kind, detail, message):
        self.soap(500, (
            f"<s:Fault><faultcode>s:{kind}</faultcode><faultstring>{message}</faultstring>"
            f"<detail><a:{detail}>{message}</a:{detail}></detail></s:Fault>"
        ))

    def do_GET(self):
        if self.path != "/afip?wsdl":
            self.send_error(404)
            return
        # Recurso fijo del build. Se entrega como descarga, sin interpretar su contenido.
        with WSDL.open("rb") as contrato:
            self.send_response(200)
            self.send_header("Content-Type", "application/wsdl+xml")
            self.send_header("Content-Disposition", 'attachment; filename="afip.wsdl"')
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Content-Length", str(os.fstat(contrato.fileno()).st_size))
            self.end_headers()
            shutil.copyfileobj(contrato, self.wfile)

    def do_POST(self):
        if self.path != "/afip":
            self.send_error(404)
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if not 0 < length <= MAX_BODY:
                raise ValueError("Tamaño SOAP inválido")
            order, cuit = parse_request(self.rfile.read(length))
        except (ValueError, InvalidOperation, expat.ExpatError, ElementTree.ParseError):
            self.fault("Client", "SolicitudInvalida", "Solicitud SOAP inválida")
            return

        if MODE == "tecnico":
            self.fault("Server", "ServicioNoDisponible", "AFIP temporalmente no disponible")
            return
        if MODE == "negocio" or not cuit_valido(cuit):
            self.fault("Client", "CuitInvalido", "CUIT inválido")
            return
        if MODE == "lento":
            time.sleep(SLOW_SECONDS)
        self.soap(200, f"<a:AutorizarResponse><a:cae>{cae(order, cuit)}</a:cae></a:AutorizarResponse>")


if __name__ == "__main__":
    if MODE not in {"normal", "negocio", "tecnico", "lento"}:
        raise SystemExit("AFIP_MOCK_MODO debe ser normal, negocio, tecnico o lento")
    with ThreadingHTTPSServer(
        (os.getenv("AFIP_MOCK_HOST", "127.0.0.1"), 8088),
        AfipHandler,
        certfile=os.environ["AFIP_TLS_CERT"],
        keyfile=os.environ["AFIP_TLS_KEY"],
    ) as servidor:
        servidor.serve_forever()

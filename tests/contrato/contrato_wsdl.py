"""Prueba de contrato SOAP, lado proveedor (eje B).

Le pega al mock de AFIP que levanta el Compose y valida cada mensaje real contra el esquema del
WSDL publicado. El lado consumidor (que el pedido de Passly cumpla el mismo esquema) lo prueba
MensajeriaIntegrationTest.elPedidoSoapCumpleElEsquemaDelWsdl.

Uso: python contrato_wsdl.py --url https://localhost:8088/afip --ca afip.pem --wsdl <ruta del repo>
Necesita lxml (pip install lxml). Sale con codigo 1 si algun mensaje no cumple el contrato.
"""

import argparse
import ssl
import sys
import urllib.error
import urllib.request

from lxml import etree

SOAP = "http://schemas.xmlsoap.org/soap/envelope/"
AFIP = "urn:passly:afip:v1"
XS = "http://www.w3.org/2001/XMLSchema"
SIN_ENTIDADES = etree.XMLParser(resolve_entities=False, no_network=True, load_dtd=False)


def cuit_con_digito(base10):
    pesos = (5, 4, 3, 2, 7, 6, 5, 4, 3, 2)
    digito = (11 - sum(int(d) * p for d, p in zip(base10, pesos))) % 11
    if digito == 10:
        raise ValueError("base sin digito verificador valido")
    return base10 + str(digito)


def pedido(orden, cuit, total="1234.50"):
    return (
        f'<s:Envelope xmlns:s="{SOAP}" xmlns:a="{AFIP}"><s:Body><a:AutorizarRequest>'
        f"<a:ordenId>{orden}</a:ordenId><a:cuit>{cuit}</a:cuit><a:total>{total}</a:total>"
        "</a:AutorizarRequest></s:Body></s:Envelope>"
    ).encode()


def enviar(url, cuerpo, contexto):
    solicitud = urllib.request.Request(url, data=cuerpo, method="POST", headers={
        "Content-Type": "text/xml; charset=utf-8",
        "SOAPAction": "urn:passly:afip:v1:Autorizar",
    })
    try:
        with urllib.request.urlopen(solicitud, context=contexto, timeout=10) as respuesta:
            return respuesta.status, respuesta.read()
    except urllib.error.HTTPError as error:
        return error.code, error.read()


def contenido_del_body(xml):
    sobre = etree.fromstring(xml, SIN_ENTIDADES)
    cuerpo = sobre.find(f"{{{SOAP}}}Body")
    hijos = [hijo for hijo in cuerpo if isinstance(hijo.tag, str)]
    if len(hijos) != 1:
        raise AssertionError(f"el Body tiene {len(hijos)} elementos, se esperaba 1")
    return hijos[0]


def main():
    argumentos = argparse.ArgumentParser()
    argumentos.add_argument("--url", required=True)
    argumentos.add_argument("--ca", required=True)
    argumentos.add_argument("--wsdl", required=True)
    opciones = argumentos.parse_args()

    contexto = ssl.create_default_context(cafile=opciones.ca)
    with open(opciones.wsdl, "rb") as archivo:
        wsdl_repo = archivo.read()
    esquema = etree.XMLSchema(etree.fromstring(wsdl_repo, SIN_ENTIDADES).find(f".//{{{XS}}}schema"))

    fallas = []

    def verificar(nombre, condicion, detalle=""):
        print(("OK    " if condicion else "FALLA ") + nombre + (f" ({detalle})" if detalle and not condicion else ""))
        if not condicion:
            fallas.append(nombre)

    # 1. El WSDL publicado es el mismo contrato que compila el cliente.
    with urllib.request.urlopen(opciones.url + "?wsdl", context=contexto, timeout=10) as respuesta:
        publicado = respuesta.read()
    verificar("el ?wsdl publicado es el WSDL del repo", publicado.strip() == wsdl_repo.strip())

    # 2. Pedidos de esta prueba: tambien tienen que cumplir el contrato.
    valido = cuit_con_digito("2099999998")
    casos = {
        "autorizacion": (pedido(4242, valido), 200, "AutorizarResponse", None),
        "CUIT invalido": (pedido(4243, "20000000000"), 500, "Fault", "CuitInvalido"),
        "pedido mal formado": (pedido(-1, valido), 500, "Fault", "SolicitudInvalida"),
    }
    for nombre, (cuerpo, _, _, _) in casos.items():
        if nombre != "pedido mal formado":
            elemento = contenido_del_body(cuerpo)
            verificar(f"pedido '{nombre}' cumple el esquema", esquema.validate(elemento), str(esquema.error_log))

    # 3. Respuestas del proveedor: status, forma SOAP y esquema del WSDL.
    for nombre, (cuerpo, status, raiz, detalle) in casos.items():
        codigo, xml = enviar(opciones.url, cuerpo, contexto)
        verificar(f"{nombre}: status {status}", codigo == status, f"recibido {codigo}")
        elemento = contenido_del_body(xml)
        verificar(f"{nombre}: el Body trae {raiz}", etree.QName(elemento).localname == raiz)
        if raiz == "AutorizarResponse":
            verificar(f"{nombre}: la respuesta cumple el esquema", esquema.validate(elemento), str(esquema.error_log))
            cae = elemento.findtext(f"{{{AFIP}}}cae", "")
            verificar(f"{nombre}: CAE de 14 digitos", cae.isdigit() and len(cae) == 14, cae)
        else:
            verificar(f"{nombre}: faultcode SOAP 1.1", elemento.findtext("faultcode", "").startswith("s:"))
            hijos = [h for h in elemento.find("detail") if isinstance(h.tag, str)]
            verificar(f"{nombre}: un elemento en detail", len(hijos) == 1)
            if hijos:
                verificar(f"{nombre}: detail es {detalle}", etree.QName(hijos[0]).localname == detalle)
                verificar(f"{nombre}: el detail cumple el esquema", esquema.validate(hijos[0]), str(esquema.error_log))

    # 4. XXE: el proveedor tampoco procesa DTD.
    xxe = b'<?xml version="1.0"?><!DOCTYPE s:Envelope [<!ENTITY x SYSTEM "file:///etc/passwd">]>' + pedido(4244, valido)
    codigo, xml = enviar(opciones.url, xxe, contexto)
    verificar("XXE: el mock lo rechaza con un Fault", codigo == 500 and b"Fault" in xml, f"recibido {codigo}")
    verificar("XXE: no devuelve el contenido del archivo", b"root:" not in xml)

    print(f"\n{len(fallas)} falla(s)")
    sys.exit(1 if fallas else 0)


if __name__ == "__main__":
    main()

package com.passly.facturacion.internal.soap;

import com.passly.facturacion.internal.negocio.ClienteAfip;
import com.passly.facturacion.internal.soap.contrato.AutorizarRequest;
import com.passly.facturacion.internal.soap.contrato.AutorizarResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.SoapVersion;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.soap.client.core.SoapActionCallback;
import org.springframework.ws.soap.saaj.SaajSoapMessageFactory;
import org.springframework.ws.transport.http.HttpsUrlConnectionMessageSender;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.xml.namespace.QName;
import java.io.IOException;
import java.math.BigDecimal;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;

@Component
class ClienteAfipSoap implements ClienteAfip {
    private static final String NS = "urn:passly:afip:v1";
    private static final QName CUIT_INVALIDO = new QName(NS, "CuitInvalido");
    private final WebServiceTemplate soap;
    private final String cuit;

    ClienteAfipSoap(@Value("${passly.facturacion.afip-url}") String url,
                    @Value("${passly.facturacion.afip-cuit}") String cuit,
                    @Value("${passly.facturacion.afip-certificado:}") Resource certificado)
            throws GeneralSecurityException, IOException {
        this.soap = plantillaSoap(url);
        if (certificado != null) {
            this.soap.setMessageSender(transporteTls(certificado));
        }
        this.cuit = cuit;
    }

    private static HttpsUrlConnectionMessageSender transporteTls(Resource certificado)
            throws GeneralSecurityException, IOException {
        var confianza = KeyStore.getInstance(KeyStore.getDefaultType());
        confianza.load(null, null);
        try (var contenido = certificado.getInputStream()) {
            confianza.setCertificateEntry("afip", CertificateFactory.getInstance("X.509")
                    .generateCertificate(contenido));
        }
        var gestores = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        gestores.init(confianza);
        var contexto = SSLContext.getInstance("TLS");
        contexto.init(null, gestores.getTrustManagers(), null);
        var transporte = new HttpsUrlConnectionMessageSender();
        transporte.setSslSocketFactory(contexto.getSocketFactory());
        return transporte;
    }

    private static WebServiceTemplate plantillaSoap(String url) {
        // El proveedor SAAJ rechaza los DTD del envelope SOAP antes de entregar el cuerpo a JAXB.
        var mensajes = new SaajSoapMessageFactory();
        mensajes.setSoapVersion(SoapVersion.SOAP_11);
        mensajes.afterPropertiesSet();

        var jaxb = new Jaxb2Marshaller();
        jaxb.setClassesToBeBound(AutorizarRequest.class, AutorizarResponse.class);
        jaxb.setSupportDtd(false);
        jaxb.setProcessExternalEntities(false);

        var plantilla = new WebServiceTemplate(mensajes);
        plantilla.setMarshaller(jaxb);
        plantilla.setUnmarshaller(jaxb);
        plantilla.setDefaultUri(url);
        return plantilla;
    }

    @Override
    public String solicitarFacturacion(Long idOrden, BigDecimal total) {
        var solicitud = new AutorizarRequest();
        solicitud.setOrdenId(idOrden);
        solicitud.setCuit(cuit);
        solicitud.setTotal(total);
        try {
            Object respuesta = soap.marshalSendAndReceive(solicitud, new SoapActionCallback(NS + ":Autorizar"));
            if (respuesta instanceof AutorizarResponse autorizacion
                    && autorizacion.getCae() != null && autorizacion.getCae().matches("[0-9]{14}")) {
                return autorizacion.getCae();
            }
            throw new IllegalStateException("AFIP devolvió un CAE inválido");
        } catch (SoapFaultClientException error) {
            var detalle = error.getSoapFault().getFaultDetail();
            if (SoapVersion.SOAP_11.getClientOrSenderFaultName().equals(error.getFaultCode()) && detalle != null) {
                var entradas = detalle.getDetailEntries();
                if (entradas.hasNext() && CUIT_INVALIDO.equals(entradas.next().getName()) && !entradas.hasNext()) {
                    throw new Rechazo("CUIT inválido");
                }
            }
            throw error;
        }
    }
}

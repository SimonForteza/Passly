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
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;
import org.springframework.ws.transport.http.HttpsUrlConnectionMessageSender;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.beans.factory.DisposableBean;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.xml.namespace.QName;
import java.io.IOException;
import java.math.BigDecimal;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Adapter SOAP hacia AFIP (PAS-50), con resiliencia (PAS-52):
 * <ul>
 *   <li><b>Timeout de 5 s</b> con un {@link TimeLimiter}, y ademas timeouts de conexion (2 s) y de
 *       lectura (5 s) en el transporte HTTP. Antes no habia ninguno: un AFIP colgado dejaba el
 *       hilo del listener JMS esperando para siempre.</li>
 *   <li><b>Circuit breaker:</b> si AFIP viene fallando, los mensajes siguientes fallan en el acto
 *       en vez de esperar 5 s cada uno. Un rechazo fiscal (CUIT invalido) no cuenta como falla.</li>
 *   <li><b>Reintento acotado:</b> lo hace la cola, no este cliente. {@code orden.pagada} tiene 3
 *       entregas con 5 s entre una y otra y despues va a la DLQ (infra/artemis/broker.xml). Un
 *       reintento aca adentro multiplicaria los pedidos a AFIP sin ganar nada.</li>
 *   <li><b>Fallback:</b> {@link ClienteAfip.NoDisponible}. La compra ya esta confirmada; la factura
 *       se revierte y el mensaje vuelve a la cola.</li>
 * </ul>
 */
@Component
class ClienteAfipSoap implements ClienteAfip, DisposableBean {
    private static final String NS = "urn:passly:afip:v1";
    private static final QName CUIT_INVALIDO = new QName(NS, "CuitInvalido");
    private final WebServiceTemplate soap;
    private final String cuit;
    private final Duration timeout;
    private final TimeLimiter limiteDeTiempo;
    private final CircuitBreaker circuito;
    private final ExecutorService hilos = Executors.newFixedThreadPool(4, tarea -> {
        Thread hilo = new Thread(tarea, "afip");
        hilo.setDaemon(true);
        return hilo;
    });

    ClienteAfipSoap(@Value("${passly.facturacion.afip-url}") String url,
                    @Value("${passly.facturacion.afip-cuit}") String cuit,
                    @Value("${passly.facturacion.afip-certificado:}") Resource certificado,
                    @Value("${passly.facturacion.resiliencia.timeout:5s}") Duration timeout,
                    @Value("${passly.facturacion.resiliencia.circuito.abierto-durante:30s}") Duration abiertoDurante)
            throws GeneralSecurityException, IOException {
        this.soap = plantillaSoap(url);
        HttpUrlConnectionMessageSender transporte = certificado != null
                ? transporteTls(certificado)
                : new HttpUrlConnectionMessageSender();
        transporte.setConnectionTimeout(Duration.ofSeconds(2));
        transporte.setReadTimeout(timeout);
        this.soap.setMessageSender(transporte);
        this.cuit = cuit;
        this.timeout = timeout;
        this.limiteDeTiempo = TimeLimiter.of("afip", TimeLimiterConfig.custom()
                .timeoutDuration(timeout)
                .cancelRunningFuture(true)
                .build());
        this.circuito = CircuitBreaker.of("afip", CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(abiertoDurante)
                .ignoreExceptions(Rechazo.class)
                .build());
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
        try {
            return circuito.executeCallable(() -> limiteDeTiempo.executeFutureSupplier(
                    () -> hilos.submit(() -> autorizar(idOrden, total))));
        } catch (CallNotPermittedException abierto) {
            throw new NoDisponible("AFIP viene fallando: circuito abierto", abierto);
        } catch (TimeoutException lenta) {
            throw new NoDisponible("AFIP no respondió en " + timeout.toSeconds() + " s", lenta);
        } catch (RejectedExecutionException saturado) {
            throw new NoDisponible("Demasiadas facturas esperando a AFIP", saturado);
        } catch (RuntimeException falla) {
            // Rechazo fiscal, SOAP Fault tecnico, respuesta con DTD, error de red: igual que antes.
            throw falla;
        } catch (Exception otra) {
            throw new NoDisponible("AFIP no disponible", otra);
        }
    }

    private String autorizar(Long idOrden, BigDecimal total) {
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

    @Override
    public void destroy() {
        hilos.shutdownNow();
    }
}

package com.passly.pagos.internal;

import com.passly.pagos.PasarelaDePagoNoDisponibleException;
import com.passly.pagos.PasarelaDePagoNoDisponibleException.Motivo;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

import java.net.ConnectException;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Resiliencia de las llamadas a la pasarela de pago (PAS-52): <b>timeout de 5 s</b>,
 * <b>reintento acotado</b> y <b>circuit breaker</b>, con Resilience4j.
 *
 * <p>Las capas se aplican en este orden, de afuera hacia adentro:
 * {@code Retry -> CircuitBreaker -> TimeLimiter -> llamada HTTP en un pool acotado}.
 * <ul>
 *   <li><b>TimeLimiter (5 s):</b> si la pasarela no contesta en 5 s, se corta y se cancela el
 *       hilo. Ademas el {@code RestClient} tiene un read timeout de 5 s
 *       ({@link ConfiguracionDePagos}), asi que el hilo del pool tampoco queda colgado: una
 *       lectura bloqueante de {@code HttpURLConnection} no responde a la interrupcion, pero si a su
 *       propio timeout.</li>
 *   <li><b>CircuitBreaker:</b> si fallan la mitad de las ultimas llamadas, se abre y durante un
 *       rato ni se intenta: el comprador recibe el fallback en el acto en vez de esperar 5 s
 *       contra un proveedor que ya sabemos caido. Un rechazo de tarjeta no es una falla: llega
 *       como respuesta 200 con {@code DECLINED}.</li>
 *   <li><b>Retry (2 intentos):</b> solo ante fallas <i>rapidas</i> que garantizan que el cobro no
 *       se proceso (conexion rechazada o 5xx). Nunca ante un timeout: no sabemos si del otro lado
 *       se cobro, y reintentar duplicaria la espera mas alla de los 5 s prometidos.</li>
 * </ul>
 *
 * <p><b>El fallback</b> es {@link PasarelaDePagoNoDisponibleException} con su {@link Motivo}: Ventas
 * la traduce a un 503 con un mensaje claro, y como el cobro va antes de tocar la base, el carrito
 * queda intacto (ver {@code ventas.internal.web.ManejadorDeErroresDeVentas}).
 *
 * <p>Se arma a mano con los modulos core de Resilience4j y no con su starter de Spring Boot: el
 * starter esta hecho para Boot 3 y el proyecto usa Boot 4. Ademas, asi la configuracion entera se
 * lee en un solo archivo.
 */
@Component
public class ResilienciaDePasarela implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ResilienciaDePasarela.class);

    private final TimeLimiter limiteDeTiempo;
    private final Retry reintento;
    private final CircuitBreaker circuitoDeCobros;
    private final CircuitBreaker circuitoDeReversiones;
    private final ThreadPoolExecutor hilos;

    ResilienciaDePasarela(
            @Value("${passly.pagos.resiliencia.timeout:5s}") Duration timeout,
            @Value("${passly.pagos.resiliencia.intentos:2}") int intentos,
            @Value("${passly.pagos.resiliencia.espera-entre-intentos:300ms}") Duration esperaEntreIntentos,
            @Value("${passly.pagos.resiliencia.circuito.ventana:20}") int ventana,
            @Value("${passly.pagos.resiliencia.circuito.minimo-de-llamadas:10}") int minimoDeLlamadas,
            @Value("${passly.pagos.resiliencia.circuito.umbral-de-fallas:50}") float umbralDeFallas,
            @Value("${passly.pagos.resiliencia.circuito.abierto-durante:20s}") Duration abiertoDurante
    ) {
        this.limiteDeTiempo = TimeLimiter.of("pasarela", TimeLimiterConfig.custom()
                .timeoutDuration(timeout)
                .cancelRunningFuture(true)
                .build());

        this.reintento = Retry.of("pasarela", RetryConfig.custom()
                .maxAttempts(intentos)
                .waitDuration(esperaEntreIntentos)
                .retryOnException(ResilienciaDePasarela::esFallaRapida)
                .build());

        CircuitBreakerConfig circuito = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(ventana)
                .minimumNumberOfCalls(minimoDeLlamadas)
                .failureRateThreshold(umbralDeFallas)
                .waitDurationInOpenState(abiertoDurante)
                .permittedNumberOfCallsInHalfOpenState(2)
                .build();
        this.circuitoDeCobros = CircuitBreaker.of("pasarela-cobros", circuito);
        // Separado del de cobros: si los cobros abrieron el circuito, igual hay que poder intentar
        // revertir un cobro que ya se aprobo (la compensacion de VentaServiceImpl).
        this.circuitoDeReversiones = CircuitBreaker.of("pasarela-reversiones", circuito);
        circuitoDeCobros.getEventPublisher().onStateTransition(evento ->
                log.warn("Circuito de la pasarela: {}", evento.getStateTransition()));

        // Pool acotado: si la pasarela esta lenta, a lo sumo 16 hilos esperandola y 32 pedidos en
        // cola. El resto recibe el fallback en el acto en vez de acumular hilos colgados.
        AtomicInteger numero = new AtomicInteger();
        this.hilos = new ThreadPoolExecutor(4, 16, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32),
                tarea -> {
                    Thread hilo = new Thread(tarea, "pasarela-" + numero.incrementAndGet());
                    hilo.setDaemon(true);
                    return hilo;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    /** Ejecuta un cobro con timeout, reintento y circuit breaker. */
    public <T> T cobrar(String referencia, Supplier<T> llamada) {
        return ejecutar(circuitoDeCobros, referencia, llamada);
    }

    /** Ejecuta una reversion; tiene su propio circuito (ver el constructor). */
    public <T> T revertir(String referencia, Supplier<T> llamada) {
        return ejecutar(circuitoDeReversiones, referencia, llamada);
    }

    /** Estado del circuito de cobros, para logs, tests y la demo. */
    public CircuitBreaker.State estadoDelCircuito() {
        return circuitoDeCobros.getState();
    }

    private <T> T ejecutar(CircuitBreaker circuito, String referencia, Supplier<T> llamada) {
        Callable<T> conTimeout = () -> limiteDeTiempo.executeFutureSupplier(() -> hilos.submit(llamada::get));
        Callable<T> conCircuito = CircuitBreaker.decorateCallable(circuito, conTimeout);
        Callable<T> conReintento = Retry.decorateCallable(reintento, conCircuito);
        try {
            return conReintento.call();
        } catch (CallNotPermittedException abierto) {
            throw fallback(referencia, Motivo.CIRCUITO_ABIERTO, abierto);
        } catch (TimeoutException lenta) {
            throw fallback(referencia, Motivo.TIMEOUT, lenta);
        } catch (RejectedExecutionException saturada) {
            throw fallback(referencia, Motivo.SATURADA, saturada);
        } catch (ResourceAccessException sinRespuesta) {
            // El read timeout del RestClient llega aca si gano la carrera contra el TimeLimiter.
            throw fallback(referencia, esFallaRapida(sinRespuesta) ? Motivo.CAIDA : Motivo.TIMEOUT, sinRespuesta);
        } catch (RestClientException caida) {
            throw fallback(referencia, Motivo.CAIDA, caida);
        } catch (RuntimeException otra) {
            throw otra;
        } catch (Exception otra) {
            throw fallback(referencia, Motivo.CAIDA, otra);
        }
    }

    private static PasarelaDePagoNoDisponibleException fallback(String referencia, Motivo motivo, Throwable causa) {
        log.warn("Fallback de la pasarela para {}: {} ({})", referencia, motivo, causa.getClass().getSimpleName());
        return new PasarelaDePagoNoDisponibleException(referencia, motivo, causa);
    }

    /**
     * Una falla rapida asegura que el pedido no llego a procesarse: conexion rechazada o un 5xx
     * de la pasarela. Un timeout (de lectura o del TimeLimiter) no lo asegura.
     */
    static boolean esFallaRapida(Throwable error) {
        if (error instanceof HttpServerErrorException) {
            return true;
        }
        return error instanceof ResourceAccessException && error.getCause() instanceof ConnectException;
    }

    @Override
    public void destroy() {
        hilos.shutdownNow();
    }
}

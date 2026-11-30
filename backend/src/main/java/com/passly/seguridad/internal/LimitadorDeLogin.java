package com.passly.seguridad.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiting de {@code POST /api/auth/login} (PAS-53): frena la fuerza bruta y el credential
 * stuffing con <b>429</b>.
 *
 * <p>Cuenta solo los <b>intentos fallidos</b>, en dos ventanas fijas:
 * <ul>
 *   <li><b>IP + email</b> (5 en 15 min): la fuerza bruta contra una cuenta. Un login correcto
 *       borra el contador de esa cuenta desde esa IP.</li>
 *   <li><b>IP sola</b> (30 en 15 min): una IP que prueba muchas cuentas distintas.</li>
 * </ul>
 * Mientras una ventana esta agotada, el login se rechaza <b>sin verificar la contraseña</b>: si no,
 * el atacante seguiria probando y solo cambiaria el codigo de la respuesta.
 *
 * <p>Que cuente solo fallas evita bloquear a quien entra bien muchas veces (el E2E, un aula con la
 * misma IP publica). En memoria y por instancia: alcanza para una sola instancia del backend; con
 * varias haria falta un store compartido (Redis). La IP sale de {@code getRemoteAddr()}, que detras
 * del nginx de la web es la del cliente porque {@code forward-headers-strategy: native}
 * (RemoteIpValve) lee el {@code X-Forwarded-For} desde la derecha y solo si llega de un proxy
 * interno: lo que el cliente escribe en ese header queda a la izquierda y no cuenta.
 */
@Component
class LimitadorDeLogin {

    private static final Logger log = LoggerFactory.getLogger(LimitadorDeLogin.class);
    /** Por encima de esto se barren las ventanas vencidas, para que el mapa no crezca sin limite. */
    private static final int LIMPIAR_DESDE = 10_000;

    private final int maximoPorCuenta;
    private final int maximoPorIp;
    private final Duration ventana;
    private final Clock reloj;
    private final Map<String, Ventana> fallas = new ConcurrentHashMap<>();

    @Autowired
    LimitadorDeLogin(
            @Value("${passly.seguridad.login.intentos-por-cuenta:5}") int maximoPorCuenta,
            @Value("${passly.seguridad.login.intentos-por-ip:30}") int maximoPorIp,
            @Value("${passly.seguridad.login.ventana:15m}") Duration ventana
    ) {
        this(maximoPorCuenta, maximoPorIp, ventana, Clock.systemUTC());
    }

    LimitadorDeLogin(int maximoPorCuenta, int maximoPorIp, Duration ventana, Clock reloj) {
        this.maximoPorCuenta = maximoPorCuenta;
        this.maximoPorIp = maximoPorIp;
        this.ventana = ventana;
        this.reloj = reloj;
    }

    /** Si hay que rechazar el intento, cuanto falta para poder volver a probar. */
    Optional<Duration> bloqueo(String ip, String email) {
        Instant ahora = reloj.instant();
        Duration porCuenta = restante(claveDeCuenta(ip, email), maximoPorCuenta, ahora);
        Duration porIp = restante(claveDeIp(ip), maximoPorIp, ahora);
        Duration mayor = porCuenta.compareTo(porIp) >= 0 ? porCuenta : porIp;
        return mayor.isZero() ? Optional.empty() : Optional.of(mayor);
    }

    void registrarFalla(String ip, String email) {
        Instant ahora = reloj.instant();
        if (fallas.size() > LIMPIAR_DESDE) {
            fallas.values().removeIf(v -> v.vencida(ahora));
        }
        int deLaCuenta = sumar(claveDeCuenta(ip, email), ahora);
        sumar(claveDeIp(ip), ahora);
        if (deLaCuenta == maximoPorCuenta) {
            // Sin el email: el log no tiene por que tener datos personales para esto.
            log.warn("Login bloqueado por {} intentos fallidos desde {}", deLaCuenta, ip);
        }
    }

    void registrarExito(String ip, String email) {
        fallas.remove(claveDeCuenta(ip, email));
    }

    private Duration restante(String clave, int maximo, Instant ahora) {
        Ventana v = fallas.get(clave);
        if (v == null || v.vencida(ahora) || v.fallas < maximo) {
            return Duration.ZERO;
        }
        return Duration.between(ahora, v.vence);
    }

    private int sumar(String clave, Instant ahora) {
        return fallas.compute(clave, (k, v) -> v == null || v.vencida(ahora)
                ? new Ventana(ahora.plus(ventana), 1)
                : new Ventana(v.vence, v.fallas + 1)).fallas;
    }

    private static String claveDeCuenta(String ip, String email) {
        return "cuenta|" + ip + "|" + email.trim().toLowerCase(Locale.ROOT);
    }

    private static String claveDeIp(String ip) {
        return "ip|" + ip;
    }

    private record Ventana(Instant vence, int fallas) {
        boolean vencida(Instant ahora) {
            return !ahora.isBefore(vence);
        }
    }
}

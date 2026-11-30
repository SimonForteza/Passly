# ADR-014: Límite de intentos fallidos de login (429)

- Estado: Aceptado
- Fecha: 2026-11-29
- Responsables: Equipo Passly (implementación: PAS-53)
- Alcance: `seguridad` (`LimitadorDeLogin`, `AutenticacionController`)
- Tipo: Control de seguridad (rate limiting)

## Contexto

`POST /api/auth/login` es público. Sin límite, cualquiera puede probar contraseñas sin parar
contra una cuenta (fuerza bruta) o probar muchas cuentas desde una IP (credential stuffing). El eje
D pide **429** ante fuerza bruta.

## Fuerzas y restricciones

- No bloquear a quien entra bien muchas veces: el E2E del CI o un aula detrás de una misma IP.
- El backend corre en una sola instancia (el carrito en sesión ya lo exige, ADR-007).
- No revelar si un email existe.

## Alternativas consideradas

### Límite en el proxy (nginx o el de Railway)

Cuenta todos los pedidos, no los fallidos, y no distingue cuentas.

### Bucket4j o Redis

Más potente y sirve para varias instancias, pero agrega una dependencia o un servicio que hoy no
hace falta.

### Bloquear la cuenta

Permite que un atacante bloquee la cuenta de otra persona a propósito. Descartada.

## Decisión

1. `LimitadorDeLogin` cuenta **solo los intentos fallidos**, en dos ventanas fijas de 15 minutos:
   5 por IP + email y 30 por IP.
2. Superado el límite: **429** en ProblemDetail con `Retry-After`. Mientras dura, **ni la contraseña
   correcta entra**: si se verificara igual, el atacante seguiría probando.
3. Un login correcto borra las fallas de esa cuenta desde esa IP.
4. En memoria y por instancia; la IP sale del `X-Forwarded-For` del proxy de confianza.

## Consecuencias positivas

- Frena la fuerza bruta sin bloquear cuentas ajenas.
- Configurable por variables de entorno (`PASSLY_LOGIN_*`).

## Consecuencias negativas

- No sirve con varias instancias del backend (haría falta Redis).
- Detrás de una misma IP pública, 30 fallas de distintas personas bloquean a todas por 15 minutos.

## Evidencia en el repositorio

- `seguridad/internal/LimitadorDeLogin.java`, `AutenticacionController.java`.
- `LimitadorDeLoginTest`, `PruebasDeSeguridadTest`
  (`cincoIntentosFallidosDan429ConRetryAfterYNiLaClaveCorrectaPasa`,
  `unaIpQuePruebaMuchasCuentasTambienSeFrena`) y el caso 429 de la colección de API.
- `docs/seguridad-eje-d.md`, `docs/http/17-seguridad-eje-d.http`.

## Criterio de revisión

Revisar al escalar a varias instancias o si aparecen bloqueos de aulas enteras en producción.

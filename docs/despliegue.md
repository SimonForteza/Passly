# Despliegue de Passly

## Qué está desplegado hoy (30/11)

| Pieza | Dónde | Estado |
| --- | --- | --- |
| Web (nginx) | Railway, `web-production-1548baed.up.railway.app`, con TLS | ✅ |
| Backend | Railway, detrás de la web (`/api`) | ✅ compra, QR, validación, IA con fallback |
| Artemis | Railway, red privada | ✅ outbox y tópico `ticket.emitido` |
| Base | Supabase, session pooler, EE. UU. Oeste | ✅ Flyway V1 a V4 |
| Mock de AFIP | Railway, red privada, con TLS | ✅ facturas AUTORIZADAS con CAE (verificado el 30/11) |
| SMTP de prueba | Railway, red privada | ✅ los mails pendientes se enviaron (verificado el 30/11) |

Las órdenes 2 a 5, confirmadas antes de desplegar el mock de AFIP, no tienen factura.

## Supabase

Usar el **Session Pooler** de Supabase en el puerto 5432 con TLS, según PAS-58. Configurar
`PASSLY_DB_URL=jdbc:postgresql://HOST_DEL_POOLER:5432/postgres?sslmode=require`,
`PASSLY_DB_USER=postgres.REF_DEL_PROYECTO` y `PASSLY_DB_PASSWORD` en Railway.
Usar el host exacto que muestra el panel de Supabase. Flyway aplica las migraciones pendientes
al iniciar el backend. Verificar que termina antes de probar compras.

## Railway

Agregar dos servicios desde el mismo repositorio y entorno. Mantener una réplica del backend
mientras el carrito use sesiones en memoria.

| Servicio | Directorio raíz | Ruta de configuración | Red |
| --- | --- | --- | --- |
| Backend | `/backend` | `/backend/railway.toml` | Dominio HTTPS público, con healthcheck en `/actuator/health/readiness`. |
| Artemis | `/` | `/infra/artemis/railway.toml` | Solo red privada, puerto 61616. |

Adjuntar a Artemis un volumen en `/var/lib/artemis-instance/data` para conservar los mensajes.
Configurar `RAILWAY_RUN_UID=0` para que el arranque ceda el directorio al usuario de Artemis.
El proceso del broker corre como ese usuario sin privilegios.
El archivo `broker.xml` se incorpora desde el repositorio en cada build. Configurar
`ARTEMIS_USER`, `ARTEMIS_PASSWORD` y `ANONYMOUS_LOGIN=false`. Usar un entorno Railway con red dual
stack para el acceptor IPv4 del broker. Mantener la consola de Artemis en la red privada.

Configurar el backend con las siguientes variables:

| Variable | Valor |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `production`. Usar `demo,production` solo en un entorno de demo aislado con datos descartables. |
| `PASSLY_WEB_ORIGEN` | Origen exacto HTTPS de la web, sin barra final. |
| `PASSLY_BROKER_URL` | `tcp://artemis.railway.internal:61616` si el servicio se llama `artemis`. |
| `PASSLY_BROKER_USER`, `PASSLY_BROKER_PASSWORD` | Referencias a las variables de Artemis. |
| `PASSLY_JWT_SECRET`, `PASSLY_QR_SECRET` | Secretos distintos, estables y de al menos 32 caracteres. |
| `PASSLY_SMTP_HOST`, `PASSLY_SMTP_PORT`, `PASSLY_SMTP_AUTH`, `PASSLY_SMTP_TLS` | SMTP del entorno. En una demo se puede usar Mailpit privado en 1025. |
| `PASSLY_SMTP_USER`, `PASSLY_SMTP_PASSWORD`, `PASSLY_CORREO_REMITENTE` | Credenciales del SMTP si las requiere y remitente válido para ese proveedor. |
| `PASSLY_BREVO_ACTIVO`, `PASSLY_BREVO_TODOS` | Con ambas en `true`, cada correo nuevo sale por Brevo a su destinatario. Las direcciones de prueba con dominios reservados usan el SMTP del entorno. |
| `PASSLY_BREVO_API_KEY`, `PASSLY_BREVO_REMITENTE` | Clave transaccional de Brevo y dirección del remitente verificado. Cargar la clave como secreto del backend. |
| `PASSLY_BREVO_DESPUES_DE_ID` | Último ID de `notificaciones.correo` al activar Brevo. Solo los correos posteriores salen por la API. |

Para probar facturación SOAP, agregar el mock de PAS-50 como servicio privado. Con la raíz
del repositorio como contexto, indicar `RAILWAY_DOCKERFILE_PATH=infra/afip-mock/Dockerfile`.
Usar `PASSLY_AFIP_URL=https://afip-mock.railway.internal:8088/afip` en el backend. Proveer al mock
un certificado para ese hostname con `AFIP_TLS_CERT` y `AFIP_TLS_KEY` mediante archivos del servicio.
Si el certificado es privado, montar solo el certificado de confianza en el backend y pasar su
ruta como `PASSLY_AFIP_CERTIFICADO=file:/ruta/afip.pem`. Guardar los secretos del gateway de IA en las variables
del servicio que los consume.

## Vercel y validador móvil

Crear un proyecto Vite con directorio raíz `frontend`. Configurar `VITE_API_BASE_URL` con el
origen HTTPS del backend, sin barra final, y desplegar. El APK no pide servidor: se
compila apuntando a Railway por HTTPS (`app-validador/src/config.ts`). Para otro backend, definir
`EXPO_PUBLIC_PASSLY_API_URL` antes de compilar (ver `app-validador/.env.example`).

Para que el carrito funcione en navegadores que bloquean cookies de terceros, asignar a la web
y a la API dos subdominios HTTPS del mismo dominio registrable, por ejemplo
`app.example.com` y `api.example.com`. El perfil de producción configura `JSESSIONID` con
`HttpOnly; SameSite=None; Secure` y permite CORS con credenciales desde el origen configurado.

## Verificación del despliegue

1. Abrir por HTTPS la web y `/actuator/health/readiness` del backend. Verificar una respuesta
   `Strict-Transport-Security` en ambos servicios.
2. Crear una cuenta de prueba y confirmar el correo desde el enlace recibido. Comprar una
   entrada con el proveedor de pago de prueba, abrir el QR y comprobar el correo de compra.
   En Railway, revisar los eventos de entrega en Brevo para el destinatario que se usó.
3. En el APK, ingresar la URL del backend, autenticarse como validador, elegir el evento,
   escanear el QR y confirmar que un segundo intento informa **YA USADO**.
4. Agregar al README las URLs públicas verificadas de la web y la API.

Referencias: [Railway, red](https://docs.railway.com/networking),
[Railway, volúmenes](https://docs.railway.com/volumes), [Railway, configuración](https://docs.railway.com/config-as-code/reference),
[Artemis, imagen Docker](https://artemis.apache.org/components/artemis/documentation/latest/docker.html)
y [Vercel, Vite](https://vercel.com/docs/frameworks/frontend/vite).

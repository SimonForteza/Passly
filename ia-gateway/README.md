# ia-gateway — Gateway de IA de Passly (PAS-57)

Servicio chico en **Node 22, sin dependencias externas**. Es el único componente que conoce la
API key del proveedor del modelo. El backend (Java) le habla por HTTP en la red interna de
`docker compose`, y su puerto no se publica en el host.

Que esté en otra tecnología que el backend es a propósito: es el componente heterogéneo del
sistema, un punto extra del TP, y se integra solo por un contrato HTTP.

| Ruta | Qué hace |
|---|---|
| `POST /v1/descripciones` | Recibe `{nombre, lugar, fechaHora, notas}` y el header `X-Usuario-Id`, y responde `{descripcion}` |
| `GET /salud` | Healthcheck. Dice si hay un proveedor configurado |

| Respuesta | Cuándo |
|---|---|
| 200 | El modelo respondió |
| 400 | Falta el usuario, el JSON es inválido o un campo vacío o demasiado largo |
| 429 | Más de 10 pedidos por minuto del mismo usuario |
| 502 | El proveedor falló. No se reenvía su cuerpo de error |
| 503 | **No hay API key configurada.** Es el modo por defecto |
| 504 | El proveedor no respondió en 4,5 s |

El backend convierte 502, 503 y 504 en una 503 con un mensaje amable, y la web lo muestra sin
romper el formulario.

## Configuración

| Variable | Default | |
|---|---|---|
| `IA_API_KEY` | vacía | Key de Anthropic. **Sin ella la IA queda deshabilitada (503)** |
| `IA_MODELO` | `claude-haiku-5-5` | Modelo |
| `PUERTO` | `8090` | |

En el compose se cargan desde `PASSLY_IA_API_KEY` y `PASSLY_IA_MODELO` del `.env`, las dos
opcionales.

## Seguridad (OWASP Top 10 para LLM)

- **LLM01, prompt injection**: las instrucciones van solo en el prompt de sistema. Los datos del
  organizador viajan en un bloque `<datos_del_evento>` armado con `JSON.stringify`, con `<` y `>`
  neutralizados para que no se pueda cerrar el bloque desde adentro (`src/prompt.mjs`).
- **LLM02 y LLM07, fuga de datos y del prompt**: el modelo solo recibe lo que escribió el
  organizador. El prompt tiene un marcador; si aparece en una respuesta, el backend la descarta.
- **LLM05, salida insegura**: la valida el backend (`ValidadorDeDescripcion`): largo, URLs, emails
  y respuesta fuera de dominio.
- **LLM10, consumo sin límite**: 10 pedidos por minuto por usuario, `max_tokens` 400 y timeout de
  4,5 s.
- **Logs**: solo usuario, resultado y latencia. Nunca la key ni el texto.

## Tests

```bash
npm test   # node --test, con un proveedor simulado; no llama a ninguna API real
```

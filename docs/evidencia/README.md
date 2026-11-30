# Evidencia de mediciones (PAS-64)

Corrida del **29/11/2026** sobre `develop` (`29fa7af`, más el arreglo de DEF-011 de este PR), en una
sola máquina: Linux, 16 núcleos y 15 GB de RAM. Postgres, Artemis y Mailpit en Docker; el backend
(jar) con el perfil `demo`; la web compilada para producción (`npm run build` + `vite preview`).

**Por qué local y no contra Railway:** desde Buenos Aires, cada request al entorno desplegado tarda
alrededor de 1,5 s por la distancia al servidor (Railway y Supabase, los dos en EE. UU. Oeste). Con eso el umbral de 500 ms no se
puede cumplir y no se estaría midiendo la aplicación sino la red. En local, además, no se cargan
datos de prueba en la base desplegada.

## Resumen

| Medición | Umbral | Resultado | Cumple |
|---|---|---|---|
| Carga (k6): p95, todos los requests | < 500 ms | **14,0 ms** | ✅ |
| Carga (k6): tasa de errores | < 1 % | **0,00 %** (0 de 44.406) | ✅ |
| Lighthouse, accesibilidad (7 pantallas) | ≥ 90 | **100** en las 7 | ✅ |
| axe (WCAG 2.1 A y AA) | sin críticas ni serias | **0 violaciones** (1 encontrada y corregida: DEF-011) | ✅ |
| Responsive 360, 768 y 1280 px | sin scroll horizontal | **21 capturas, sin desborde** | ✅ |
| App móvil (vertical y horizontal) | se ve y funciona | **No ejecutado** | — |

## 1. Carga con k6

Script: [`tests/carga/passly.js`](../../tests/carga/passly.js). **50 usuarios virtuales durante
5 minutos**; cada uno recorre cartelera → detalle de evento → validación de una entrada en la
puerta, con 1 s de pausa entre vueltas. El `setup` compra una entrada; todos validan ese QR (la
primera vez da VÁLIDO y después YA USADO, por el mismo camino: firma, membresía y actualización
atómica). Se eligió validación y no compra porque 5 minutos de compras agotan el cupo del evento y
lo que se mediría serían rechazos 409.

| Endpoint | Mediana | p90 | **p95** | Máximo |
|---|---|---|---|---|
| `GET /api/eventos` (cartelera) | 2,5 ms | 7,2 ms | **11,2 ms** | 79,9 ms |
| `GET /api/eventos/{id}` (detalle) | 1,7 ms | 5,8 ms | **8,6 ms** | 69,3 ms |
| `POST /api/accesos/validaciones` | 7,2 ms | 13,9 ms | **18,6 ms** | 107,5 ms |
| **Todos** | 3,4 ms | 10,4 ms | **14,0 ms** | 107,5 ms |

44.406 requests (147 por segundo), 14.800 vueltas, 59.200 checks en verde y 0 errores. Resumen
completo: [`k6/resumen.txt`](k6/resumen.txt) y [`k6/resumen.json`](k6/resumen.json).

```bash
docker run --rm --network host --user "$(id -u)" -v "$PWD/tests/carga:/carga:ro" \
  -v "$PWD/docs/evidencia/k6:/salida" grafana/k6:1.4.2 run /carga/passly.js
```

**Límite honesto:** el generador de carga y el sistema comparten la máquina, sin red de por medio.
El número dice que la aplicación no es el cuello de botella; en producción hay que sumar la latencia
entre el usuario, Railway y Supabase.

## 2. Accesibilidad: Lighthouse y axe

Script: [`tests/mediciones/medir.mjs`](../../tests/mediciones/medir.mjs). Inicia sesión cuando hace
falta y, en cada pantalla, corre Lighthouse (solo la categoría accesibilidad, con su emulación de
celular) y axe con las reglas WCAG 2.1 A y AA a 1280 px. Tema Oscuro (el de Figma, que entonces se llamaba Normal).

| Pantalla | Usuario | Lighthouse | axe | Informe |
|---|---|---|---|---|
| Cartelera `/` | sin sesión | **100** | 0 | [cartelera](lighthouse/cartelera.html) |
| Detalle de evento `/eventos/1` | sin sesión | **100** | 0 | [detalle](lighthouse/detalle.html) |
| Ingresar `/login` | sin sesión | **100** | 0 | [login](lighthouse/login.html) |
| Carrito y pago `/carrito` (con una entrada) | comprador | **100** | 0 | [carrito](lighthouse/carrito.html) |
| Mis entradas `/mis-ordenes` | comprador | **100** | 0 | [mis-entradas](lighthouse/mis-entradas.html) |
| Gestión del evento `/productoras/1/eventos/1` | organizador | **100** | 0 | [gestion-evento](lighthouse/gestion-evento.html) |
| Validar entradas `/validar` | validador | **100** | 0 | [validar](lighthouse/validar.html) |

Datos crudos: [`accesibilidad.json`](accesibilidad.json). La primera corrida encontró **DEF-011**: el
selector de productora del panel tenía un nombre accesible («Productora: …») que no empezaba por el
texto visible (WCAG 2.5.3). Se corrigió y la segunda corrida quedó limpia.

```bash
cd tests/mediciones && npm ci && WEB_URL=http://localhost:4173 CHROME_PATH=/ruta/a/chrome npm run medir
```

## 3. Responsive

Las mismas 7 pantallas a **360, 768 y 1280 px**, de página completa, en [`responsive/`](responsive/)
(`<pantalla>-<ancho>.png`). El script además mide si hay scroll horizontal: ninguna lo tiene. Las
pantallas a 320 px y en los temas se revisaron en PAS-56 (entonces eran tres; el 30/11 quedaron Oscuro y Claro).

## 4. App móvil del validador: **Ejecutado** (30/11)

APK de release compilado el 30/11 e instalado por USB en un celular Android de 6,7" (1080 × 2400). La
app se conecta sola a Railway por HTTPS: sin campo de servidor, solo email y contraseña.

| Paso | Resultado | Captura |
|---|---|---|
| Pantalla de ingreso, con el host de Railway | PASÓ | [01-login-railway.png](movil/01-login-railway.png) |
| Ingreso con `validador@passly.test` contra Railway | PASÓ ("Hola, Vera Validadora") | [02-eventos-railway.png](movil/02-eventos-railway.png) |
| Lista de eventos publicados de su productora | PASÓ (2 eventos) | [02-eventos-railway.png](movil/02-eventos-railway.png) |
| Escanear con la cámara una entrada comprada en Railway, dos veces | PASÓ: VÁLIDO y después YA USADO (lo ejecutó Simón; sin captura) | — |

Pasos para repetirlo: comprar una entrada en la web de Railway, abrir el QR en la notebook, ingresar
en la app con `validador@passly.test`, elegir el evento y escanearlo dos veces.

| Dispositivo | Vertical | Horizontal |
|---|---|---|
| Celular chico (≤ 5,5") | No ejecutado | No ejecutado |
| Celular grande (≥ 6,5") | PASÓ (ingreso, eventos y escaneo) | No ejecutado (la app está fijada en vertical: `orientation: portrait`) |

Si algo se rompe, corregirlo o registrarlo en [`docs/defectos.md`](../defectos.md).

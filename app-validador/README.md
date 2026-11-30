# Passly Validador (app móvil)

App de React Native (Expo SDK 58) para el **validador** en la puerta del evento. Escanea el QR de
la entrada con la cámara del celular y lo valida contra el backend.

**No tiene backend propio.** Usa exactamente los mismos endpoints que la pantalla web `/validar`
(CLAUDE.md §2: "la API no cambia entre una y otra"):

| Paso | Endpoint |
|---|---|
| Ingresar | `POST /api/auth/login` → JWT |
| Productoras de quien valida | `GET /api/productoras/mias` |
| Eventos a validar | `GET /api/eventos?productora={id}` (solo `PUBLICADO`) |
| Validar | `POST /api/accesos/validaciones` `{ idEvento, contenidoQr }` |

Toda la autorización sigue en el backend: rol `VALIDADOR` + membresía en la productora del
evento, uso único atómico en Tickets. La app solo muestra el resultado (VÁLIDO / YA USADO /
OTRO EVENTO / INVÁLIDO). El token vive en memoria y no se guarda nada en el celular.

## Compilar e instalar el APK (Android)

Requisitos: Node 20+, Android SDK (`ANDROID_HOME`), JDK 17+ y el celular con **depuración USB**
activada.

```powershell
cd app-validador
npm install
npx expo prebuild -p android          # genera android/ (no se versiona)
cd android
.\gradlew.bat assembleRelease          # firmado con la clave debug: sirve para instalar por USB
adb install -r app\build\outputs\apk\release\app-release.apk
```

Para desarrollo con recarga en caliente: `npx expo run:android` con el celular conectado.

**No agregar `react-native-safe-area-context`.** Su código C++ genera rutas de más de 260
caracteres y el build falla en Windows (`Filename longer than 260 characters`). Los márgenes de
las barras del sistema se resuelven en `App.tsx` con `StatusBar.currentHeight` y un margen fijo.

## A qué backend se conecta

**Quien valida solo escribe email y contraseña.** La dirección del backend queda fija al compilar
(`src/config.ts`): por defecto es el despliegue de Railway,
`https://web-production-1548baed.up.railway.app`, y la pantalla de ingreso muestra el host
("Conectado a …"). Alcanza con que el celular tenga internet: no hace falta estar en la misma red
que la notebook ni abrir puertos.

Seguridad (criterios de la cátedra, eje D):
- **Solo HTTPS en el APK de release.** `usesCleartextTraffic` está en `false` y `config.ts` rechaza
  una URL `http://` fuera de un build de desarrollo: la contraseña y el JWT nunca viajan en claro.
- **El token vive solo en memoria.** No se guarda nada en el celular; al cerrar la app hay que
  volver a ingresar, y un 401 (token vencido) vuelve al login.
- **La contraseña se borra del formulario** apenas el ingreso sale bien, y no se loguea.
- **Toda la autorización sigue en el backend:** rol `VALIDADOR`, membresía en la productora del
  evento y uso único atómico. El límite de intentos de login (429) también aplica a la app.
- **Sin secretos en la app:** la URL no es un secreto; claves y contraseñas viven solo en el backend.

**Apuntar a otro backend** (por ejemplo, la notebook durante el desarrollo): copiar `.env.example`
a `.env` y definir `EXPO_PUBLIC_PASSLY_API_URL`, después recompilar. Con `http://<IP>:8080` hay que
usar un build de desarrollo (`npx expo run:android`), que admite HTTP plano; el APK de release no.

## Uso

1. Ingresar como `validador@passly.test` / `passly1234` (perfil demo).
2. Elegir el evento.
3. Apuntar al QR (puede estar en la pantalla de la notebook o en otro celular).
4. "Validar siguiente entrada" para el próximo. Si la cámara falla, pegar el contenido
   `PASSLY:v1:…` en "Ingreso manual del QR".

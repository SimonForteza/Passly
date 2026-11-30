# Pruebas de API (PAS-63)

Colección de Postman que recorre **todos los endpoints** de Passly, cada uno con al menos un caso de
éxito y uno de error, con asserts sobre el status y el cuerpo. La corre Newman en el CI (job
`api`) y el reporte queda como artefacto `reporte-newman` (JUnit y JSON).

| Archivo | Qué es |
|---|---|
| `passly.postman_collection.json` | La colección. Se importa en Postman o se corre con Newman |
| `local.postman_environment.json` | URLs y clave del perfil `demo`. No tiene secretos |
| `verificar-cobertura.mjs` | Compara la colección con los controllers y regenera [`docs/pruebas-de-api.md`](../../docs/pruebas-de-api.md) |
| `compose.api.yml` | Ajustes del Compose solo para estas pruebas |
| `ia-con-proveedor-simulado.mjs` | El gateway de IA real con un modelo simulado, para probar el caso de éxito sin API key |
| `fixtures/` | Una portada PNG válida y un archivo que dice ser JPG y no lo es |

## Correrla

```bash
# desde la raíz, con el .env completo (ver README)
docker compose -f docker-compose.yml -f tests/api/compose.api.yml up --build --wait
cd tests/api
npm ci --ignore-scripts
npm test
```

Se corre **entera y en orden**: la carpeta `00 Preparación` inicia sesión con los usuarios del
perfil `demo` y guarda los tokens; las siguientes crean sus propios datos (usuarios, productora,
eventos) con un sufijo único, así que se puede repetir sobre la misma base. Los tokens de
invitación y de orden invitada se leen del correo, desde la API de Mailpit.

Cada request se llama `METODO /ruta · status descripción`. Además del status, un script de la
colección verifica que **todo error sea un ProblemDetail** (`application/problem+json`, el mismo
status en el cuerpo y sin traza).

## Agregar un endpoint

1. Sumar el caso de éxito y el de error a la colección (o al generador, si se usa uno).
2. `node verificar-cobertura.mjs --escribir` regenera la tabla de `docs/pruebas-de-api.md`.
3. Si falta un caso, el CI falla en el paso "Cada endpoint con un caso de éxito y uno de error".

## Dependencias

Newman 6.2.3 trae dependencias con CVE conocidas. Las que tienen versión de parche compatible se
fijan con `overrides` en `package.json` (handlebars, lodash, node-forge, underscore, flatted, qs,
jose). Queda `@faker-js/faker` 5.5.3 (alta, GHSA-qxc2-j82w-r537: ejecución de código si se pasan
plantillas no confiables a `helpers.fake`): la versión corregida rompe Newman. **Se acepta** porque
Newman solo corre en el CI y en las máquinas del equipo, contra una colección versionada en el repo,
y no forma parte de ninguna imagen ni de lo que se despliega.

# ADR-013: Funcionalidad de IA a través de un gateway propio

- Estado: Aceptado
- Fecha: 2026-11-28
- Responsables: Equipo Passly (implementación: PAS-57)
- Alcance: módulo `asistente` y servicio `ia-gateway/` (Node)
- Tipo: Integración con un proveedor de modelos de lenguaje

## Contexto

La consigna pide una funcionalidad de IA "a través de su gateway", probada contra prompt injection
y con fallback (eje E). Se eligió un asistente que sugiere la descripción de un evento a partir de
lo que ya cargó el organizador.

## Fuerzas y restricciones

- La API key del proveedor no puede llegar al backend ni al navegador.
- El modelo no debe recibir datos de otros usuarios ni tener la última palabra: lo que devuelve no
  es confiable (OWASP LLM01, LLM02, LLM05 y LLM07).
- La demo (G1) no puede depender de una cuenta paga.

## Alternativas consideradas

### Llamar al proveedor desde el backend

Menos piezas, pero la key vive en el backend y no hay un lugar único para el límite de uso y los
logs sin contenido.

### Llamarlo desde el navegador

Expone la key. Descartada.

## Decisión

1. **`ia-gateway/` en Node sin dependencias:** es el único que conoce la key. Corta al proveedor a
   los 4,5 s, limita a 10 pedidos por minuto por usuario (429) y loguea sin contenido. No publica
   puerto: solo el backend le habla. Es además el componente en otra tecnología (heterogeneidad).
2. **Módulo `asistente` con `allowedDependencies = {}`:** no lee la base ni otros módulos, así que el
   modelo solo recibe lo que escribió el organizador. Port `ModeloDeLenguaje` y Adapter `GatewayDeIa`
   (2 s de conexión, 5 s de lectura).
3. **Defensas:** instrucciones solo en el prompt de sistema; datos del usuario en un bloque
   delimitado y neutralizado; `ValidadorDeDescripcion` descarta salidas vacías, de más de 800
   caracteres, con URL o email, con el marcador del prompt o `FUERA_DE_DOMINIO`.
4. **Fallback:** sin key, con el gateway caído o con una salida rechazada, 503 y un mensaje para
   escribir la descripción a mano. La sugerencia **nunca se guarda sola**.

## Consecuencias positivas

- La fuga de datos de otros usuarios está descartada por diseño, no por un filtro.
- Funciona sin key: el sistema completo se levanta igual.
- Cambiar de proveedor toca solo el gateway.

## Consecuencias negativas

- Un servicio más para desplegar y monitorear.
- El límite de uso vive en memoria del gateway: con varias instancias haría falta un store compartido.

## Evidencia en el repositorio

- `asistente/`, `ia-gateway/src/`.
- `AsistenteIntegrationTest`, `GatewayDeIaTest`, `ValidadorDeDescripcionTest`,
  `ia-gateway/test/gateway.test.mjs` (job propio en el CI).
- `docs/ia.md` (casos IA-01 a IA-12 y evaluación EV-01 a EV-05).

## Criterio de revisión

Revisar si se suman funcionalidades de IA con datos del sistema: ahí el aislamiento del módulo deja
de alcanzar y hace falta un control de acceso explícito.

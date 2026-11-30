// Proveedores de modelo del gateway (PAS-57).
//
// Un proveedor es un objeto con `generar({ sistema, usuario, signal }) -> Promise<string>`.
// El gateway no sabe cual es: con API key usa el de Anthropic; sin key no hay proveedor y el
// gateway responde 503 sin llamar a nadie (el backend muestra el mensaje amable).

const URL_ANTHROPIC = 'https://api.anthropic.com/v1/messages';

export function proveedorAnthropic({ apiKey, modelo, fetchImpl = fetch }) {
  return {
    nombre: 'anthropic',
    async generar({ sistema, usuario, signal }) {
      const respuesta = await fetchImpl(URL_ANTHROPIC, {
        method: 'POST',
        signal,
        headers: {
          'content-type': 'application/json',
          'x-api-key': apiKey,
          'anthropic-version': '2023-06-01',
        },
        body: JSON.stringify({
          model: modelo,
          // Haiku 5.5 piensa por defecto y ese pensamiento consume max_tokens: con 400 la
          // descripcion podia salir cortada. Para un parrafo corto no hace falta pensar, y
          // apagarlo (permitido con el esfuerzo por defecto) baja la latencia frente al corte
          // de 4,5 s. El margen de max_tokens cubre una descripcion de 800 caracteres.
          max_tokens: 1024,
          thinking: { type: 'disabled' },
          system: sistema,
          messages: [{ role: 'user', content: usuario }],
        }),
      });
      if (!respuesta.ok) {
        // Solo el status: el cuerpo de error del proveedor puede repetir el pedido.
        throw new Error(`proveedor respondio ${respuesta.status}`);
      }
      const cuerpo = await respuesta.json();
      // Solo un texto terminado sirve: "max_tokens" es una descripcion cortada a la mitad y
      // "refusal" es el modelo declinando. Los dos se tratan como falla (fallback amable).
      if (cuerpo.stop_reason !== 'end_turn') {
        throw new Error(`respuesta incompleta del proveedor: ${cuerpo.stop_reason}`);
      }
      const texto = (cuerpo.content ?? [])
        .filter((parte) => parte.type === 'text')
        .map((parte) => parte.text)
        .join('');
      return texto;
    },
  };
}

/** Elige el proveedor segun el entorno. Sin IA_API_KEY devuelve null (IA deshabilitada). */
export function proveedorDesdeEntorno(entorno = process.env) {
  const apiKey = (entorno.IA_API_KEY ?? '').trim();
  if (!apiKey) return null;
  return proveedorAnthropic({ apiKey, modelo: entorno.IA_MODELO || 'claude-haiku-5-5' });
}

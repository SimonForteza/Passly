// Solo para las pruebas de API (PAS-63): el gateway real, con un proveedor de modelo simulado.
// Así el caso de éxito del asistente se prueba sin API key ni red. Lo levanta compose.api.yml.
const fuentes = process.env.GATEWAY_SRC ?? '/app/src';
const { crearGateway } = await import(`${fuentes}/gateway.mjs`);

const proveedor = {
  nombre: 'simulado',
  generar: async () => 'Una noche de música en vivo (texto del proveedor simulado).',
};

crearGateway({ proveedor }).listen(Number(process.env.PUERTO ?? 8090));

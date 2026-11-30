// Punto de entrada del gateway de IA (PAS-57).
import { crearGateway } from './gateway.mjs';
import { proveedorDesdeEntorno } from './proveedores.mjs';

const puerto = Number(process.env.PUERTO ?? 8090);
const proveedor = proveedorDesdeEntorno();

crearGateway({ proveedor }).listen(puerto, () => {
  // Nunca se loguea la key: solo si hay proveedor o no.
  console.log(JSON.stringify({
    evento: 'arranque',
    puerto,
    proveedor: proveedor ? proveedor.nombre : 'sin_configurar (la IA responde 503 y la web muestra el fallback)',
  }));
});

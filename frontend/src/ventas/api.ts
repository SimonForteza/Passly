import { httpClient } from '../lib/http/httpClient';
import { registrarCarrito, actualizarCarrito } from './carritoEstado';
import type {
  AgregarItemRequest,
  CarritoDTO,
  DatosDeTarjetaDTO,
  FacturaDTO,
  OrdenDTO,
  TicketDTO,
} from './types';

export function obtenerCarrito(): Promise<CarritoDTO> {
  return httpClient
    .get<CarritoDTO>('/api/ventas/carrito')
    .then(registrarCarrito);
}

export function agregarItemAlCarrito(
  request: AgregarItemRequest,
): Promise<CarritoDTO> {
  return httpClient
    .post<CarritoDTO>('/api/ventas/carrito/items', request)
    .then(registrarCarrito);
}

// El backend devuelve la foto del carrito antes de invalidar la sesión.
export function vaciarCarrito(): Promise<CarritoDTO> {
  return httpClient.delete<CarritoDTO>('/api/ventas/carrito').then((v) => {
    actualizarCarrito(null);
    return v;
  });
}

/**
 * La Idempotency-Key (PAS-52) identifica el intento: si la respuesta se pierde y se reintenta con
 * la misma clave, el backend devuelve la misma orden en vez de cobrar de nuevo.
 */
export function confirmarCompra(tarjeta: DatosDeTarjetaDTO, claveIdempotencia: string): Promise<OrdenDTO> {
  return httpClient.post<OrdenDTO>('/api/ventas/ordenes', { tarjeta }, {
    headers: { 'Idempotency-Key': claveIdempotencia },
  });
}

export function obtenerOrden(id: number): Promise<OrdenDTO> {
  return httpClient.get<OrdenDTO>(`/api/ventas/ordenes/${id}`);
}

/** Estado de la factura de una orden propia (DEF-019). 404 si todavía no hay factura. */
export function obtenerFacturaDeOrden(idOrden: number): Promise<FacturaDTO> {
  return httpClient.get<FacturaDTO>(`/api/facturas/ordenes/${idOrden}`);
}

export function obtenerTicketsDeOrden(idOrden: number): Promise<TicketDTO[]> {
  return httpClient.get<TicketDTO[]>(`/api/tickets/ordenes/${idOrden}`);
}

export function listarOrdenesDeComprador(
  idComprador: number,
): Promise<OrdenDTO[]> {
  return httpClient.get<OrdenDTO[]>(
    `/api/ventas/compradores/${idComprador}/ordenes`,
  );
}

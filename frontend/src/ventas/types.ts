export interface ItemDeCarritoDTO {
  idTipoEntrada: number;
  idEvento: number;
  nombreTipoEntrada: string;
  precioUnitario: number;
  cantidad: number;
}

export interface CarritoDTO {
  items: ItemDeCarritoDTO[];
  total: number;
  expiraEn: string;
  segundosRestantes: number;
  expirado: boolean;
}

export interface AgregarItemRequest {
  idTipoEntrada: number;
  cantidad: number;
}

/** Espejo de `com.passly.ventas.dto.DatosDeTarjetaDTO`. Nunca se persiste (CarritoPage). */
export interface DatosDeTarjetaDTO {
  numero: string;
  titular: string;
  vencimiento: string;
  codigoSeguridad: string;
}

export interface ItemDeOrdenDTO {
  idTipoEntrada: number;
  idEvento: number;
  nombreTipoEntrada: string;
  precioUnitario: number;
  cantidad: number;
}

export interface CompradorDeOrdenDTO {
  id: number | null;
  email: string;
  nombre: string;
}

/** Espejo de `facturacion.dto.FacturaDTO` (DEF-019). */
export interface FacturaDTO {
  idOrden: number;
  estado: 'PENDIENTE' | 'AUTORIZADA' | 'RECHAZADA';
  cae: string | null;
  motivoRechazo: string | null;
}

export interface OrdenDTO {
  id: number;
  comprador: CompradorDeOrdenDTO;
  items: ItemDeOrdenDTO[];
  total: number;
  creadaEn: string;
}

export type EstadoTicket = 'EMITIDO' | 'USADO';

export interface TicketDTO {
  id: number;
  codigo: string;
  idOrden: number;
  idEvento: number;
  idTipoEntrada: number;
  nombreTipoEntrada: string;
  estado: EstadoTicket;
  emitidoEn: string;
  usadoEn: string | null;
  contenidoQr: string;
  qrBase64: string;
}

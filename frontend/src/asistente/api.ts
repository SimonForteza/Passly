import { httpClient } from '../lib/http/httpClient';

/** Datos del formulario que usa el asistente de IA (PAS-57). Nada se guarda: solo se redacta. */
export interface SugerirDescripcionRequest {
  nombre: string;
  lugar?: string;
  fechaHora?: string;
  notas?: string;
}

export interface DescripcionSugeridaDTO {
  descripcion: string;
}

/**
 * Pide una descripción sugerida. Si el asistente no está disponible (sin proveedor configurado,
 * caído o lento), el backend responde 503 con un `detail` amable que la pantalla muestra tal cual.
 */
export function sugerirDescripcion(request: SugerirDescripcionRequest): Promise<DescripcionSugeridaDTO> {
  return httpClient.post<DescripcionSugeridaDTO>('/api/asistente/descripciones', request);
}

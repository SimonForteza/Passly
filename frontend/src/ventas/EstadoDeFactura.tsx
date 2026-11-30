import { useEffect, useState } from 'react';
import { ApiError } from '../lib/http/ApiError';
import { obtenerFacturaDeOrden } from './api';
import type { FacturaDTO } from './types';

type Vista =
  | { tipo: 'cargando' }
  | { tipo: 'factura'; factura: FacturaDTO }
  | { tipo: 'en-tramite' }
  | { tipo: 'sin-datos' };

/**
 * Estado de la factura de la orden (DEF-019). La factura sale en segundo plano: la compra se
 * confirma sin esperar a AFIP, y AFIP responde por SOAP después. Esta línea cierra ese recorrido
 * hasta el comprador: CAE, rechazo con su motivo o "en trámite". Un error acá no rompe la página.
 */
export function EstadoDeFactura({ idOrden }: { idOrden: number }) {
  const [vista, setVista] = useState<Vista>({ tipo: 'cargando' });

  useEffect(() => {
    let vigente = true;
    obtenerFacturaDeOrden(idOrden)
      .then((factura) => {
        if (vigente) setVista({ tipo: 'factura', factura });
      })
      .catch((error) => {
        if (!vigente) return;
        // 404: la cola todavía no la procesó, o AFIP falló y se reintenta.
        setVista(error instanceof ApiError && error.status === 404 ? { tipo: 'en-tramite' } : { tipo: 'sin-datos' });
      });
    return () => {
      vigente = false;
    };
  }, [idOrden]);

  if (vista.tipo === 'cargando') return null;
  if (vista.tipo === 'sin-datos') {
    return <p className="estado-factura">No pudimos consultar la factura en este momento.</p>;
  }
  if (vista.tipo === 'en-tramite' || vista.factura.estado === 'PENDIENTE') {
    return (
      <p className="estado-factura" role="status">
        <strong>Factura en trámite.</strong> AFIP todavía no la emitió; no tenés que hacer nada.
      </p>
    );
  }
  if (vista.factura.estado === 'AUTORIZADA') {
    return (
      <p className="estado-factura" role="status">
        <strong>Factura emitida por AFIP.</strong> CAE {vista.factura.cae}
      </p>
    );
  }
  return (
    <p className="estado-factura" role="status">
      <strong>AFIP rechazó la factura:</strong> {vista.factura.motivoRechazo}. Tu compra y tus entradas
      siguen siendo válidas.
    </p>
  );
}

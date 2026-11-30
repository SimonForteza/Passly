import { useEffect, useState } from 'react';
import {
  Link,
  useLocation,
  useParams,
  useSearchParams,
} from 'react-router-dom';
import { EstadoCarga } from '../layout/EstadoCarga';
import { EstadoError } from '../layout/EstadoError';
import { obtenerOrden, obtenerTicketsDeOrden } from './api';
import { formatearFechaOrden, formatearPrecio } from './formato';
import { EntradasDeOrden } from './EntradasDeOrden';
import { EstadoDeFactura } from './EstadoDeFactura';
import type { OrdenDTO, TicketDTO } from './types';
import { nombreDeEvento, useEventos } from './useEventos';

// DEF-020: una orden puede tener entradas de varios eventos, y "Mis entradas" muestra una tarjeta
// por evento. Desde esa tarjeta se llega con ?evento=<id> y el detalle muestra solo ese evento.
// Sin el parámetro (por ejemplo, al confirmar la compra) o con un evento que no está en la orden,
// se ve la orden entera.
export function DetalleOrdenPage() {
  const { id } = useParams();
  const location = useLocation();
  const [parametros] = useSearchParams();
  const recienConfirmada = (
    location.state as { recienConfirmada?: boolean } | null
  )?.recienConfirmada;
  const [datos, setDatos] = useState<{
    orden: OrdenDTO;
    tickets: TicketDTO[];
  } | null>(null);
  const [error, setError] = useState<unknown>(null);
  const eventos = useEventos(
    datos ? datos.orden.items.map((item) => item.idEvento) : [],
  );
  useEffect(() => {
    let vigente = true;
    Promise.all([obtenerOrden(Number(id)), obtenerTicketsDeOrden(Number(id))])
      .then(([orden, tickets]) => {
        if (vigente) setDatos({ orden, tickets });
      })
      .catch((e) => {
        if (vigente) setError(e);
      });
    return () => {
      vigente = false;
    };
  }, [id]);
  if (error)
    return (
      <section className="stack-grande">
        <EstadoError error={error} />
        <Link to="/mis-ordenes">Volver a mis entradas</Link>
      </section>
    );
  if (!datos) return <EstadoCarga mensaje="Cargando tus entradas…" />;

  const { orden } = datos;
  const idsDeEventos = [...new Set(orden.items.map((item) => item.idEvento))];
  const pedido = Number(parametros.get('evento'));
  const idEvento = idsDeEventos.includes(pedido) ? pedido : null;
  const tickets =
    idEvento === null
      ? datos.tickets
      : datos.tickets.filter((ticket) => ticket.idEvento === idEvento);
  const importe =
    idEvento === null
      ? orden.total
      : orden.items
          .filter((item) => item.idEvento === idEvento)
          .reduce((suma, item) => suma + item.precioUnitario * item.cantidad, 0);
  const otrosEventos = idsDeEventos.filter((otro) => otro !== idEvento);

  return (
    <section className="stack-grande">
      <Link className="volver" to="/mis-ordenes">
        ← Mis entradas
      </Link>
      <div>
        <p className="eyebrow">Orden #{orden.id}</p>
        <h2>{recienConfirmada ? 'Compra confirmada' : 'Tus entradas'}</h2>
      </div>
      {recienConfirmada ? (
        <p className="mensaje-exito" role="status">
          Tus entradas ya están listas. Mostrá los QR al ingresar.
        </p>
      ) : null}
      <p>
        A nombre de {orden.comprador.nombre} · {orden.comprador.email}
      </p>
      <p>
        {formatearFechaOrden(orden.creadaEn)} ·{' '}
        {idEvento !== null && otrosEventos.length
          ? `Subtotal de ${nombreDeEvento(eventos, idEvento)} ${formatearPrecio(importe)} (total de la orden ${formatearPrecio(orden.total)})`
          : `Total ${formatearPrecio(importe)}`}
      </p>
      <EstadoDeFactura idOrden={orden.id} />
      <EntradasDeOrden orden={orden} tickets={tickets} />
      {idEvento !== null && otrosEventos.length ? (
        <p className="aviso-informativo">
          En esta orden también compraste entradas para{' '}
          {otrosEventos.map((otro, i) => (
            <span key={otro}>
              {i > 0 ? ', ' : null}
              <Link to={`/mis-ordenes/${orden.id}?evento=${otro}`}>
                {nombreDeEvento(eventos, otro)}
              </Link>
            </span>
          ))}
          .
        </p>
      ) : null}
      <div className="acciones">
        <Link className="boton boton-secundario" to="/">
          Ver otros eventos
        </Link>
        <Link className="volver" to="/mis-ordenes">
          Todas mis entradas
        </Link>
      </div>
    </section>
  );
}

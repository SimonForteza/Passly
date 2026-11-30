import { useEffect, useRef } from 'react';
import iconoTarjeta from './iconos/tarjeta.svg';

/**
 * Pago rechazado (402). Mismo patrón <dialog> que ModalCarritoVencido. No navega: el backend no
 * vacía el carrito ante un rechazo (VentaServiceImpl / CompraInvitadoService), así que el
 * comprador se queda en el checkout con la misma selección y puede probar con otra tarjeta.
 */
export function ModalPagoRechazado({ onCerrar }: { onCerrar: () => void }) {
  const dialogo = useRef<HTMLDialogElement>(null);
  const primario = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const elemento = dialogo.current;
    elemento?.showModal();
    primario.current?.focus();
    return () => elemento?.close();
  }, []);

  return (
    <dialog
      ref={dialogo}
      className="dialogo-carrito"
      role="alertdialog"
      aria-labelledby="titulo-pago-rechazado"
      aria-describedby="detalle-pago-rechazado"
      onCancel={(e) => {
        e.preventDefault();
        onCerrar();
      }}
    >
      <div className="modal-reserva">
        <div className="modal-icono">
          <img className="icono" src={iconoTarjeta} width={40} height={40} alt="" />
        </div>
        <h2 id="titulo-pago-rechazado">Pago rechazado</h2>
        <p id="detalle-pago-rechazado">
          La pasarela no aprobó el pago y no se realizó ningún cobro. Tu carrito sigue igual:
          revisá los datos o probá con otra tarjeta.
        </p>
        <div className="modal-acciones">
          <button
            ref={primario}
            className="boton boton-primario boton-sombra"
            type="button"
            onClick={onCerrar}
          >
            Probar de nuevo
          </button>
        </div>
      </div>
    </dialog>
  );
}

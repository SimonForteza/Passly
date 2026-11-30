/** Contenido del botón de pago mientras la pasarela responde (puede tardar varios segundos). */
export function ProcesandoPago() {
  return (
    <span className="contenido-procesando" role="status">
      <span className="spinner" aria-hidden="true" />
      Procesando el pago…
    </span>
  );
}

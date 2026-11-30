import { NavLink } from 'react-router-dom';
import { useCantidadCarrito } from '../ventas/carritoEstado';

/**
 * Acceso al carrito con ícono, a la izquierda de la cuenta. Va fuera del menú hamburguesa, así que
 * en el celular también se ve sin abrirlo. El nombre accesible dice cuántas entradas hay, porque el
 * número del globito solo se ve.
 */
export function BotonCarrito() {
  const cantidad = useCantidadCarrito();
  const nombre =
    cantidad === 0 ? 'Carrito vacío' : `Carrito, ${cantidad} ${cantidad === 1 ? 'entrada' : 'entradas'}`;
  return (
    <NavLink className="boton-carrito" to="/carrito" aria-label={nombre} title="Carrito">
      <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" focusable="false">
        <path
          d="M3 4h2l2.2 10.2a1.5 1.5 0 0 0 1.5 1.2h8.6a1.5 1.5 0 0 0 1.5-1.1L20.5 8H6.2"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <circle cx="9.5" cy="19.5" r="1.5" fill="currentColor" />
        <circle cx="17" cy="19.5" r="1.5" fill="currentColor" />
      </svg>
      {cantidad > 0 ? (
        <span className="boton-carrito-cantidad" aria-hidden="true">
          {cantidad > 99 ? '99+' : cantidad}
        </span>
      ) : null}
    </NavLink>
  );
}

import { useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { useAuth } from '../lib/auth/AuthContext';
import { MenuDeCuenta } from './MenuDeCuenta';
import { SelectorDeTema } from './SelectorDeTema';
import { useSalir } from './useSalir';
import { useOrganizaciones } from '../productoras/OrganizacionContext';
import { useCantidadCarrito } from '../ventas/carritoEstado';

export function Header() {
  const { usuario, estaAutenticado } = useAuth();
  const { organizaciones } = useOrganizaciones();
  const location = useLocation();
  const cantidad = useCantidadCarrito();
  const [menu, setMenu] = useState(false);
  const { salir, saliendo } = useSalir(() => setMenu(false));
  return (
    <header className="cabecera">
      <Link className="marca" to="/" aria-label="Passly, ir a eventos">
        Passly
      </Link>
      <nav
        id="navegacion-principal"
        className={'cabecera-nav' + (menu ? ' abierto' : '')}
        aria-label="Navegación principal"
        onClick={(e) => {
          if ((e.target as HTMLElement).closest('a')) setMenu(false);
        }}
      >
        <NavLink to="/" end>
          Eventos
        </NavLink>
        <NavLink to={estaAutenticado ? '/mis-ordenes' : '/orden-invitado'}>
          Mis entradas
        </NavLink>
        <NavLink to="/carrito">
          Carrito{cantidad > 0 ? ' (' + cantidad + ')' : ''}
        </NavLink>
        {organizaciones.length ? (
          <>
            <NavLink to="/productoras">Panel de organización</NavLink>
            <NavLink to="/validar">Validar entradas</NavLink>
          </>
        ) : (
          <NavLink to="/organizar">Organizar eventos</NavLink>
        )}
      </nav>
      {/* Fuera del nav: en el celular el avatar se ve sin abrir el menú hamburguesa. */}
      <div className="cabecera-acciones">
        <SelectorDeTema />
        {usuario ? (
          <MenuDeCuenta usuario={usuario} saliendo={saliendo} onSalir={salir} />
        ) : (
          // DEF-006: se manda la pantalla actual para volver a ella después de ingresar o
          // registrarse, igual que RutaPrivada. En el propio login o registro se conserva el
          // origen que ya venía.
          <Link
            className="boton boton-primario"
            to="/login"
            state={
              ['/login', '/registro'].includes(location.pathname)
                ? location.state
                : { from: location }
            }
          >
            Ingresar
          </Link>
        )}
        <button
          className="menu-movil boton boton-secundario"
          aria-controls="navegacion-principal"
          aria-expanded={menu}
          onClick={() => setMenu(!menu)}
        >
          {menu ? 'Cerrar menú' : 'Menú'}
        </button>
      </div>
    </header>
  );
}

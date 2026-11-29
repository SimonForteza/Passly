import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ApiError, esSinConexion, mensajeDeError } from '../lib/http/ApiError';
import { useAuth } from '../lib/auth/AuthContext';
import { iniciarSesion as pedirToken } from './api';
import {
  BotonPrimario,
  CampoTexto,
  PantallaAuth,
  estilos,
} from './componentes';

export function LoginPage() {
  const { iniciarSesion } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  // Si RutaPrivada nos mando aca, volvemos a la pantalla que se quiso abrir; si no, a la cartelera.
  const origen = (
    location.state as {
      from?: { pathname: string; search?: string; hash?: string };
    } | null
  )?.from;
  const contexto =
    (location.state as { contexto?: string } | null)?.contexto ??
    (origen?.pathname === '/productoras/nueva'
      ? 'Ingresá para crear tu productora. Después continuás con sus datos.'
      : '');
  const destino =
    origen?.pathname?.startsWith('/') && !origen.pathname.startsWith('//')
      ? `${origen.pathname}${origen.search ?? ''}${origen.hash ?? ''}`
      : '/';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [cargando, setCargando] = useState(false);

  async function enviar(evento: FormEvent) {
    evento.preventDefault();
    setError(null);
    setCargando(true);
    try {
      // POST /api/auth/login devuelve el JWT y el UsuarioDTO (rol incluido). Se guarda el token;
      // el password se queda en el estado de este formulario y muere con la pantalla.
      iniciarSesion(await pedirToken(email, password));
      navigate(destino, { replace: true });
    } catch (e) {
      // 401 = credenciales invalidas (el backend da el mismo para email inexistente y clave
      // erronea). Cualquier otra cosa es un error inesperado del backend o de red.
      if (e instanceof ApiError && e.status === 401) {
        setError('Email o contraseña inválidos.');
      } else if (e instanceof ApiError && e.status === 429) {
        // PAS-53: demasiados intentos fallidos; el detalle dice cuanto esperar.
        setError(e.detail ?? 'Demasiados intentos. Esperá unos minutos y volvé a intentar.');
      } else if (esSinConexion(e)) {
        setError(mensajeDeError(e));
      } else {
        setError('No pudimos validar tus credenciales. Intentá de nuevo.');
      }
    } finally {
      setCargando(false);
    }
  }

  return (
    <PantallaAuth>
      <h2>Ingresar</h2>
      {contexto ? <p className="texto-secundario">{contexto}</p> : null}
      <form onSubmit={enviar} style={estilos.formulario}>
        <CampoTexto
          etiqueta="Email"
          tipo="email"
          valor={email}
          onCambio={setEmail}
          autoComplete="email"
          requerido
        />
        <CampoTexto
          etiqueta="Contraseña"
          tipo="password"
          valor={password}
          onCambio={setPassword}
          autoComplete="current-password"
          requerido
        />

        {error && (
          <p
            role="alert"
            style={{
              color: 'var(--color-texto)',
              background: 'rgba(232, 17, 45, 0.12)',
              border: '1px solid var(--color-acento)',
              borderRadius: 'var(--radio-input)',
              padding: '0.6rem 0.85rem',
              margin: 0,
            }}
          >
            {error}
          </p>
        )}

        <BotonPrimario cargando={cargando}>
          {cargando ? 'Ingresando…' : 'Ingresar'}
        </BotonPrimario>
      </form>

      <p
        style={{ color: 'var(--color-texto-secundario)', marginTop: '1.5rem' }}
      >
        {/* El state viaja al registro para que quien llegó por el link de un evento vuelva a él
            después del alta (PAS-25). */}
        ¿No tenés cuenta?{' '}
        <Link to="/registro" state={location.state}>
          Crear una
        </Link>
      </p>
    </PantallaAuth>
  );
}

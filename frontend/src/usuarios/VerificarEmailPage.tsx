import { useState, type FormEvent } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ApiError } from '../lib/http/ApiError';
import { httpClient } from '../lib/http/httpClient';
import { BotonPrimario, PantallaAuth, estilos } from './componentes';

export function VerificarEmailPage() {
  const { hash, pathname } = useLocation();
  const token = hash.slice(1);
  const [estado, setEstado] = useState<'inicial' | 'cargando' | 'listo' | 'invalido' | 'error'>('inicial');

  async function confirmar(evento: FormEvent) {
    evento.preventDefault();
    setEstado('cargando');
    try {
      await httpClient.post('/api/usuarios/verificar-email', { token }, { anonimo: true });
      window.history.replaceState(window.history.state, '', pathname);
      setEstado('listo');
    } catch (error) {
      setEstado(error instanceof ApiError && error.status === 400 ? 'invalido' : 'error');
    }
  }

  return (
    <PantallaAuth>
      <h2>Confirmar email</h2>
      {estado === 'listo' ? (
        <p role="status">Tu email quedó confirmado.</p>
      ) : estado === 'invalido' || !token ? (
        <p role="alert">El enlace es inválido, venció o ya se usó.</p>
      ) : (
        <form onSubmit={confirmar} style={estilos.formulario}>
          <p>Confirmá que este email pertenece a tu cuenta.</p>
          {estado === 'error' ? <p role="alert">No pudimos confirmar el email. Intentá de nuevo.</p> : null}
          <BotonPrimario cargando={estado === 'cargando'}>Confirmar email</BotonPrimario>
        </form>
      )}
      <p><Link to="/">Ir al inicio</Link></p>
    </PantallaAuth>
  );
}

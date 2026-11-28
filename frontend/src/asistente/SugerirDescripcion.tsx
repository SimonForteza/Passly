import { useState } from 'react';
import { mensajeDeError } from '../lib/http/ApiError';
import { sugerirDescripcion } from './api';

interface Props {
  nombre: string;
  lugar: string;
  /** Fecha y hora del formulario (yyyy-mm-dd y hh:mm); vacías si todavía no se cargaron. */
  fecha: string;
  hora: string;
  /** Lo que ya escribió el organizador: el asistente lo toma como ideas, no lo pisa. */
  descripcionActual: string;
  deshabilitado?: boolean;
  onUsar: (descripcion: string) => void;
}

/**
 * Asistente de IA para la descripción del evento (PAS-57).
 *
 * La sugerencia nunca reemplaza el texto sola: se muestra aparte y el organizador decide si la
 * usa. Si el asistente no está disponible, se muestra el mensaje del backend y el formulario
 * sigue funcionando igual.
 */
export default function SugerirDescripcion({
  nombre,
  lugar,
  fecha,
  hora,
  descripcionActual,
  deshabilitado = false,
  onUsar,
}: Props) {
  const [pensando, setPensando] = useState(false);
  const [sugerencia, setSugerencia] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const sinNombre = !nombre.trim();

  async function pedirSugerencia() {
    setPensando(true);
    setError(null);
    setSugerencia(null);
    try {
      const fechaHora = fecha && hora ? new Date(`${fecha}T${hora}`).toISOString() : undefined;
      const respuesta = await sugerirDescripcion({
        nombre: nombre.trim(),
        lugar: lugar.trim() || undefined,
        fechaHora,
        notas: descripcionActual.trim() || undefined,
      });
      setSugerencia(respuesta.descripcion);
    } catch (e) {
      setError(mensajeDeError(e));
    } finally {
      setPensando(false);
    }
  }

  function usar() {
    if (sugerencia) onUsar(sugerencia);
    setSugerencia(null);
  }

  return (
    <div className="asistente-ia">
      <div className="asistente-ia-acciones">
        <button
          type="button"
          className="boton boton-secundario"
          onClick={pedirSugerencia}
          disabled={deshabilitado || pensando || sinNombre}
          aria-describedby="ayuda-asistente-ia"
        >
          {pensando ? 'Pensando…' : '✨ Sugerir descripción con IA'}
        </button>
        <span id="ayuda-asistente-ia" className="ayuda-campo">
          {sinNombre
            ? 'Escribí el nombre del evento para pedir una sugerencia.'
            : 'Usa el nombre, la fecha, el lugar y lo que ya escribiste como ideas. Revisala antes de guardar.'}
        </span>
      </div>

      {error ? (
        <div className="asistente-ia-error" role="alert">
          <strong>No pudimos sugerir una descripción.</strong>
          <span>{error}</span>
        </div>
      ) : null}

      {sugerencia ? (
        <div className="asistente-ia-sugerencia" role="status">
          <p className="asistente-ia-etiqueta">Sugerencia del asistente</p>
          <p>{sugerencia}</p>
          <div className="asistente-ia-acciones">
            <button type="button" className="boton boton-primario" onClick={usar}>
              Usar esta descripción
            </button>
            <button type="button" className="boton boton-texto" onClick={() => setSugerencia(null)}>
              Descartar
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}

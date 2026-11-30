import { useState, type ReactNode } from 'react';
import { aplicarTema, temaActivo, type Tema } from '../lib/tema';

const OPCIONES: { tema: Tema; nombre: string; icono: ReactNode }[] = [
  {
    tema: 'oscuro',
    nombre: 'Tema oscuro',
    icono: <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z" />,
  },
  {
    tema: 'normal',
    nombre: 'Tema normal',
    icono: (
      <>
        <circle cx="12" cy="12" r="8" />
        <path d="M12 4a8 8 0 0 1 0 16Z" fill="currentColor" />
      </>
    ),
  },
  {
    tema: 'claro',
    nombre: 'Tema claro',
    icono: (
      <>
        <circle cx="12" cy="12" r="4" />
        <path d="M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5 19 19M19 5l-1.5 1.5M6.5 17.5 5 19" />
      </>
    ),
  },
];

/** Cambia entre los tres temas en el momento, sin recargar la página. */
export function SelectorDeTema() {
  const [activo, setActivo] = useState<Tema>(temaActivo);

  function elegir(tema: Tema) {
    aplicarTema(tema);
    setActivo(tema);
  }

  return (
    <div className="selector-tema" role="group" aria-label="Tema visual">
      {OPCIONES.map(({ tema, nombre, icono }) => (
        <button
          key={tema}
          type="button"
          aria-label={nombre}
          title={nombre}
          aria-pressed={activo === tema}
          onClick={() => elegir(tema)}
        >
          <svg
            viewBox="0 0 24 24"
            width="16"
            height="16"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinecap="round"
            aria-hidden="true"
          >
            {icono}
          </svg>
        </button>
      ))}
    </div>
  );
}

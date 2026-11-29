// Temas visuales (PAS-56). El tema activo es el atributo data-tema de <html>; Normal es la
// ausencia del atributo. localStorage solo recuerda la elección: es una comodidad de este
// navegador, y si falla la app funciona igual.
export type Tema = 'normal' | 'oscuro' | 'claro';

const CLAVE = 'passly.tema';

export function temaActivo(): Tema {
  const tema = document.documentElement.dataset.tema;
  return tema === 'claro' || tema === 'oscuro' ? tema : 'normal';
}

export function aplicarTema(tema: Tema): void {
  if (tema === 'normal') {
    delete document.documentElement.dataset.tema;
  } else {
    document.documentElement.dataset.tema = tema;
  }
  try {
    window.localStorage.setItem(CLAVE, tema);
  } catch {
    // La elección dura hasta recargar la página.
  }
}

// Temas visuales (PAS-56): Oscuro (el diseño de Figma, por defecto) y Claro. El tema activo es el
// atributo data-tema de <html>; Oscuro es la ausencia del atributo. localStorage solo recuerda la
// elección: es una comodidad de este navegador, y si falla la app funciona igual.
export type Tema = 'oscuro' | 'claro';

const CLAVE = 'passly.tema';

export function temaActivo(): Tema {
  return document.documentElement.dataset.tema === 'claro' ? 'claro' : 'oscuro';
}

export function aplicarTema(tema: Tema): void {
  if (tema === 'claro') {
    document.documentElement.dataset.tema = 'claro';
  } else {
    delete document.documentElement.dataset.tema;
  }
  try {
    window.localStorage.setItem(CLAVE, tema);
  } catch {
    // La elección dura hasta recargar la página.
  }
}

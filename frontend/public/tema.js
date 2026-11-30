// PAS-56: pone el tema elegido en <html> antes del primer pintado, para que no parpadee el tema
// Normal al cargar. La clave y los valores son los mismos que usa src/lib/tema.ts.
{
  try {
    const tema = window.localStorage.getItem('passly.tema');
    if (tema === 'claro' || tema === 'oscuro') {
      document.documentElement.dataset.tema = tema;
    }
  } catch {
    // Sin localStorage (modo privado o bloqueado) queda el tema Normal.
  }
}

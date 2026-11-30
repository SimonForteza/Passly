// PAS-56: pone el tema elegido en <html> antes del primer pintado, para que no parpadee el tema
// Oscuro al cargar. La clave y los valores son los mismos que usa src/lib/tema.ts. Un valor viejo
// ("normal" u "oscuro", de cuando había tres temas) cae en Oscuro, que es el de por defecto.
{
  try {
    if (window.localStorage.getItem('passly.tema') === 'claro') {
      document.documentElement.dataset.tema = 'claro';
    }
  } catch {
    // Sin localStorage (modo privado o bloqueado) queda el tema Oscuro.
  }
}

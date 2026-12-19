/*
 * Mejora progresiva de la búsqueda de fuentes.
 * El formulario GET ya conserva consulta, tipo y órdenes sin JavaScript; aquí solo se
 * evita un segundo envío mientras el navegador sigue la petición actual.
 */
(function () {
  "use strict";

  var formulario = document.querySelector("form.fuentes-busqueda");
  if (!formulario) {
    return;
  }

  formulario.addEventListener("submit", function () {
    var boton = formulario.querySelector("button[type='submit']");
    if (!boton) {
      return;
    }
    boton.disabled = true;
    boton.setAttribute("aria-busy", "true");
  });
})();

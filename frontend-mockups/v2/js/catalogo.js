/* Controles del catálogo: la vista vive en la URL. No busca ni inventa resultados. */
(function () {
  "use strict";

  if (window.WM_ICONOS && !window.WM_ICONOS.archive) {
    window.WM_ICONOS.archive = "<path d=\"M3 4m0 2a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v0a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z\" />"
      + "<path d=\"M5 8v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-10\" />"
      + "<path d=\"M10 12l4 0\" />";
  }

  var busqueda = document.getElementById("busqueda");
  var consulta = document.getElementById("consulta");
  var error = document.getElementById("consulta-error");
  var ayuda = document.getElementById("consulta-ayuda");
  if (busqueda && consulta && error) {
    busqueda.addEventListener("submit", function (ev) {
      if (!consulta.value.trim()) {
        ev.preventDefault();
        error.hidden = false;
        consulta.setAttribute("aria-invalid", "true");
        consulta.focus();
      }
    });
    consulta.addEventListener("input", function () {
      error.hidden = true;
      consulta.removeAttribute("aria-invalid");
    });
    busqueda.addEventListener("change", function (ev) {
      if (ev.target.name === "tipo" && ayuda && ev.target.dataset.ayuda) {
        ayuda.textContent = ev.target.dataset.ayuda;
      }
    });
  }

  var criterios = document.getElementById("criterios");
  if (criterios) {
    criterios.querySelectorAll("select").forEach(function (campo) {
      campo.addEventListener("change", function () {
        if (typeof criterios.requestSubmit === "function") {
          criterios.requestSubmit();
        } else {
          criterios.submit();
        }
      });
    });
  }
})();

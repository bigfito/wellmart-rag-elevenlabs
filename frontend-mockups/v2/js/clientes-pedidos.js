(function () {
  "use strict";

  function avisar(mensaje) {
    var estado = document.getElementById("copy-feedback");
    if (estado) {
      estado.textContent = mensaje;
    }
  }

  function copiarConSeleccion(texto) {
    var auxiliar = document.createElement("textarea");
    auxiliar.value = texto;
    auxiliar.setAttribute("readonly", "");
    auxiliar.className = "sr-only";
    document.body.appendChild(auxiliar);
    auxiliar.select();
    var copiado = document.execCommand("copy");
    auxiliar.remove();
    return copiado;
  }

  function configurarCopia() {
    document.querySelectorAll("[data-copy-target]").forEach(function (boton) {
      boton.addEventListener("click", function () {
        var destino = document.getElementById(boton.getAttribute("data-copy-target"));
        var etiqueta = boton.getAttribute("data-copy-label") || "Dato";
        var texto = destino ? destino.textContent.trim() : "";
        if (!texto || texto === "No registrado" || texto === "—") {
          avisar(etiqueta + " no está disponible para copiar.");
          return;
        }

        function despues(copiado) {
          avisar(copiado ? etiqueta + " copiado." : "No se pudo copiar " + etiqueta.toLowerCase() + ".");
        }

        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(texto).then(function () {
            despues(true);
          }).catch(function () {
            despues(copiarConSeleccion(texto));
          });
        } else {
          despues(copiarConSeleccion(texto));
        }
      });
    });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", configurarCopia);
  } else {
    configurarCopia();
  }
})();

(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo, ...valores) =>
    respaldo.replace(/\{(\d+)\}/g, (_, i) => valores[i]));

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
        var etiqueta = boton.getAttribute("data-copy-label") || t("copia.dato", "Dato");
        var texto = destino ? destino.textContent.trim() : "";
        if (!texto || texto === t("campo.sinRegistro", "No registrado") || texto === "—") {
          avisar(t("copia.noDisponible", "{0} no está disponible para copiar.", etiqueta));
          return;
        }

        function despues(copiado) {
          avisar(copiado ? t("copia.copiado", "{0} copiado.", etiqueta) : t("copia.falla", "No se pudo copiar {0}.", etiqueta.toLocaleLowerCase(document.documentElement?.lang || "es")));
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

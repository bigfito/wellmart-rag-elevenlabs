/* Concepto futuro de voz. Solo cambia de momento y recorre las afirmaciones: no usa audio ni micrófono. */
(function () {
  "use strict";
  var PAUSA = 2800;
  var consulta = "Compré hace 35 días y recibí el pedido hace 21. ¿Aún puedo devolverlo? Prefiero devolver en tienda.";
  var campo = document.getElementById("customer-query");
  var leer = document.getElementById("leer");
  var detener = document.getElementById("detener");
  var estado = document.getElementById("lectura-estado");
  var citas = Array.from(document.querySelectorAll("#thread-list .cite-inline[data-cite]"));
  var indice = 0;
  var temporizador = null;

  // Tabler Icons, MIT. Este icono todavía no está en iconos.js.
  window.WM_ICONOS.microphone = '<path d="M9 5a3 3 0 0 1 3 -3a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3a3 3 0 0 1 -3 -3l0 -5" /><path d="M5 10a7 7 0 0 0 14 0" /><path d="M8 21l8 0" /><path d="M12 17l0 4" />';

  function pausar(mensaje) {
    window.clearTimeout(temporizador);
    temporizador = null;
    leer.textContent = indice ? "Continuar" : "Leer la respuesta";
    detener.disabled = indice === 0;
    estado.textContent = mensaje;
  }
  function avanzar() {
    if (indice === citas.length) {
      indice = 0;
      pausar("Lectura terminada.");
      return;
    }
    window.WellmartEvidencia.seleccionar(citas[indice]);
    indice += 1;
    estado.textContent = "Frase " + indice + " de " + citas.length;
    temporizador = window.setTimeout(avanzar, PAUSA);
  }
  leer.addEventListener("click", function () {
    if (temporizador) { pausar("Lectura en pausa."); return; }
    leer.textContent = "Pausar";
    detener.disabled = false;
    avanzar();
  });
  detener.addEventListener("click", function () { indice = 0; pausar("Lectura detenida."); leer.focus(); });

  function mostrar(momento) {
    if (temporizador) { pausar("Lectura en pausa."); }
    document.querySelectorAll("[data-momento]").forEach(function (nodo) { nodo.hidden = nodo.dataset.momento !== momento; });
    document.querySelector('[name="momento"][value="' + momento + '"]').checked = true;
    campo.value = momento === "revision" ? consulta : "";
    // Antes de consultar no hay fuentes que mostrar.
    document.getElementById("retrieved-sources").hidden = momento !== "lectura";
  }
  document.getElementById("momentos").addEventListener("change", function (evento) { mostrar(evento.target.value); });
  document.querySelectorAll("[data-ir]").forEach(function (boton) {
    boton.addEventListener("click", function () { mostrar(boton.dataset.ir); campo.focus(); });
  });
  document.getElementById("dictar").addEventListener("click", function () {
    mostrar("escucha");
    document.querySelector("[data-ir]").focus();
  });
  mostrar("escucha");
})();

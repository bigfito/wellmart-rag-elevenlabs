/* Solo para los mockups: sustituye al servidor. No se integra en la aplicación.
 * Detiene los envíos antes de que lleguen a los scripts de producción y explica qué ocurriría.
 */
(function () {
  "use strict";
  var temporizador;

  function avisar(mensaje) {
    var aviso = document.getElementById("toast");
    if (!aviso) {
      aviso = document.createElement("div");
      aviso.id = "toast";
      aviso.className = "toast";
      aviso.setAttribute("role", "status");
      document.body.append(aviso);
    }
    aviso.textContent = mensaje;
    aviso.hidden = false;
    window.clearTimeout(temporizador);
    temporizador = window.setTimeout(function () { aviso.hidden = true; }, 5000);
  }

  window.addEventListener("submit", function (evento) {
    var formulario = evento.target;
    // Con campos vacíos, acceso.js muestra sus propios errores.
    if (formulario.id === "login-form" && !(formulario.username.value.trim() && formulario.password.value)) { return; }
    // catalogo.js e identificar-cliente.js validan primero. El envío se detiene después, si era válido.
    if (formulario.id === "busqueda" || formulario.id === "client-form") { return; }
    evento.preventDefault();
    evento.stopImmediatePropagation();
    avisar("Maqueta estática. No se envió ni se guardó información.");
  }, true);
  window.addEventListener("submit", function (evento) {
    if (evento.defaultPrevented) { return; }
    evento.preventDefault();
    avisar("Maqueta estática. No se envió ni se guardó información.");
  });

  document.addEventListener("click", function (evento) {
    var sinVista = evento.target.closest("[data-sin-vista]");
    if (sinVista) {
      evento.preventDefault();
      avisar(sinVista.dataset.sinVista || "Maqueta estática. Esta acción necesita el servidor.");
    }
    if (evento.target.closest("#actividad-cancelar")) { avisar("Maqueta estática. No hay un turno que cancelar."); }
  });

  // chat.js controla este botón en la aplicación.
  var vista = document.getElementById("actividad-vista");
  if (vista) {
    vista.addEventListener("click", function () {
      var pasos = document.getElementById("actividad-pasos");
      pasos.hidden = !pasos.hidden;
      vista.setAttribute("aria-expanded", String(!pasos.hidden));
      document.getElementById("actividad-vista-texto").textContent = pasos.hidden ? "Ver actividades" : "Ver menos";
    });
  }

  // Con un turno en curso, chat.js bloquea el envío y la desconexión después de conexion-agente.js.
  document.addEventListener("DOMContentLoaded", function () {
    var actividad = document.getElementById("actividad");
    if (!actividad || actividad.hidden) { return; }
    ["customer-query", "send-submit", "desconectar"].forEach(function (id) { document.getElementById(id).disabled = true; });
  });

  // historial.js pide el panel al servidor. Aquí solo se reproduce su cambio de pestañas.
  var pestanas = Array.from(document.querySelectorAll("#context-panel [role='tab']"));
  function activar(elegida) {
    pestanas.forEach(function (pestana) {
      var actual = pestana === elegida;
      pestana.setAttribute("aria-selected", String(actual));
      pestana.tabIndex = actual ? 0 : -1;
      document.getElementById(pestana.getAttribute("aria-controls")).hidden = !actual;
    });
    elegida.focus();
  }
  pestanas.forEach(function (pestana, indice) {
    pestana.addEventListener("click", function () { activar(pestana); });
    pestana.addEventListener("keydown", function (evento) {
      var destino = { ArrowRight: indice + 1, ArrowLeft: indice - 1, Home: 0, End: pestanas.length - 1 }[evento.key];
      if (destino === undefined) { return; }
      evento.preventDefault();
      activar(pestanas[(destino + pestanas.length) % pestanas.length]);
    });
  });
})();

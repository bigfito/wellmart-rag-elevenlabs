/* Memoria de largo plazo del cliente en la pantalla principal (RF-04).
 * Mejora progresiva: sin JavaScript, los formularios funcionan igual (POST con CSRF).
 * - CMP-04: antes de aprobar una propuesta abre el diálogo de confirmación explícita.
 * - CMP-06: el diálogo de cierre que muestra el servidor recibe el foco y atrapa el teclado.
 * - Avisos de la última decisión.
 * No contiene datos del cliente: el contenido de la propuesta se lee de MongoDB en el servidor.
 */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo) => respaldo);

  // Solo controles que de verdad reciben el foco: un <link href> de la hoja de estilos no cuenta.
  var ENFOCABLES = "a[href], button:not([disabled]), input:not([disabled]):not([type='hidden']), [tabindex]:not([tabindex='-1'])";

  function atraparFoco(dialogo, ev) {
    var enfocables = dialogo.querySelectorAll(ENFOCABLES);
    if (enfocables.length === 0) {
      return;
    }
    var primero = enfocables[0];
    var ultimo = enfocables[enfocables.length - 1];
    if (ev.shiftKey && (document.activeElement === primero || !dialogo.contains(document.activeElement))) {
      ev.preventDefault();
      ultimo.focus();
    } else if (!ev.shiftKey && document.activeElement === ultimo) {
      ev.preventDefault();
      primero.focus();
    }
  }

  function marcarEnvio(formulario) {
    var botones = formulario.querySelectorAll("button[type='submit']");
    for (var i = 0; i < botones.length; i++) {
      botones[i].setAttribute("aria-busy", "true");
    }
    try {
      window.sessionStorage.setItem("wm-enfocar-ultimo", "1");
    } catch (_err) {
      /* Sin almacenamiento de sesión: solo no se lleva el foco al último turno. */
    }
  }

  function configurarPropuestas() {
    var dialogo = document.getElementById("memory-dialog");
    var contenido = document.getElementById("memory-dialog-content");
    var titulo = document.getElementById("memory-dialog-title");
    var formularioActivo = null;
    var disparador = null;

    function abrir(formulario, boton) {
      formularioActivo = formulario;
      disparador = boton;
      var seccion = formulario.closest(".memory-proposal");
      var texto = seccion ? seccion.querySelector(".memory-proposal-content") : null;
      contenido.textContent = texto ? texto.textContent : "";
      dialogo.hidden = false;
      document.body.classList.add("dialog-open");
      titulo.focus();
    }

    function cerrar() {
      if (dialogo.hidden) {
        return;
      }
      dialogo.hidden = true;
      document.body.classList.remove("dialog-open");
      if (disparador) {
        disparador.focus();
      }
      formularioActivo = null;
      disparador = null;
    }

    function enviar(valor) {
      if (!formularioActivo) {
        return;
      }
      var boton = formularioActivo.querySelector("button[name='decision'][value='" + valor + "']");
      var formulario = formularioActivo;
      dialogo.hidden = true;
      document.body.classList.remove("dialog-open");
      marcarEnvio(formulario);
      if (typeof formulario.requestSubmit === "function" && boton) {
        formulario.requestSubmit(boton);
      } else {
        var oculto = document.createElement("input");
        oculto.type = "hidden";
        oculto.name = "decision";
        oculto.value = valor;
        formulario.appendChild(oculto);
        formulario.submit();
      }
    }

    document.addEventListener("click", function (ev) {
      var boton = ev.target.closest("[data-open-memory-dialog]");
      if (!boton || !dialogo) {
        return;
      }
      var formulario = boton.closest("form");
      if (!formulario) {
        return;
      }
      ev.preventDefault();
      abrir(formulario, boton);
    });

    document.addEventListener("submit", function (ev) {
      if (ev.target.classList && ev.target.classList.contains("memory-proposal-form")) {
        marcarEnvio(ev.target);
      }
    });

    if (!dialogo) {
      return;
    }
    document.getElementById("memory-dialog-approve").addEventListener("click", function () {
      enviar("approved");
    });
    document.getElementById("memory-dialog-discard").addEventListener("click", function () {
      enviar("discarded");
    });
    document.getElementById("memory-dialog-cancel").addEventListener("click", cerrar);
    document.getElementById("memory-dialog-close").addEventListener("click", cerrar);
    dialogo.addEventListener("click", function (ev) {
      if (ev.target === dialogo) {
        cerrar();
      }
    });
    document.addEventListener("keydown", function (ev) {
      if (dialogo.hidden) {
        return;
      }
      if (ev.key === "Escape") {
        ev.preventDefault();
        cerrar();
      } else if (ev.key === "Tab") {
        atraparFoco(dialogo, ev);
      }
    });
  }

  function configurarCierre() {
    var dialogo = document.getElementById("end-dialog");
    if (!dialogo) {
      return;
    }
    var seguir = document.getElementById("end-stay");
    document.body.classList.add("dialog-open");
    var titulo = document.getElementById("end-dialog-title");
    if (titulo) {
      titulo.focus();
    }
    document.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape" && seguir) {
        ev.preventDefault();
        window.location.assign(seguir.getAttribute("href"));
      } else if (ev.key === "Tab") {
        atraparFoco(dialogo, ev);
      }
    });
    var formularios = dialogo.querySelectorAll("form");
    for (var i = 0; i < formularios.length; i++) {
      formularios[i].addEventListener("submit", function (ev) {
        var botones = dialogo.querySelectorAll("button[type='submit']");
        for (var j = 0; j < botones.length; j++) {
          botones[j].disabled = true;
        }
        var activo = ev.submitter || ev.target.querySelector("button[type='submit']");
        if (activo && activo.id === "end-retry") {
          activo.textContent = t("cierre.redactando", "Redactando resumen…");
        }
      });
    }
  }

  function configurarTerminar() {
    var formulario = document.querySelector(".end-conversation-form");
    var boton = document.getElementById("end-conversation");
    if (!formulario || !boton) {
      return;
    }
    formulario.addEventListener("submit", function () {
      boton.setAttribute("aria-busy", "true");
      var etiqueta = boton.querySelector("span:last-child");
      if (etiqueta) {
        etiqueta.textContent = t("cierre.preparando", "Preparando cierre…");
      }
      window.setTimeout(function () {
        boton.disabled = true;
      }, 0);
    });
  }

  function configurarAvisos() {
    var aviso = document.getElementById("memoria-cliente-aviso");
    var error = document.getElementById("memoria-cliente-error");
    var dialogoAbierto = document.getElementById("end-dialog");
    if (error && !dialogoAbierto) {
      error.focus({ preventScroll: true });
    }
    if (aviso) {
      window.setTimeout(function () {
        aviso.hidden = true;
      }, 8000);
    }
  }

  document.addEventListener("DOMContentLoaded", function () {
    configurarPropuestas();
    configurarCierre();
    configurarTerminar();
    configurarAvisos();
  });
})();

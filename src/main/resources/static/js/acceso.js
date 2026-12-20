/* Mejora progresiva de acceso, barra superior y navegación (Fase 2A - Acceso).
 * No realiza autenticación en cliente ni almacena credenciales en navegador.
 */
(function () {
  "use strict";

  var textos = window.WellmartMensajes || Object.create(null);
  function t(clave, respaldo, ...valores) {
    return (textos[clave] || respaldo).replace(/\{(\d+)\}/g, (_, i) => valores[i]);
  }
  window.WellmartI18n = t;

  function crearSvgIcono(nombre, claseAdicional) {
    var mapa = window.WM_ICONOS || {};
    var trazos = mapa[nombre];
    if (!trazos) {
      return null;
    }
    var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    var clases = "icon";
    if (nombre === "loader-2") {
      clases += " spin";
    }
    if (claseAdicional) {
      clases += " " + claseAdicional;
    }
    svg.setAttribute("class", clases);
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("aria-hidden", "true");
    svg.setAttribute("focusable", "false");
    svg.innerHTML = trazos;
    return svg;
  }

  function hidratarIconos(raiz) {
    var nodos = (raiz || document).querySelectorAll("[data-icon]");
    for (var i = 0; i < nodos.length; i++) {
      var nodo = nodos[i];
      if (nodo.querySelector("svg.icon")) {
        continue;
      }
      var svg = crearSvgIcono(nodo.getAttribute("data-icon"), "");
      if (!svg) {
        continue;
      }
      if (nodo.tagName === "BUTTON" || nodo.tagName === "A") {
        nodo.insertBefore(svg, nodo.firstChild);
      } else {
        nodo.appendChild(svg);
      }
    }
  }

  function configurarFormularioLogin() {
    var form = document.getElementById("login-form");
    var campoUsuario = document.getElementById("login-user");
    var campoClave = document.getElementById("login-password");
    var btnToggle = document.getElementById("toggle-password");
    var btnSubmit = document.getElementById("login-submit");
    var errorUsuario = document.getElementById("login-user-error");
    var errorClave = document.getElementById("login-password-error");

    if (!form || !campoUsuario || !campoClave || !btnSubmit) {
      return;
    }

    var enviando = false;

    function ocultarClave() {
      campoClave.type = "password";
      if (!btnToggle) {
        return;
      }
      btnToggle.setAttribute("aria-pressed", "false");
      btnToggle.setAttribute("aria-label", t("login.mostrar", "Mostrar contraseña"));
      btnToggle.innerHTML = "";
      var iconoOjo = crearSvgIcono("eye", "");
      if (iconoOjo) {
        btnToggle.appendChild(iconoOjo);
      }
    }

    function limpiarErrorCampo(campo, contenedorError) {
      campo.removeAttribute("aria-invalid");
      if (!contenedorError) {
        return;
      }
      contenedorError.hidden = true;
      contenedorError.removeAttribute("role");
      contenedorError.textContent = "";
    }

    function mostrarErrorCampo(campo, contenedorError, mensaje) {
      campo.setAttribute("aria-invalid", "true");
      if (!contenedorError) {
        return;
      }
      contenedorError.innerHTML = "";
      var icono = crearSvgIcono("alert-circle", "icon-sm");
      if (icono) {
        contenedorError.appendChild(icono);
      }
      var texto = document.createElement("span");
      texto.textContent = mensaje;
      contenedorError.appendChild(texto);
      contenedorError.setAttribute("role", "alert");
      contenedorError.hidden = false;
    }

    if (btnToggle) {
      btnToggle.addEventListener("click", function () {
        if (campoClave.disabled || campoClave.readOnly) {
          return;
        }
        var revelar = campoClave.type === "password";
        campoClave.type = revelar ? "text" : "password";
        btnToggle.setAttribute("aria-pressed", revelar ? "true" : "false");
        btnToggle.setAttribute("aria-label", revelar ? t("login.ocultar", "Ocultar contraseña") : t("login.mostrar", "Mostrar contraseña"));
        btnToggle.innerHTML = "";
        var svg = crearSvgIcono(revelar ? "eye-off" : "eye", "");
        if (svg) {
          btnToggle.appendChild(svg);
        }
      });
    }

    function reactivarEnvioTrasEdicion() {
      if (!enviando && btnSubmit.disabled) {
        btnSubmit.disabled = false;
        var etiqueta = document.getElementById("login-submit-label");
        if (etiqueta) {
          etiqueta.textContent = t("login.entrar", "Entrar");
        }
      }
    }

    campoUsuario.addEventListener("input", function () {
      limpiarErrorCampo(campoUsuario, errorUsuario);
      reactivarEnvioTrasEdicion();
    });

    campoClave.addEventListener("input", function () {
      limpiarErrorCampo(campoClave, errorClave);
      reactivarEnvioTrasEdicion();
    });

    form.addEventListener("submit", function (ev) {
      if (enviando) {
        ev.preventDefault();
        return;
      }

      var faltaUsuario = !campoUsuario.value || campoUsuario.value.trim().length === 0;
      var faltaClave = !campoClave.value || campoClave.value.length === 0;

      if (faltaUsuario || faltaClave) {
        ev.preventDefault();
        if (faltaUsuario) {
          mostrarErrorCampo(campoUsuario, errorUsuario, t("login.faltaUsuario", "Escribe tu nombre de usuario."));
        } else {
          limpiarErrorCampo(campoUsuario, errorUsuario);
        }
        if (faltaClave) {
          mostrarErrorCampo(campoClave, errorClave, t("login.faltaClave", "Escribe tu contraseña."));
        } else {
          limpiarErrorCampo(campoClave, errorClave);
        }
        (faltaUsuario ? campoUsuario : campoClave).focus();
        return;
      }

      // Estado C: verificando credenciales en el servidor, sin duplicar envíos
      enviando = true;
      campoUsuario.value = campoUsuario.value.trim().toLocaleLowerCase(document.documentElement?.lang || "es");
      ocultarClave();
      if (btnToggle) {
        btnToggle.disabled = true;
      }
      btnSubmit.setAttribute("aria-busy", "true");
      btnSubmit.innerHTML = "";
      var loader = crearSvgIcono("loader-2", "");
      if (loader) {
        btnSubmit.appendChild(loader);
      }
      var etiqueta = document.createElement("span");
      etiqueta.id = "login-submit-label";
      etiqueta.textContent = t("login.verificando", "Verificando credenciales…");
      btnSubmit.appendChild(etiqueta);
    });
  }

  function registrarIconoFaqs() {
    if (window.WM_ICONOS && !window.WM_ICONOS["help-circle"]) {
      window.WM_ICONOS["help-circle"] = "<path d=\"M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0\" />\n  <path d=\"M12 16v.01\" />\n  <path d=\"M12 13a2 2 0 0 0 .914 -1.769a1.98 1.98 0 0 0 -1.414 -1.731a1.98 1.98 0 0 0 -2.5 .5\" />";
    }
  }

  function configurarNavegacionMovil() {
    var btnMenu = document.getElementById("nav-toggle");
    var nav = document.getElementById("app-nav");
    if (!btnMenu || !nav) {
      return;
    }

    document.body.classList.add("js-acceso");

    function cerrarMenu(restaurarFoco) {
      if (!nav.classList.contains("is-open")) {
        return;
      }
      nav.classList.remove("is-open");
      btnMenu.setAttribute("aria-expanded", "false");
      if (restaurarFoco) {
        btnMenu.focus();
      }
    }

    btnMenu.addEventListener("click", function () {
      var abrir = !nav.classList.contains("is-open");
      nav.classList.toggle("is-open", abrir);
      btnMenu.setAttribute("aria-expanded", abrir ? "true" : "false");
    });

    document.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape" && nav.classList.contains("is-open")) {
        ev.preventDefault();
        cerrarMenu(true);
      }
    });
  }

  document.addEventListener("DOMContentLoaded", function () {
    registrarIconoFaqs();
    hidratarIconos(document);
    configurarFormularioLogin();
    configurarNavegacionMovil();
  });
})();

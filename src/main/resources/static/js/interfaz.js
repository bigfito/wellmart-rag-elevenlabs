/* Interacciones de interfaz de Wellmart ROC (RF-01 y RF-03).
 * Solo mejora progresiva del navegador: iconos SVG locales, diálogo accesible de detalle
 * de fuente en todos los turnos de la conversación, copia al portapapeles por turno y
 * atajo de teclado en la caja de consulta. No contiene respuestas ni datos simulados.
 */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo) => respaldo);

  function insertarIconos(raiz) {
    var mapa = window.WM_ICONOS || {};
    var nodos = (raiz || document).querySelectorAll("[data-icon]");
    for (var i = 0; i < nodos.length; i++) {
      var nodo = nodos[i];
      if (nodo.querySelector("svg.icon")) {
        continue;
      }
      var nombre = nodo.getAttribute("data-icon");
      var trazos = mapa[nombre];
      if (!trazos) {
        continue;
      }
      var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
      svg.setAttribute("class", "icon");
      svg.setAttribute("viewBox", "0 0 24 24");
      svg.setAttribute("aria-hidden", "true");
      svg.setAttribute("focusable", "false");
      svg.innerHTML = trazos;
      if (nodo.tagName === "BUTTON" || nodo.tagName === "A") {
        nodo.insertBefore(svg, nodo.firstChild);
      } else {
        nodo.appendChild(svg);
      }
    }
  }

  function mostrarAvisoEmergente(mensaje) {
    var toast = document.getElementById("toast");
    if (!toast) {
      return;
    }
    toast.textContent = mensaje;
    toast.hidden = false;
    window.clearTimeout(toast._temporizador);
    toast._temporizador = window.setTimeout(function () {
      toast.hidden = true;
    }, 5000);
  }

  function obtenerCampoCopiaDeBoton(boton) {
    var destinoId = boton.getAttribute("data-copy-target");
    if (destinoId) {
      var porId = document.getElementById(destinoId);
      if (porId) {
        return porId;
      }
    }
    var contenedor = boton.closest(".copilot-actions");
    if (contenedor) {
      var local = contenedor.querySelector("textarea.plain-copy");
      if (local) {
        return local;
      }
    }
    return document.getElementById("texto-copiable-respuesta");
  }

  function configurarCopiaRespuesta() {
    document.addEventListener("click", function (ev) {
      var botonCopiar = ev.target.closest("[data-copy='respuesta']");
      if (!botonCopiar) {
        return;
      }
      var fuenteTexto = obtenerCampoCopiaDeBoton(botonCopiar);
      if (!fuenteTexto) {
        return;
      }
      var texto = fuenteTexto.value || fuenteTexto.textContent || "";
      if (!texto) {
        return;
      }
      var mensajeExito = botonCopiar.getAttribute("data-copy-success") || t("copia.exito", "Respuesta copiada.");
      var mensajeFallo = botonCopiar.getAttribute("data-copy-error")
        || t("copia.error", "No se pudo copiar automáticamente. Selecciona el texto manualmente.");
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(texto).then(function () {
          mostrarAvisoEmergente(mensajeExito);
        }).catch(function () {
          copiarConSeleccion(fuenteTexto, mensajeExito, mensajeFallo);
        });
      } else {
        copiarConSeleccion(fuenteTexto, mensajeExito, mensajeFallo);
      }
    });
  }

  function copiarConSeleccion(textarea, mensajeExito, mensajeFallo) {
    try {
      textarea.select();
      document.execCommand("copy");
      mostrarAvisoEmergente(mensajeExito);
    } catch (_err) {
      mostrarAvisoEmergente(mensajeFallo);
    }
  }

  function buscarOrigenDatosFuente(enlace, clave) {
    if (enlace.hasAttribute("data-titulo") || enlace.hasAttribute("data-fragmento")) {
      return enlace;
    }
    var contenedorTurno = enlace.closest(".copilot-card, .thread-item");
    if (contenedorTurno) {
      var enTurno = contenedorTurno.querySelector("[data-cite='" + clave + "'][data-titulo], [data-cite='" + clave + "'][data-fragmento]");
      if (enTurno) {
        return enTurno;
      }
    }
    var tarjeta = document.getElementById("fuente-" + clave);
    if (tarjeta) {
      return tarjeta;
    }
    return document.querySelector("[data-cite='" + clave + "'][data-titulo], [data-cite='" + clave + "'][data-fragmento]");
  }

  function configurarDialogoFuente() {
    var dialogo = document.getElementById("source-dialog");
    if (!dialogo) {
      return;
    }
    var tituloEl = document.getElementById("source-dialog-title");
    var idEl = document.getElementById("source-identifier");
    var fragEl = document.getElementById("source-fragment");
    var metaEl = document.getElementById("source-meta");
    var btnCerrar = document.getElementById("source-close");
    var btnVolver = document.getElementById("source-back");
    var disparadorActivo = null;

    function agregarMeta(termino, valor) {
      var fila = document.createElement("div");
      var dt = document.createElement("dt");
      dt.textContent = termino;
      var dd = document.createElement("dd");
      dd.textContent = valor || t("campo.sinRegistro", "No registrado");
      fila.appendChild(dt);
      fila.appendChild(dd);
      metaEl.appendChild(fila);
    }

    function abrirFuenteDesdeTarjeta(tarjeta, disparador) {
      if (!tarjeta) {
        return;
      }
      disparadorActivo = disparador || null;
      tituloEl.textContent = tarjeta.getAttribute("data-titulo") || t("fuente.detalle", "Detalle de fuente");
      idEl.textContent = tarjeta.getAttribute("data-identificador") || "";
      idEl.className = "mono";

      fragEl.innerHTML = "";
      // RF-08: si se abrió desde una cita de la respuesta (inline o lista de fuentes del turno), muestra la frase copiada.
      var citaTextual = disparador && disparador.getAttribute("data-cita-textual");
      if (!citaTextual && disparador) {
        var claveCita = disparador.getAttribute("data-cite");
        var turnoContenedor = disparador.closest(".copilot-card");
        if (claveCita && turnoContenedor) {
          var enlaceInline = turnoContenedor.querySelector("[data-cite='" + claveCita + "'][data-cita-textual]");
          if (enlaceInline) {
            citaTextual = enlaceInline.getAttribute("data-cita-textual");
          }
        }
      }
      if (citaTextual) {
        var etiquetaCita = document.createElement("p");
        etiquetaCita.className = "source-quote-label";
        etiquetaCita.textContent = t("evidencia.frase", "Frase que respalda la respuesta:");
        fragEl.appendChild(etiquetaCita);
        var bloqueCita = document.createElement("blockquote");
        bloqueCita.className = "source-quote";
        bloqueCita.textContent = citaTextual;
        fragEl.appendChild(bloqueCita);
      }
      var textoFragmento = tarjeta.getAttribute("data-fragmento") || "";
      if (textoFragmento) {
        var bloque = document.createElement("blockquote");
        bloque.className = "source-fragment";
        bloque.textContent = textoFragmento;
        fragEl.appendChild(bloque);
      }

      var condiciones = tarjeta.getAttribute("data-condiciones");
      if (condiciones) {
        var parrafoCond = document.createElement("p");
        parrafoCond.className = "small";
        parrafoCond.textContent = "Condiciones: " + condiciones;
        fragEl.appendChild(parrafoCond);
      }

      metaEl.innerHTML = "";
      agregarMeta(t("meta.tipo", "Tipo:"), tarjeta.getAttribute("data-tipo"));
      agregarMeta(t("meta.version", "Versión:"), tarjeta.getAttribute("data-version"));
      agregarMeta(t("meta.mercado", "Mercado:"), tarjeta.getAttribute("data-mercado"));
      agregarMeta(t("meta.idioma", "Idioma:"), tarjeta.getAttribute("data-idioma"));
      agregarMeta(t("meta.verificacion", "Última verificación:"), tarjeta.getAttribute("data-verificacion"));
      agregarMeta(t("meta.vigencia", "Vigencia:"), tarjeta.getAttribute("data-vigencia"));
      // RF-66. Solo la fuente abierta aporta sus propios datos de recuperación.
      [[t("meta.seccion", "Sección:"), "seccion"], [t("meta.categoria", "Categoría:"), "categoria"], [t("meta.relevancia", "Relevancia:"), "puntaje"],
        [t("meta.origen", "Origen:"), "origen"]].forEach(function (campo) {
        var valor = tarjeta.getAttribute("data-" + campo[1]);
        if (valor) { agregarMeta(campo[0], valor); }
      });

      dialogo.hidden = false;
      dialogo.querySelector(".source-dialog-body").scrollTop = 0;
      document.body.classList.add("dialog-open");
      tituloEl.focus();
    }

    function cerrarDialogo() {
      if (dialogo.hidden) {
        return;
      }
      dialogo.hidden = true;
      document.body.classList.remove("dialog-open");
      if (disparadorActivo && typeof disparadorActivo.focus === "function") {
        disparadorActivo.focus();
      }
      disparadorActivo = null;
    }

    document.addEventListener("click", function (ev) {
      var enlace = ev.target.closest("[data-cite]");
      if (!enlace) {
        return;
      }
      var clave = enlace.getAttribute("data-cite");
      if (!clave) {
        return;
      }
      var origen = buscarOrigenDatosFuente(enlace, clave);
      if (origen) {
        ev.preventDefault();
        abrirFuenteDesdeTarjeta(origen, enlace);
      }
    });

    if (btnCerrar) {
      btnCerrar.addEventListener("click", cerrarDialogo);
    }
    if (btnVolver) {
      btnVolver.addEventListener("click", cerrarDialogo);
    }
    dialogo.addEventListener("click", function (ev) {
      if (ev.target === dialogo) {
        cerrarDialogo();
      }
    });
    document.addEventListener("keydown", function (ev) {
      if (dialogo.hidden) {
        return;
      }
      if (ev.key === "Escape") {
        ev.preventDefault();
        cerrarDialogo();
        return;
      }
      if (ev.key === "Tab") {
        var enfocables = dialogo.querySelectorAll("button:not([disabled]), [href], [tabindex]:not([tabindex='-1'])");
        if (enfocables.length === 0) {
          return;
        }
        var primero = enfocables[0];
        var ultimo = enfocables[enfocables.length - 1];
        if (ev.shiftKey && document.activeElement === primero) {
          ev.preventDefault();
          ultimo.focus();
        } else if (!ev.shiftKey && document.activeElement === ultimo) {
          ev.preventDefault();
          primero.focus();
        }
      }
    });
  }

  function configurarFormularioConsulta() {
    var formulario = document.getElementById("query-form");
    var campo = document.getElementById("customer-query");
    var boton = document.getElementById("send-submit");
    var estado = document.getElementById("thread-status");
    if (!formulario || !campo || !boton) {
      return;
    }

    campo.addEventListener("keydown", function (ev) {
      if (ev.key === "Enter" && !ev.shiftKey && !ev.isComposing) {
        ev.preventDefault();
        if (typeof formulario.requestSubmit === "function") {
          formulario.requestSubmit();
        } else {
          formulario.submit();
        }
      }
    });

    formulario.addEventListener("submit", function () {
      if (boton.getAttribute("aria-busy") === "true") {
        return;
      }
      if (campo.value && campo.value.trim().length > 0) {
        recordarEnfocarUltimoTurno();
        boton.setAttribute("aria-busy", "true");
        boton.disabled = true;
        var etiqueta = boton.querySelector("span:last-child");
        if (etiqueta) {
          etiqueta.textContent = t("fuentes.consultando", "Consultando fuentes…");
        }
        if (estado) {
          estado.textContent = t("fuentes.buscando", "Consultando políticas y preguntas frecuentes…");
        }
      }
    });
  }

  /* Después de preguntar, la página vuelve a cargarse con toda la conversación: se marca el
   * envío para llevar al operador al último turno en la carga siguiente. */
  var CLAVE_ENFOCAR_ULTIMO = "wm-enfocar-ultimo";

  function recordarEnfocarUltimoTurno() {
    try {
      window.sessionStorage.setItem(CLAVE_ENFOCAR_ULTIMO, "1");
    } catch (_err) {
      /* Sin almacenamiento de sesión: la página se muestra desde el inicio. */
    }
  }

  function consumirEnfocarUltimoTurno() {
    try {
      var marcado = window.sessionStorage.getItem(CLAVE_ENFOCAR_ULTIMO) === "1";
      window.sessionStorage.removeItem(CLAVE_ENFOCAR_ULTIMO);
      return marcado;
    } catch (_err) {
      return false;
    }
  }

  /* Lleva el foco a la respuesta del último turno, respetando prefers-reduced-motion.
   * Si hay un diálogo abierto (por ejemplo, el de terminar conversación), el foco es suyo. */
  function enfocarUltimoTurno() {
    if (!consumirEnfocarUltimoTurno() || document.getElementById("end-dialog")) {
      return;
    }
    var lista = document.getElementById("thread-list");
    if (!lista) {
      return;
    }
    var respuestas = lista.querySelectorAll(".thread-item-copilot, .thread-item-status");
    if (respuestas.length === 0) {
      return;
    }
    var ultimo = respuestas[respuestas.length - 1];
    var destino = ultimo.querySelector(".copilot-card, .alert") || ultimo;
    if (!destino.hasAttribute("tabindex")) {
      destino.setAttribute("tabindex", "-1");
    }
    var sinMovimiento = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    destino.focus({ preventScroll: true });
    destino.scrollIntoView({ behavior: sinMovimiento ? "auto" : "smooth", block: "start" });
    // Las fuentes web y los iconos cambian la altura de lo que está arriba al terminar de cargar
    // (sobre todo a 375 px): se vuelve a colocar el turno, sin animación, cuando todo cargó.
    var recolocar = function () {
      if (document.activeElement === destino) {
        destino.scrollIntoView({ behavior: "auto", block: "start" });
      }
    };
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(recolocar);
    }
    window.addEventListener("load", recolocar, { once: true });
  }

  /* Copia y fuentes usan delegación documental: solo hay que dibujar los iconos nuevos. */
  window.WellmartChatUI = {
    actualizar: function () {
      insertarIconos(document);
    }
  };

  document.addEventListener("DOMContentLoaded", function () {
    insertarIconos(document);
    configurarCopiaRespuesta();
    configurarDialogoFuente();
    configurarFormularioConsulta();
    enfocarUltimoTurno();
  });
})();

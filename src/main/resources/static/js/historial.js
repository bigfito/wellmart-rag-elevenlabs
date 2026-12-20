/*
 * Panel lateral del historial. La petición va después de cargar la página
 * para no retrasar la respuesta del copiloto. Si la sesión venció, redirige a /login.
 */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo) => respaldo);

  // /home usa el contenedor de la pestaña; /historial ya incluye el fragmento SSR.
  var panel = document.getElementById("panel-historial")
    || document.querySelector('.historial-main [data-fragment="panel-historial"]');
  var estado = document.getElementById("historial-estado");
  if (!panel) {
    return;
  }

  var ultimaUrl = "/historial/panel";
  var secuencia = 0;

  function direccionDelPanel(url) {
    if (url.indexOf("/historial/panel") === 0) {
      return url;
    }
    if (url.indexOf("/historial/") === 0) {
      return null;
    }
    if (url.indexOf("/historial") === 0) {
      return "/historial/panel" + url.substring("/historial".length);
    }
    return null;
  }

  function marcarOcupado(ocupado) {
    panel.setAttribute("aria-busy", ocupado ? "true" : "false");
    if (estado) {
      estado.hidden = !ocupado;
      estado.textContent = ocupado ? t("historial.cargando", "Cargando el historial…") : "";
    }
  }

  function fragmentoValido(html) {
    var temporal = new DOMParser().parseFromString(html, "text/html");
    return temporal.querySelector('[data-fragment="panel-historial"]');
  }

  function dibujarIconos(raiz) {
    var mapa = window.WM_ICONOS || {};
    var nodos = (raiz || document).querySelectorAll("[data-icon]");
    for (var i = 0; i < nodos.length; i++) {
      var nodo = nodos[i];
      if (nodo.querySelector("svg.icon")) {
        continue;
      }
      var trazos = mapa[nodo.getAttribute("data-icon")];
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

  function pintar(fragmento) {
    // En /historial conservamos la raíz SSR; en /home montamos el fragmento completo.
    if (panel.hasAttribute("data-fragment")) {
      panel.replaceChildren(...fragmento.childNodes);
    } else {
      panel.replaceChildren(fragmento);
    }
    dibujarIconos(panel);
  }

  var ultimaAccion = "inicial";

  function enfocar(accion) {
    if (accion === "busqueda") {
      var campo = panel.querySelector("#consulta-historial");
      if (campo) {
        campo.focus();
        return;
      }
    }
    if (accion === "pagina") {
      var actual = panel.querySelector('.pagination a[aria-current="page"]');
      if (actual) {
        actual.focus();
        return;
      }
    }
    if (accion === "orden") {
      var ordenActivo = panel.querySelector('.historial-orden a[aria-current="true"]');
      if (ordenActivo) {
        ordenActivo.focus();
        return;
      }
    }
    if (accion === "tamano") {
      var tamano = panel.querySelector("#tamano-historial");
      if (tamano) {
        tamano.focus();
        return;
      }
    }
    var tituloLista = panel.querySelector("#lista-titulo");
    if (tituloLista) {
      tituloLista.setAttribute("tabindex", "-1");
      tituloLista.focus();
    }
  }

  function focoSigueEnElPanelOEnBody() {
    var activo = document.activeElement;
    return !activo || activo === document.body || panel.contains(activo);
  }

  function mostrarError(accion) {
    var mover = accion && focoSigueEnElPanelOEnBody();
    var aviso = document.createElement("p");
    aviso.className = "alert alert-error";
    aviso.setAttribute("role", "alert");
    aviso.textContent = t("historial.errorCarga", "No pudimos cargar el historial.");
    var boton = document.createElement("button");
    boton.type = "button";
    boton.className = "btn btn-secondary";
    boton.id = "historial-reintentar";
    boton.textContent = t("accion.reintentar", "Reintentar");
    panel.replaceChildren(aviso, boton);
    if (boton) {
      boton.addEventListener("click", function () {
        cargar(ultimaUrl, ultimaAccion);
      });
    }
    dibujarIconos(panel);
    if (mover && boton) {
      boton.focus();
    }
  }

  function cargar(url, accion) {
    ultimaUrl = url;
    if (accion) {
      ultimaAccion = accion;
    }
    var peticion = ++secuencia;
    marcarOcupado(true);
    fetch(url, { headers: { "Accept": "text/html" }, credentials: "same-origin", redirect: "follow" })
      .then(function (respuesta) {
        if (respuesta.redirected && respuesta.url.indexOf("/login") !== -1) {
          window.location.assign(respuesta.url);
          return null;
        }
        if (!respuesta.ok) {
          throw new Error("historial");
        }
        return respuesta.text().then(function (html) {
          return { html: html, urlFinal: respuesta.url };
        });
      })
      .then(function (resultado) {
        if (resultado == null || peticion !== secuencia) {
          return;
        }
        if (resultado.urlFinal.indexOf("/login") !== -1) {
          window.location.assign(resultado.urlFinal);
          return;
        }
        var fragmento = fragmentoValido(resultado.html);
        if (!fragmento) {
          throw new Error("historial");
        }
        var mover = accion && focoSigueEnElPanelOEnBody();
        pintar(fragmento);
        marcarOcupado(false);
        if (mover) {
          enfocar(accion);
        }
      })
      .catch(function () {
        if (peticion !== secuencia) {
          return;
        }
        marcarOcupado(false);
        mostrarError(accion);
      });
  }

  panel.addEventListener("click", function (evento) {
    var enlace = evento.target.closest("a");
    if (!enlace || !panel.contains(enlace)) {
      return;
    }
    var destino = direccionDelPanel(enlace.getAttribute("href") || "");
    if (!destino) {
      return;
    }
    evento.preventDefault();
    var accion = "busqueda";
    if (enlace.closest(".historial-orden")) {
      accion = "orden";
    } else if (enlace.closest(".pagination")) {
      accion = "pagina";
    }
    cargar(destino, accion);
  });

  panel.addEventListener("submit", function (evento) {
    var formulario = evento.target;
    if (!formulario || formulario.tagName !== "FORM") {
      return;
    }
    evento.preventDefault();
    var datos = new URLSearchParams(new FormData(formulario));
    cargar("/historial/panel?" + datos.toString(), "busqueda");
  });

  panel.addEventListener("change", function (evento) {
    var campo = evento.target;
    if (!campo || campo.tagName !== "SELECT" || !panel.contains(campo)) {
      return;
    }
    if (campo.id !== "tamano-historial") {
      return;
    }
    var formulario = campo.closest("form");
    if (!formulario) {
      return;
    }
    evento.preventDefault();
    var datos = new URLSearchParams(new FormData(formulario));
    datos.set("pagina", "1");
    cargar("/historial/panel?" + datos.toString(), "tamano");
  });

  var pestanas = document.querySelectorAll("#context-panel [role='tab']");
  pestanas.forEach(function (pestana, indice) {
    pestana.addEventListener("keydown", function (evento) {
      var siguiente = indice;
      if (evento.key === "ArrowRight") {
        siguiente = (indice + 1) % pestanas.length;
      } else if (evento.key === "ArrowLeft") {
        siguiente = (indice - 1 + pestanas.length) % pestanas.length;
      } else if (evento.key === "Home") {
        siguiente = 0;
      } else if (evento.key === "End") {
        siguiente = pestanas.length - 1;
      } else {
        return;
      }
      evento.preventDefault();
      activar(siguiente);
    });
    pestana.addEventListener("click", function () {
      activar(indice);
    });
  });

  function activar(indice) {
    pestanas.forEach(function (pestana, actual) {
      var elegida = actual === indice;
      pestana.setAttribute("aria-selected", elegida ? "true" : "false");
      pestana.tabIndex = elegida ? 0 : -1;
      var control = document.getElementById(pestana.getAttribute("aria-controls"));
      if (control) {
        control.hidden = !elegida;
      }
      if (elegida) {
        pestana.focus();
      }
    });
  }

  if (panel.hasAttribute("data-fragment")) {
    // La página completa ya trae los resultados: solo hidratamos sus iconos.
    dibujarIconos(panel);
  } else {
    cargar("/historial/panel");
  }
})();

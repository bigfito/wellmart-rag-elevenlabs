// Contacto, el rastro y el filtro de citas usan los controles nativos y el CSS de la aplicación.
(() => {
  "use strict";
  const porId = id => document.getElementById(id);
  let temporizador;

  function avisar() {
    let aviso = porId("toast");
    if (!aviso) {
      aviso = document.createElement("div");
      aviso.id = "toast";
      aviso.className = "toast";
      aviso.setAttribute("role", "status");
      document.body.append(aviso);
    }
    aviso.textContent = "Modo estático. No se envió ni se guardó información.";
    aviso.hidden = false;
    clearTimeout(temporizador);
    temporizador = setTimeout(() => { aviso.hidden = true; }, 3200);
  }

  document.addEventListener("submit", evento => {
    evento.preventDefault();
    avisar();
  });
  porId("actividad-cancelar")?.addEventListener("click", avisar);
  porId("toggle-password")?.addEventListener("click", evento => {
    const campo = porId("login-password");
    const visible = campo.type === "password";
    campo.type = visible ? "text" : "password";
    evento.currentTarget.setAttribute("aria-pressed", String(visible));
    evento.currentTarget.setAttribute("aria-label", visible ? "Ocultar contraseña" : "Mostrar contraseña");
  });

  const menu = porId("nav-toggle");
  function mostrarMenu(abierto) {
    porId("app-nav").classList.toggle("is-open", abierto);
    menu.setAttribute("aria-expanded", String(abierto));
  }
  if (menu) {
    document.body.classList.add("js-acceso");
    menu.addEventListener("click", () => mostrarMenu(menu.getAttribute("aria-expanded") !== "true"));
    document.addEventListener("click", evento => {
      if (!evento.target.closest("#nav-toggle, #app-nav")) mostrarMenu(false);
    });
  }

  const panel = porId("context-panel");
  if (panel) {
    const tabs = [...panel.querySelectorAll('[role="tab"]')];
    for (const tab of tabs) {
      tab.addEventListener("click", () => {
        for (const opcion of tabs) {
          opcion.setAttribute("aria-selected", String(opcion === tab));
          opcion.tabIndex = opcion === tab ? 0 : -1;
          porId(opcion.getAttribute("aria-controls")).hidden = opcion !== tab;
        }
      });
      tab.addEventListener("keydown", evento => {
        if (!["ArrowLeft", "ArrowRight", "Home", "End"].includes(evento.key)) return;
        evento.preventDefault();
        const siguiente = evento.key === "Home" ? tabs[0] : evento.key === "End" ? tabs[1] : tabs.find(t => t !== tab);
        siguiente.focus();
        siguiente.click();
      });
    }
    const movil = matchMedia("(max-width: 47.99rem)");
    const boton = document.createElement("button");
    boton.className = "btn btn-secondary";
    boton.textContent = "Historial y memoria";
    boton.setAttribute("aria-controls", panel.id);
    panel.before(boton);
    function mostrarPanel(abierto) {
      boton.hidden = !movil.matches;
      panel.hidden = movil.matches && !abierto;
      boton.setAttribute("aria-expanded", String(!panel.hidden));
    }
    boton.addEventListener("click", () => mostrarPanel(panel.hidden));
    movil.addEventListener("change", () => mostrarPanel(false));
    mostrarPanel(false);
  }

  porId("actividad-vista")?.addEventListener("click", evento => {
    const pasos = porId("actividad-pasos");
    pasos.hidden = !pasos.hidden;
    evento.currentTarget.setAttribute("aria-expanded", String(!pasos.hidden));
    porId("actividad-vista-texto").textContent = pasos.hidden ? "Ver actividades" : "Ver menos";
    porId("actividad-titulo").textContent = pasos.hidden ? porId("actividad").dataset.resumen : "Actividad del agente";
  });

  const dialogo = porId("source-dialog");
  let origen;
  function cerrar() {
    dialogo.hidden = true;
    document.body.classList.remove("dialog-open");
    origen.focus();
  }
  document.addEventListener("click", evento => {
    const enlace = evento.target.closest("[data-cite]");
    if (!dialogo || !enlace) return;
    evento.preventDefault();
    origen = enlace;
    const clave = enlace.dataset.cite;
    const ficha = porId("fuente-" + clave) || document.querySelector('[data-identificador][data-cite="' + CSS.escape(clave) + '"]');
    const datos = (ficha || enlace).dataset;
    porId("source-dialog-title").textContent = datos.titulo || "Detalle de fuente";
    porId("source-identifier").textContent = datos.identificador || enlace.textContent;
    porId("source-fragment").textContent = datos.fragmento || enlace.dataset.citaTextual;
    const meta = porId("source-meta");
    meta.replaceChildren();
    for (const [campo, etiqueta] of Object.entries({ condiciones: "Condiciones", tipo: "Tipo",
      version: "Versión", mercado: "Mercado", idioma: "Idioma", verificacion: "Verificación", vigencia: "Vigencia" })) {
      if (!datos[campo]) continue;
      const fila = document.createElement("div");
      fila.append(document.createElement("dt"), document.createElement("dd"));
      fila.firstChild.textContent = etiqueta;
      fila.lastChild.textContent = datos[campo];
      meta.append(fila);
    }
    dialogo.hidden = false;
    document.body.classList.add("dialog-open");
    porId("source-dialog-title").focus();
  });
  dialogo?.addEventListener("click", evento => {
    if (evento.target === dialogo || evento.target.closest("#source-close, #source-back")) cerrar();
  });
  document.addEventListener("keydown", evento => {
    if (dialogo && !dialogo.hidden) {
      if (evento.key === "Escape") cerrar();
      if (evento.key === "Tab") {
        evento.preventDefault();
        const atras = porId("source-back");
        const salir = porId("source-close");
        (document.activeElement === salir || (evento.shiftKey && document.activeElement !== atras) ? atras : salir).focus();
      }
    } else if (evento.key === "Escape" && menu?.getAttribute("aria-expanded") === "true") {
      mostrarMenu(false);
      menu.focus();
    }
  });
})();

/* Wellmart ROC v2. Une cada afirmación de la respuesta con el pasaje que la respalda.
 *
 * Es una mejora progresiva y es el único script nuevo de la interfaz. Lee los atributos que las
 * plantillas y chat.js ya emiten (data-cite, data-cita-textual, data-fragmento...) y no llama al
 * servidor. Sin este archivo, interfaz.js sigue abriendo el diálogo de la fuente.
 */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo, ...valores) =>
    respaldo.replace(/\{(\d+)\}/g, (_, i) => valores[i]));

  var panel = document.getElementById("panel-evidencia");
  var hiloChat = document.getElementById("chat-panel");
  var lateral = document.querySelector(".lateral");
  if (!panel || !hiloChat || !lateral) { return; }

  var escritorio = window.matchMedia("(min-width: 64rem)");
  var SVG = "http://www.w3.org/2000/svg";
  var activa = null;
  var ultimaRespuesta; // Sin definir hasta la primera revisión, aunque no haya respuestas.
  var pendiente = 0;

  var hilo = document.createElementNS(SVG, "svg");
  var curva = document.createElementNS(SVG, "path");
  var margen = document.createElementNS(SVG, "path");
  var punto = document.createElementNS(SVG, "circle");
  hilo.setAttribute("class", "hilo");
  hilo.setAttribute("aria-hidden", "true");
  punto.setAttribute("r", "4");
  hilo.append(curva, margen, punto);
  document.body.append(hilo);

  var anuncio = crear("p", "sr-only");
  anuncio.setAttribute("role", "status");
  document.body.append(anuncio);

  function crear(nombre, clase, texto) {
    var nodo = document.createElement(nombre);
    if (clase) { nodo.className = clase; }
    if (texto) { nodo.textContent = texto; }
    return nodo;
  }

  function fraseDe(cita) {
    var frase = cita.previousElementSibling;
    return frase && frase.tagName === "SPAN" && !frase.classList.contains("cite") ? frase : null;
  }

  /* La tarjeta recuperada aporta la sección. Si no existe, bastan los datos de la lista del turno. */
  function datosDe(cita) {
    // El mismo SKU puede tener otro precio en otro turno o país. No buscarlo en otras tarjetas.
    if (cita.dataset.producto === "true") {
      return {
        producto: true, identificador: cita.dataset.cite, titulo: t("evidencia.producto", "Producto del catálogo"),
        citaTextual: cita.dataset.citaTextual || t("evidencia.referencia", "Este turno solo conserva la referencia del producto.")
      };
    }
    var clave = window.CSS.escape(cita.dataset.cite);
    var turno = cita.closest(".copilot-card");
    var ficha = document.getElementById("fuente-" + cita.dataset.cite);
    var enTurno = turno && turno.querySelector('[data-cite="' + clave + '"][data-fragmento]');
    return Object.assign({}, ficha && ficha.dataset, enTurno && enTurno.dataset, cita.dataset);
  }

  /* Marca la frase copiada dentro del pasaje. Si no coincide, la muestra aparte sin alterarla. */
  function pasajeMarcado(datos) {
    var cuerpo = crear("blockquote");
    var fragmento = datos.fragmento || "";
    var textual = datos.citaTextual || "";
    var inicio = textual ? fragmento.toLocaleLowerCase(document.documentElement?.lang || "es").indexOf(textual.toLocaleLowerCase(document.documentElement?.lang || "es")) : -1;
    if (inicio >= 0) {
      cuerpo.append(fragmento.slice(0, inicio), crear("mark", "", fragmento.slice(inicio, inicio + textual.length)),
        fragmento.slice(inicio + textual.length));
    } else {
      if (textual) { cuerpo.append(crear("mark", "", textual), document.createElement("br")); }
      cuerpo.append(fragmento);
    }
    return cuerpo;
  }

  function enlaceFicha(datos) {
    var enlace = crear("a", "", t("evidencia.ficha", "Ver ficha completa"));
    enlace.href = "#fuente-" + datos.cite;
    enlace.dataset.cite = datos.cite;
    enlace.dataset.ficha = "";
    if (datos.citaTextual) { enlace.dataset.citaTextual = datos.citaTextual; }
    return enlace;
  }

  function pintarPasaje(datos) {
    var articulo = crear("article", "pasaje");
    var referencia = crear("p", "pasaje-referencia");
    referencia.append(crear("span", "mono", datos.identificador || ""));
    if (!datos.producto) { referencia.append(crear("span", "", datos.vigencia || t("evidencia.sinVigencia", "Vigencia no registrada"))); }
    var titulo = crear("h2", "", (datos.seccion || "").replace(/^(?:Sección|Section) \d+: /, "") || datos.titulo || t("fuente.detalle", "Detalle de fuente"));
    articulo.append(referencia, titulo);
    if (datos.seccion && datos.titulo) { articulo.append(crear("p", "pasaje-documento", datos.titulo)); }
    articulo.append(pasajeMarcado(datos));
    if (!datos.producto) {
      var pie = crear("div", "pasaje-pie");
      pie.append(crear("span", "", t("evidencia.verificada", "Verificada: {0}", (datos.verificacion || t("campo.sinRegistro", "No registrado")).replace(/ \(.*\)$/, ""))), enlaceFicha(datos));
      articulo.append(pie);
    }
    panel.replaceChildren(articulo);
  }

  function pintarEnLinea(cita, datos) {
    var bloque = crear("span", "evidencia-linea");
    var textual = crear("span");
    textual.append(crear("mark", "", datos.citaTextual || datos.fragmento || ""));
    bloque.append(crear("b", "", datos.producto ? datos.identificador :
      (datos.seccion || "").replace(/^(?:Sección|Section) \d+: /, "") || datos.titulo || ""), textual);
    if (!datos.producto) { bloque.append(enlaceFicha(datos)); }
    cita.setAttribute("aria-expanded", "true");
    cita.after(bloque);
  }

  function limpiar() {
    document.querySelectorAll(".evidencia-linea").forEach(function (nodo) { nodo.remove(); });
    if (!activa) { return; }
    var frase = fraseDe(activa);
    activa.classList.remove("es-activa");
    activa.removeAttribute("aria-current");
    activa.removeAttribute("aria-expanded");
    if (frase) { frase.classList.remove("es-activa"); }
    activa = null;
  }

  function vacio(mensaje) {
    limpiar();
    panel.replaceChildren(crear("p", "pasaje-vacio", mensaje));
    programar();
  }

  function seleccionar(cita, porOperador) {
    var repetida = activa === cita;
    var datos = datosDe(cita);
    limpiar();
    // En pantallas pequeñas, tocar otra vez la frase cierra su prueba.
    if (repetida && porOperador && !escritorio.matches) { return; }
    pintarPasaje(datos);
    // Al cargar en una pantalla pequeña no se marca nada: la prueba se abre al tocar la frase.
    if (!porOperador && !escritorio.matches) { return; }
    activa = cita;
    cita.classList.add("es-activa");
    cita.setAttribute("aria-current", "true");
    var frase = fraseDe(cita);
    if (frase) { frase.classList.add("es-activa"); }
    if (escritorio.matches) {
      var pestana = document.getElementById("tab-evidencia");
      if (porOperador && pestana && pestana.getAttribute("aria-selected") !== "true") {
        pestana.click();
        cita.focus({ preventScroll: true });
      }
      lateral.scrollTop = 0;
    } else if (porOperador) {
      pintarEnLinea(cita, datos);
    }
    if (porOperador) { anuncio.textContent = t("evidencia.anuncio", "Evidencia: {0}. {1}", datos.identificador || "", datos.citaTextual || ""); }
    programar();
  }

  /* Hilo entre la afirmación y el pasaje. Se oculta si uno de los extremos no está a la vista. */
  function dibujar() {
    pendiente = 0;
    var marca = panel.querySelector("mark");
    var visible = activa && activa.isConnected && marca && escritorio.matches && !panel.hidden
      && !document.body.classList.contains("dialog-open");
    if (visible) {
      var desde = activa.getBoundingClientRect();
      var zona = document.getElementById("chat-historial").getBoundingClientRect();
      var zonaPanel = lateral.getBoundingClientRect();
      var lineas = marca.getClientRects();
      var bloque = marca.closest("blockquote").getBoundingClientRect();
      var y1 = desde.top + desde.height / 2;
      var arriba = lineas[0].top;
      var abajo = lineas[lineas.length - 1].bottom;
      var y2 = arriba + lineas[0].height / 2;
      visible = y1 > zona.top && y1 < zona.bottom && y2 > zonaPanel.top + 48 && y2 < zonaPanel.bottom;
      if (visible) {
        var x1 = desde.right;
        var x2 = bloque.left - 12;
        var medio = (x1 + x2) / 2;
        curva.setAttribute("d", "M" + x1 + " " + y1 + "C" + medio + " " + y1 + " " + medio + " " + y2 + " " + x2 + " " + y2);
        margen.setAttribute("d", "M" + x2 + " " + arriba + "V" + Math.min(abajo, zonaPanel.bottom));
        punto.setAttribute("cx", x1);
        punto.setAttribute("cy", y1);
      }
    }
    hilo.classList.toggle("es-visible", Boolean(visible));
  }
  function programar() {
    if (!pendiente) { pendiente = window.requestAnimationFrame(dibujar); }
  }

  function prepararUltima(confirmada) {
    var respuestas = Array.from(hiloChat.querySelectorAll(".thread-item-copilot, .thread-item-status")).filter(function (respuesta) {
      return !respuesta.closest("[hidden]");
    });
    var ultima = respuestas[respuestas.length - 1] || null;
    hiloChat.querySelectorAll(".cite-inline[data-cite]").forEach(function (cita) {
      var frase = fraseDe(cita);
      if (frase) { frase.classList.add("tiene-prueba"); }
    });
    if (!confirmada && ultima === ultimaRespuesta && (!activa || activa.isConnected)) { return; }
    ultimaRespuesta = ultima;
    // El observador recuerda el final del DOM para no sustituir la ejecución confirmada
    // por una respuesta más reciente de otra pestaña al procesar la misma mutación.
    var objetivo = confirmada || ultima;
    var primera = objetivo && objetivo.querySelector(".cite-inline[data-cite]");
    if (primera) { seleccionar(primera, false); }
    else { vacio(ultima ? t("evidencia.sinCitas", "El copiloto no citó fuentes en este turno.") : t("evidencia.vacia", "Cuando el copiloto responda, aquí verás el pasaje que respalda cada afirmación.")); }
  }

  /* Fase de captura: llega antes que interfaz.js, que abriría el diálogo. La ficha completa sí lo usa. */
  document.addEventListener("click", function (evento) {
    var objetivo = evento.target;
    var memoria = objetivo.closest('#chat-panel button[data-memoria-cliente="true"]');
    if (memoria) {
      var pestana = document.getElementById("tab-memoria");
      if (!pestana || !document.getElementById("panel-memoria")) { return; }
      if (!escritorio.matches && !abrir) { return; }
      pestana.click();
      if (!escritorio.matches) {
        retorno = memoria;
        mostrarLateral(true, false);
      } else {
        pestana.focus();
      }
      lateral.scrollTop = 0;
      anuncio.textContent = t("evidencia.memoria", "Memoria del cliente abierta.");
      return;
    }
    var frase = objetivo.closest(".tiene-prueba");
    var cita = frase ? frase.nextElementSibling : objetivo.closest("#chat-panel .cite-inline[data-cite]");
    if (!cita) { return; }
    // Seleccionar texto para copiarlo no cambia la evidencia.
    if (frase && String(window.getSelection())) { return; }
    evento.preventDefault();
    evento.stopPropagation();
    seleccionar(cita, true);
  }, true);

  var abrir = document.getElementById("abrir-lateral");
  var retorno = null;
  function mostrarLateral(abierto, devolverFoco) {
    lateral.classList.toggle("is-open", abierto);
    abrir.setAttribute("aria-expanded", String(abierto));
    if (abierto) { lateral.querySelector('[role="tab"][aria-selected="true"]').focus(); }
    else {
      if (devolverFoco) { (retorno && retorno.isConnected ? retorno : abrir).focus(); }
      retorno = null;
    }
  }
  if (abrir) {
    abrir.addEventListener("click", function () { mostrarLateral(!lateral.classList.contains("is-open"), true); });
    var cerrar = document.getElementById("cerrar-lateral");
    if (cerrar) { cerrar.addEventListener("click", function () { mostrarLateral(false, true); }); }
    document.addEventListener("keydown", function (evento) {
      if (evento.key === "Escape" && lateral.classList.contains("is-open") && !document.body.classList.contains("dialog-open")) {
        mostrarLateral(false, true);
      }
    });
  }

  new MutationObserver(function () { prepararUltima(); }).observe(hiloChat, { childList: true, subtree: true, attributes: true, attributeFilter: ["hidden"] });
  new MutationObserver(programar).observe(document.body, { attributes: true, attributeFilter: ["class"] });
  new MutationObserver(programar).observe(panel, { attributes: true, attributeFilter: ["hidden"] });
  new ResizeObserver(programar).observe(hiloChat);
  window.addEventListener("resize", programar);
  document.addEventListener("scroll", programar, true);
  document.addEventListener("toggle", programar, true);
  escritorio.addEventListener("change", function () {
    if (lateral.classList.contains("is-open")) { mostrarLateral(false, false); }
    if (activa) { seleccionar(activa, false); }
  });
  if (document.fonts) { document.fonts.ready.then(programar); }

  function activarEvidencia() {
    var pestana = document.getElementById("tab-evidencia");
    if (pestana && pestana.getAttribute("aria-selected") !== "true") { pestana.click(); }
    panel.hidden = false;
    if (!escritorio.matches && abrir && !lateral.classList.contains("is-open")) {
      mostrarLateral(true, false);
    }
    lateral.scrollTop = 0;
    programar();
  }

  function resaltarFuente(datos) {
    var idPresente = datos && String(datos.id || "").trim().length > 0;
    var extractoPresente = datos && String(datos.extracto || "").trim().length > 0;
    if (!datos || typeof datos !== "object" || (!idPresente && !extractoPresente)) {
      return { ok: false, error: "fuente_invalida" };
    }
    var clave = String(datos.id || "").replace(/#/g, "-");
    var cita = hiloChat.querySelector('.cite-inline[data-cite="' + window.CSS.escape(clave) + '"]');
    if (cita) {
      seleccionar(cita, true);
    } else {
      limpiar();
      pintarPasaje({
        identificador: datos.cita || datos.id || "",
        titulo: datos.titulo,
        seccion: datos.seccion,
        fragmento: datos.extracto || datos.citaTextual || "",
        citaTextual: datos.citaTextual || datos.extracto || "",
        vigencia: datos.vigencia,
        verificacion: datos.verificacion,
        cite: clave
      });
      activarEvidencia();
    }
    anuncio.textContent = t("voz.agente.fuenteResaltada", "Fuente resaltada");
    return { ok: true, id: datos.id || clave };
  }

  function mostrarProducto(datos) {
    var sku = String(datos && datos.sku || "").trim().toUpperCase();
    if (!sku) { return { ok: false, error: "sku_requerido" }; }
    var resumen = [];
    ["categoria", "tamano", "linea", "pais"].forEach(function (campo) {
      if (datos[campo] !== undefined && datos[campo] !== null && String(datos[campo]).trim()) {
        resumen.push(String(datos[campo]).trim());
      }
    });
    if (datos.precioLista !== undefined && datos.precioLista !== null && String(datos.precioLista).trim()) {
      var respaldoPrecio = (document.documentElement?.lang || "es").toLowerCase().startsWith("en") ? "List price" : "Precio de lista";
      var precio = t("dato.precio", respaldoPrecio) + ": " + String(datos.precioLista).trim();
      if (datos.moneda) { precio += " " + String(datos.moneda).trim(); }
      resumen.push(precio);
    } else if (datos.moneda) {
      resumen.push(String(datos.moneda).trim());
    }
    limpiar();
    pintarPasaje({
      producto: true,
      identificador: "producto:" + sku,
      titulo: datos.nombre || t("evidencia.producto", "Producto del catálogo"),
      citaTextual: resumen.join(" · ")
    });
    activarEvidencia();
    anuncio.textContent = t("voz.agente.productoMostrado", "Producto mostrado");
    return { ok: true, referencia: "producto:" + sku };
  }

  function mostrarAlertaEscalamiento(datos) {
    var alerta = document.getElementById("voz-agente-alerta");
    if (!alerta) { return { ok: false, error: "alerta_no_disponible" }; }
    var icono = alerta.querySelector("[data-icon]");
    var iconoNuevo = !icono;
    if (iconoNuevo) { icono = crear("span"); }
    icono.setAttribute("data-icon", "alert-triangle");
    icono.setAttribute("aria-hidden", "true");
    var contenido = crear("div", "voz-agente-alerta-contenido");
    contenido.append(crear("strong", "alert-title",
      t("voz.agente.alertaEscalamiento", "Se detectó una alerta de escalamiento; revise la conversación antes de continuar.")));
    ["motivo", "equipo", "detalle"].forEach(function (campo) {
      if (datos && datos[campo] !== undefined && datos[campo] !== null && String(datos[campo]).trim()) {
        contenido.append(crear("p", "", String(datos[campo]).trim()));
      }
    });
    alerta.replaceChildren(icono, contenido);
    alerta.hidden = false;
    if (iconoNuevo && typeof window.WellmartChatUI?.actualizar === "function") {
      window.WellmartChatUI.actualizar();
    }
    return { ok: true };
  }

  window.WellmartEvidencia = {
    seleccionar: function (cita) { seleccionar(cita, true); },
    sincronizar: prepararUltima,
    resaltarFuente: resaltarFuente,
    mostrarProducto: mostrarProducto,
    mostrarAlertaEscalamiento: mostrarAlertaEscalamiento
  };
  prepararUltima();
})();

/* RF-51 y RF-63: envío progresivo del chat y seguimiento de ejecuciones por SSE. */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo, ...valores) =>
    respaldo.replace(/\{(\d+)\}/g, (_, i) => valores[i]));

  var panel = document.getElementById("chat-panel");
  var formulario = document.getElementById("query-form");
  var texto = document.getElementById("customer-query");
  var boton = document.getElementById("send-submit");
  if (!panel || !formulario || !texto || !boton) { return; }
  var historial = document.getElementById("chat-historial");
  var lista = document.getElementById("thread-list");
  var nuevoAviso = document.getElementById("chat-nuevo");
  var ocupado = false;
  var solicitud = 0;
  var controlador = null;
  var estadoHttp = 0;
  var huellaEnvio = null;
  var ejecucion = null;
  var estadosActividad = {
    COMPLETED: ["circle-check", t("actividad.completada", "Completada")],
    RUNNING: ["loader-2", t("actividad.enCurso", "En curso")],
    FAILED: ["alert-circle", t("actividad.fallida", "Fallida")],
    PENDING: ["clock", t("estado.pendiente", "Pendiente")],
    SKIPPED: ["x", t("actividad.omitida", "Omitida")],
    CANCELLED: ["circle-x", t("estado.cancelada", "Cancelada")]
  };
  var eventosAgente = ["AGENT_STARTED", "AGENT_ACTIVITY", "RESPONSE_COMPLETED",
    "AGENT_COMPLETED", "AGENT_FAILED", "AGENT_CANCELLED"];

  function estaAbajo() {
    return historial.scrollHeight - historial.scrollTop - historial.clientHeight < 100;
  }
  function irAbajo() {
    historial.scrollTop = historial.scrollHeight;
    nuevoAviso.hidden = true;
  }
  function dimensionar() {
    texto.style.height = "auto";
    texto.style.height = Math.min(texto.scrollHeight, 128) + "px";
  }
  function firma(origen) {
    var contexto = origen || panel;
    return (contexto.dataset.conversacionId || "") + "|" + (contexto.dataset.clienteId || "");
  }
  function nuevoEnvioId() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") { return window.crypto.randomUUID(); }
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, function (letra) {
      var aleatorio = Math.random() * 16 | 0;
      return (letra === "x" ? aleatorio : (aleatorio & 3 | 8)).toString(16);
    });
  }
  function crear(nombre, clase, contenido) {
    var nodo = document.createElement(nombre);
    if (clase) { nodo.className = clase; }
    if (contenido) { nodo.textContent = contenido; }
    return nodo;
  }
  function avatar(operador) {
    var nodo = crear("span", "chat-avatar " + (operador ? "chat-avatar-operador" : "chat-avatar-agente"),
      operador ? "ML" : "");
    nodo.setAttribute("aria-hidden", "true");
    if (!operador) { nodo.dataset.icon = "sparkles"; }
    return nodo;
  }
  function quitarPendientes() {
    lista.querySelectorAll("[data-envio-pendiente], [data-espera-turno]").forEach(function (nodo) {
      nodo.remove();
    });
    var vacio = document.getElementById("thread-empty");
    if (vacio && !lista.querySelector(".thread-item-operator, .thread-item-copilot")) {
      vacio.hidden = false;
    }
  }
  function mostrarOperador(consulta, id) {
    var li = crear("li", "thread-item thread-item-operator chat-mensaje chat-mensaje-operador");
    li.dataset.envioPendiente = String(id);
    var burbuja = crear("article", "msg-operator chat-burbuja");
    var cabecera = crear("div", "msg-operator-head");
    cabecera.appendChild(crear("strong", "chat-autor", t("chat.tu", "Tú")));
    var numero = lista.querySelectorAll(".thread-item-operator").length + 1;
    cabecera.appendChild(crear("span", "turn-badge", t("chat.turno", "Turno {0}", numero)));
    var ahora = new Date();
    var hora = crear("time", "", ahora.toLocaleTimeString(document.documentElement?.lang || "es", { timeZone: "America/Mexico_City", hour: "2-digit", minute: "2-digit" }));
    hora.dateTime = ahora.toISOString();
    cabecera.appendChild(hora);
    burbuja.appendChild(cabecera);
    burbuja.appendChild(crear("p", "", consulta));
    li.append(burbuja, avatar(true));
    lista.appendChild(li);
    var vacio = document.getElementById("thread-empty");
    if (vacio) { vacio.hidden = true; }
    return li;
  }
  function mostrarEspera(id) {
    var li = crear("li", "chat-mensaje chat-mensaje-agente chat-espera");
    li.dataset.esperaTurno = String(id);
    li.setAttribute("role", "status");
    var burbuja = crear("div", "agent-message chat-burbuja");
    burbuja.appendChild(crear("strong", "chat-autor", t("chat.copiloto", "Copiloto ROC")));
    var puntos = crear("span", "chat-espera-puntos");
    puntos.setAttribute("aria-label", t("chat.respondiendo", "El agente está respondiendo"));
    puntos.append(crear("i"), crear("i"), crear("i"));
    burbuja.appendChild(puntos);
    li.append(avatar(false), burbuja);
    lista.appendChild(li);
  }
  function fijarOcupado(valor) {
    ocupado = valor;
    var activo = Boolean(panel.dataset.conversacionId);
    boton.disabled = valor || !activo;
    texto.disabled = valor || !activo;
    boton.setAttribute("aria-busy", String(valor));
    var desconectar = document.getElementById("desconectar");
    if (desconectar) { desconectar.disabled = valor || !activo; }
    var estado = document.getElementById("thread-status");
    if (estado && valor) { estado.textContent = t("chat.espera", "El agente está respondiendo…"); }
    else if (estado && estado.textContent === t("chat.espera", "El agente está respondiendo…")) {
      estado.textContent = t("chat.listo", "Listo para consultar");
    }
  }
  // RF-66. El resultado confirmado por SSE lleva las fuentes del turno exacto.
  function tarjetaFuente(fuente, citada) {
    var tarjeta = crear("article", "result-card");
    tarjeta.id = "fuente-" + fuente.claveDom;
    var atributos = {
      titulo: fuente.titulo, identificador: fuente.etiquetaCita, fragmento: fuente.fragmento,
      condiciones: fuente.condiciones, tipo: fuente.tipoLegible, version: fuente.version,
      mercado: fuente.mercado, idioma: fuente.idioma, verificacion: fuente.ultimaVerificacion,
      vigencia: fuente.vigenciaTexto, seccion: fuente.subtituloSeccion, categoria: fuente.categoria,
      puntaje: fuente.resumenPuntaje, origen: fuente.detalleOrigenHibrido
    };
    Object.keys(atributos).forEach(function (clave) {
      if (atributos[clave] != null) { tarjeta.dataset[clave] = atributos[clave]; }
    });
    var codigo = crear("div", "fuentes-codigo");
    codigo.appendChild(crear("span", "", fuente.etiquetaCita));
    if (citada) { codigo.appendChild(crear("span", "fuentes-citada", t("fuente.citada", "Citada"))); }
    var titulo = crear("h4");
    var enlace = crear("a", "result-title", fuente.subtituloSeccion || fuente.titulo);
    enlace.setAttribute("href", "#" + tarjeta.id);
    enlace.dataset.cite = fuente.claveDom;
    titulo.appendChild(enlace);
    var abrir = crear("span", "fuentes-abrir");
    abrir.dataset.icon = "chevron-right";
    abrir.setAttribute("aria-hidden", "true");
    var detalle = crear("div", "fuentes-detalle");
    if (fuente.subtituloSeccion) { detalle.appendChild(crear("p", "", fuente.titulo)); }
    if (fuente.condiciones) { detalle.appendChild(crear("p", "", t("fuente.conCondiciones", "Condiciones: {0}", fuente.condiciones))); }
    detalle.appendChild(crear("strong", "", fuente.resumenPuntaje));
    if (fuente.detalleOrigenHibrido) { detalle.appendChild(crear("p", "", fuente.detalleOrigenHibrido)); }
    detalle.appendChild(crear("p", "", t("fuente.metadata", "{0} · Categoría: {1} · Versión: {2} · Verificación: {3}",
      fuente.vigenciaTexto, fuente.categoria, fuente.version, fuente.ultimaVerificacion)));
    tarjeta.append(crear("span", "fuentes-indice", String(fuente.posicion)), codigo, titulo,
      crear("p", "fuentes-extracto", fuente.fragmento), abrir, detalle);
    return tarjeta;
  }
  function listaFuentes(fuentes, citas, politicas) {
    var seccion = crear("section", "fuentes-panel");
    var cabecera = crear("div", "fuentes-panel-titulo");
    var titulo = crear("h3", "", politicas ? t("nav.politicas", "Políticas") : t("faq.nombre", "Preguntas frecuentes"));
    titulo.id = politicas ? "policies-title" : "faqs-title";
    seccion.setAttribute("aria-labelledby", titulo.id);
    var icono = crear("span");
    icono.dataset.icon = politicas ? "book-2" : "message-circle";
    icono.setAttribute("aria-hidden", "true");
    cabecera.append(icono, titulo, crear("span", "fuentes-cuenta", String(fuentes.length)));
    seccion.appendChild(cabecera);
    if (!fuentes.length) {
      seccion.appendChild(crear("p", "fuentes-vacio", t("fuentes.vacio", "Sin coincidencias vigentes para esta consulta.")));
      return seccion;
    }
    seccion.appendChild(crear("p", "fuentes-no-citadas", t("fuentes.sinCitas", "La respuesta no cita fuentes de este tipo.")));
    var resultados = crear("ol", "fuentes-lista");
    resultados.setAttribute("tabindex", "0");
    resultados.setAttribute("aria-label", t("fuentes.relevancia", "{0} por relevancia", titulo.textContent));
    fuentes.forEach(function (fuente) {
      var fila = crear("li");
      var citada = citas.has(fuente.id);
      fila.dataset.citada = String(citada);
      fila.appendChild(tarjetaFuente(fuente, citada));
      resultados.appendChild(fila);
    });
    seccion.appendChild(resultados);
    return seccion;
  }
  function fuentesTurno(turno) {
    var politicas = turno.politicasRecuperadas || [];
    var faqs = turno.faqsRecuperadas || [];
    if (!politicas.length && !faqs.length) { return null; }
    var citas = new Set((turno.citas || []).map(function (f) { return f.id; }).filter(Boolean));
    var seccion = crear("section", "sources-section");
    seccion.id = "retrieved-sources";
    seccion.setAttribute("aria-labelledby", "retrieved-sources-title");
    var columnas = crear("div", "fuentes-columnas");
    columnas.append(listaFuentes(politicas, citas, true), listaFuentes(faqs, citas, false));
    seccion.appendChild(columnas);
    if (window.WellmartFuentes) { window.WellmartFuentes.contexto(seccion, turno); }
    return seccion;
  }
  function actualizarFuentes(documento, turno) {
    var actual = document.getElementById("retrieved-sources");
    var nuevo = turno ? fuentesTurno(turno) : documento.getElementById("retrieved-sources");
    if (actual && nuevo) { actual.replaceWith(nuevo); }
    else if (actual && (turno || estadoHttp === 200)) { actual.remove(); }
    else if (nuevo) {
      var lateral = document.getElementById("context-panel");
      if (lateral) { lateral.after(nuevo); }
    }
    if (window.WellmartFuentes) { window.WellmartFuentes.preparar(); }
  }
  function actualizarAvisoContexto(documento) {
    var avisoNuevoContexto = documento.getElementById("conexion-error");
    var avisoContexto = document.getElementById("conexion-error");
    if (avisoContexto && avisoNuevoContexto) { avisoContexto.replaceWith(avisoNuevoContexto); }
    else if (avisoContexto) { avisoContexto.remove(); }
    else if (avisoNuevoContexto) { document.getElementById("cabecera-chat").appendChild(avisoNuevoContexto); }
  }
  function quitarAvisoRed() {
    var anterior = document.getElementById("chat-error-red");
    if (anterior) { anterior.remove(); }
  }
  function quitarAvisosServicioObsoletos() {
    ["thread-vector-alert", "thread-concurrency-alert", "thread-system-error"].forEach(function (id) {
      var aviso = document.getElementById(id);
      if (aviso) { aviso.remove(); }
    });
  }
  function mostrarErrorGeneral(error) {
    panel.insertBefore(error, formulario);
  }
  function aplicarRespuesta(documento, firmaInicial, ejecucionFinal) {
    var nuevoHistorial = documento.getElementById("chat-historial");
    var nuevoPanel = documento.getElementById("chat-panel");
    if (!nuevoHistorial || !nuevoPanel) { throw new Error("Respuesta HTML incompleta"); }
    if (estadoHttp === 409 && firma(nuevoPanel) !== firmaInicial) {
      quitarPendientes();
      quitarAvisoRed();
      actualizarAvisoContexto(documento);
      nuevoAviso.hidden = true;
      return;
    }
    if (firma(nuevoPanel) !== firmaInicial) { throw new Error("Identidad de conversación distinta"); }
    var errorGeneral = nuevoHistorial.querySelector("#thread-system-error");
    if (estadoHttp === 200 && errorGeneral
        && nuevoHistorial.querySelectorAll("[data-turno-numero]").length === 0) {
      quitarPendientes();
      quitarAvisoRed();
      quitarAvisosServicioObsoletos();
      mostrarErrorGeneral(errorGeneral);
      nuevoAviso.hidden = true;
      return;
    }
    quitarAvisosServicioObsoletos();
    var respuestasPrevias = historial.querySelectorAll("[data-turno-respuesta]").length;
    var nuevaSatisfactoria = estadoHttp === 200
      && nuevoHistorial.querySelectorAll("[data-turno-respuesta]").length > respuestasPrevias
      && nuevoHistorial.querySelector("#thread-system-error, #thread-vector-alert") === null;
    var seguir = estaAbajo();
    var posicion = historial.scrollTop;
    historial.replaceWith(nuevoHistorial);
    historial = nuevoHistorial;
    lista = historial.querySelector("#thread-list");
    if (estadoHttp === 200 && errorGeneral) { mostrarErrorGeneral(errorGeneral); }
    panel.dataset.conversacionId = nuevoPanel.dataset.conversacionId || "";
    panel.dataset.clienteId = nuevoPanel.dataset.clienteId || "";
    // El HTML confirmado trae las citas del turno y las memorias vigentes de la misma sesión.
    var memorias = document.getElementById("panel-memoria");
    var nuevasMemorias = documento.getElementById("panel-memoria");
    if (memorias && nuevasMemorias) {
      nuevasMemorias.hidden = memorias.hidden;
      memorias.replaceWith(nuevasMemorias);
    }
    actualizarFuentes(documento, ejecucionFinal && ejecucionFinal.turno);
    // Otra pestaña pudo añadir un turno mientras se recuperaba el HTML de esta ejecución.
    if (ejecucionFinal && window.WellmartEvidencia && window.WellmartEvidencia.sincronizar) {
      window.WellmartEvidencia.sincronizar(ejecucionFinal.respuesta);
    }

    var nuevaConexion = documento.getElementById("conexion-agente");
    var conexion = document.getElementById("conexion-agente");
    if (conexion && nuevaConexion) {
      conexion.dataset.conexion = nuevaConexion.dataset.conexion;
      var nuevoEstado = documento.getElementById("conexion-estado-texto");
      document.getElementById("conexion-estado-texto").textContent = nuevoEstado.textContent;
      document.getElementById("conectar").disabled = documento.getElementById("conectar").disabled;
      document.getElementById("desconectar").disabled = documento.getElementById("desconectar").disabled;
    }
    var nuevoEstadoHilo = documento.getElementById("thread-status");
    var estadoHilo = document.getElementById("thread-status");
    if (estadoHilo && nuevoEstadoHilo) { estadoHilo.textContent = nuevoEstadoHilo.textContent; }
    if (window.WellmartChatUI) { window.WellmartChatUI.actualizar(); }
    if (seguir) { irAbajo(); }
    else {
      historial.scrollTop = Math.min(posicion, historial.scrollHeight - historial.clientHeight);
      nuevoAviso.hidden = !nuevaSatisfactoria;
    }
    actualizarAvisoContexto(documento);
    var cajaDevuelta = documento.getElementById("customer-query");
    var conservar = estadoHttp === 409 || (cajaDevuelta && cajaDevuelta.value.trim().length > 0)
      || (ejecucionFinal && (ejecucionFinal.estadoFinal === "FALLIDA" || borradorEditado(ejecucionFinal)));
    if (!conservar) { texto.value = ""; dimensionar(); }
    if (estadoHttp !== 409) {
      var envioNuevo = documento.getElementById("envio-id");
      var envioActual = document.getElementById("envio-id");
      if (envioNuevo && envioActual) { envioActual.value = envioNuevo.value; }
      huellaEnvio = null;
    }
  }
  function mostrarErrorRed() {
    quitarAvisoRed();
    var li = crear("li", "thread-item thread-item-status", "");
    li.id = "chat-error-red";
    var alerta = crear("div", "alert alert-error");
    alerta.setAttribute("role", "alert");
    alerta.appendChild(crear("strong", "alert-title", t("chat.error", "No pudimos generar la respuesta")));
    alerta.appendChild(crear("p", "", t("chat.reintento", "Tu mensaje se conservó. Inténtalo de nuevo.")));
    li.appendChild(alerta);
    lista.appendChild(li);
    if (estaAbajo()) { irAbajo(); }
  }

  /* RF-63: el formulario mantiene el POST clásico; este flujo solo usa el contrato aprobado. */
  function vaciar(nodo) {
    while (nodo && nodo.children[0]) { nodo.children[0].remove(); }
  }
  function refrescarIconos() {
    if (window.WellmartChatUI) { window.WellmartChatUI.actualizar(); }
  }
  function anunciarActividad(mensaje) {
    var anuncio = document.getElementById("actividad-anuncio");
    if (anuncio) { anuncio.textContent = mensaje; }
  }
  function cambiarVistaActividad(expandida) {
    var pasos = document.getElementById("actividad-pasos");
    var vista = document.getElementById("actividad-vista");
    if (!pasos || !vista) { return; }
    pasos.hidden = !expandida;
    vista.setAttribute("aria-expanded", String(expandida));
    document.getElementById("actividad-vista-texto").textContent = expandida ? t("actividad.menos", "Ver menos") : t("chat.verActividad", "Ver actividades");
    if (ejecucion) { actualizarResumenActividad(ejecucion); }
  }
  function iniciarActividad(e) {
    var actividad = document.getElementById("actividad");
    actividad.hidden = false;
    actividad.classList.toggle("actividad-sin-canal", false);
    vaciar(document.getElementById("actividad-pasos"));
    document.getElementById("actividad-pasos").hidden = true;
    document.getElementById("actividad-vista").setAttribute("aria-expanded", "false");
    document.getElementById("actividad-vista-texto").textContent = t("chat.verActividad", "Ver actividades");
    document.getElementById("actividad-titulo").textContent = t("actividad.trabajando", "El agente está trabajando…");
    document.getElementById("actividad-nota").hidden = true;
    document.getElementById("actividad-recuperar").hidden = true;
    document.getElementById("actividad-cancelar").disabled = true;
    e.actual = t("actividad.trabajando", "El agente está trabajando…");
    anunciarActividad(e.actual);
  }
  function ocultarActividad() {
    var actividad = document.getElementById("actividad");
    if (actividad) { actividad.hidden = true; }
  }
  function actualizarResumenActividad(e) {
    if (descartarSiObsoleta(e)) { return; }
    var expandida = document.getElementById("actividad-vista").getAttribute("aria-expanded") === "true";
    var actual = null;
    e.actividades.forEach(function (actividad) {
      if (actividad.estado === "RUNNING") { actual = actividad.mensaje; }
    });
    if (!actual && e.actividades.length) { actual = e.actividades[e.actividades.length - 1].mensaje; }
    if (actual) { e.actual = actual; }
    document.getElementById("actividad-titulo").textContent = expandida ? t("chat.actividad", "Actividad del agente")
      : (e.reconectando ? t("actividad.reconexion", "Reconectando…") : e.actual);
    var nota = document.getElementById("actividad-nota");
    var fallida = e.actividades.some(function (actividad) { return actividad.estado === "FAILED"; });
    if (e.reconectando) {
      nota.textContent = t("actividad.continua", "El turno continúa. Se muestran los últimos pasos recibidos. Podrás cancelar cuando vuelva la conexión.");
      nota.hidden = false;
    } else if (e.notaRecuperacion) {
      nota.textContent = e.notaRecuperacion;
      nota.hidden = false;
    } else if (e.notaCancelacion) {
      nota.textContent = e.notaCancelacion;
      nota.hidden = false;
    } else {
      nota.textContent = t("actividad.error", "Una actividad falló. El agente puede continuar con el turno.");
      nota.hidden = !(expandida && fallida);
    }
  }
  function fijarReconexion(e, valor) {
    if (descartarSiObsoleta(e)) { return; }
    e.reconectando = valor;
    if (!valor) {
      e.agotado = false;
      e.notaRecuperacion = "";
      document.getElementById("actividad-recuperar").hidden = true;
    }
    document.getElementById("actividad").classList.toggle("actividad-sin-canal", valor);
    document.getElementById("actividad-cancelar").disabled = valor || e.cancelando || !e.id;
    actualizarResumenActividad(e);
    if (valor) { anunciarActividad(t("actividad.interrumpida", "Conexión interrumpida. Recuperando la actividad del turno.")); }
  }
  function cerrarCanal(e) {
    if (e.canal) { e.canal.abort(); e.canal = null; }
    e.canalActivo = false;
  }
  function esActual(e) {
    return ejecucion === e && e.solicitud === solicitud && firma() === e.firmaInicial;
  }
  function descartarSiObsoleta(e) {
    if (esActual(e)) { return false; }
    if (ejecucion === e && e.solicitud === solicitud) { descartarEjecucion(e); }
    else { cerrarCanal(e); }
    return true;
  }
  function descartarEjecucion(e) {
    cerrarCanal(e);
    if (e.controladorEstado) { e.controladorEstado.abort(); }
    if (e.controladorInicio) { e.controladorInicio.abort(); }
    if (ejecucion !== e) { return; }
    ejecucion = null;
    quitarPendientes();
    ocultarActividad();
    nuevoAviso.hidden = true;
    fijarOcupado(false);
  }
  function terminarEjecucion(e) {
    cerrarCanal(e);
    if (e.controladorEstado) { e.controladorEstado.abort(); }
    if (e.controladorInicio) { e.controladorInicio.abort(); }
    if (ejecucion !== e) { return; }
    ejecucion = null;
    ocultarActividad();
    fijarOcupado(false);
    texto.focus({ preventScroll: true });
  }
  function ofrecerTexto(e, mensaje) {
    // El fallo quedó confirmado. Tanto reintentar en híbrida como elegir texto son envíos nuevos.
    document.getElementById("envio-id").value = nuevoEnvioId();
    huellaEnvio = null;
    quitarAvisoRed();
    quitarAvisosServicioObsoletos();
    var aviso = crear("li", "alert alert-warning");
    aviso.id = "thread-vector-alert";
    aviso.setAttribute("role", "status");
    var contenido = crear("div", "chat-burbuja");
    contenido.appendChild(crear("p", "", mensaje || t("chat.sinVectores", "No pude usar la búsqueda de vectores.")));
    contenido.appendChild(crear("p", "", t("chat.original", "Consulta original: {0}", e.consulta)));
    var buscar = crear("button", "btn btn-secondary", t("buscar.enTexto", "Buscar en texto"));
    buscar.type = "button";
    buscar.addEventListener("click", function () {
      if (ocupado || e.solicitud !== solicitud || firma() !== e.firmaInicial) { return; }
      enviarEjecucion(e);
    });
    contenido.appendChild(buscar);
    aviso.appendChild(contenido);
    lista.appendChild(aviso);
    irAbajo();
  }
  function falloEjecucion(e, datos) {
    if (descartarSiObsoleta(e)) { return; }
    quitarPendientes();
    terminarEjecucion(e);
    nuevoAviso.hidden = true;
    if (datos && datos.motivo === "VECTORES_NO_DISPONIBLES" && e.modo !== "texto") {
      ofrecerTexto(e, datos.mensaje);
      return;
    }
    mostrarErrorRed();
  }
  function urlEjecucion(e, sufijo) {
    return formulario.dataset.ejecucionesUrl + "/" + encodeURIComponent(e.id) + (sufijo || "")
      + "?conversacionId=" + encodeURIComponent(e.conversacionId);
  }
  function mostrarAvisoEjecucion(mensaje) {
    var anterior = document.getElementById("conexion-error");
    var aviso = crear("div", "alert alert-warning");
    aviso.id = "conexion-error";
    aviso.setAttribute("role", "alert");
    aviso.appendChild(crear("p", "", mensaje));
    if (anterior) { anterior.replaceWith(aviso); }
    else { document.getElementById("cabecera-chat").appendChild(aviso); }
  }
  function cerrarConflicto(e, datos) {
    quitarPendientes();
    terminarEjecucion(e);
    var mensaje = datos.mensaje || (datos.error === "turno_en_curso"
      ? t("actividad.ocupado", "Ya hay un turno en curso. Tu borrador se conservó; espera a que termine.")
      : t("actividad.contexto", "El contexto cambió. Tu borrador se conservó; comprueba la conversación activa."));
    mostrarAvisoEjecucion(mensaje);
  }
  function esContextoDesactualizado(datos) {
    return datos && datos.error === "contexto_desactualizado";
  }
  function estadoPertenece(e, datos, permiteSinConversacion) {
    return esActual(e) && datos.executionId === e.id
      && (datos.conversationId === e.conversacionId || (permiteSinConversacion && datos.conversationId === undefined))
      && (datos.envioId === undefined || datos.envioId === e.envioId);
  }
  function textoNormalizado(valor) {
    return (valor || "").replace(/\r\n?/g, "\n").trim();
  }
  function mismoInstante(a, b) {
    // El historial puede persistir solo segundos. Comparar también las fracciones que ambos conservan.
    var formato = /^(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)(?:\.(\d+))?Z$/;
    var izquierda = formato.exec(a);
    var derecha = formato.exec(b);
    if (!izquierda || !derecha || izquierda[1] !== derecha[1]) { return false; }
    var fraccionA = izquierda[2] || "";
    var fraccionB = derecha[2] || "";
    var precision = Math.min(fraccionA.length, fraccionB.length);
    return fraccionA.slice(0, precision) === fraccionB.slice(0, precision);
  }
  function coincideResultado(operador, turno) {
    var resultado = operador.nextElementSibling;
    if (!resultado) { return false; }
    if (turno.estado === "CON_FUENTES") {
      // El resumen de escalamiento tiene su propia copia dentro de la misma tarjeta.
      var copias = resultado.querySelectorAll("[data-copia-respuesta]");
      return resultado.dataset.turnoRespuesta === operador.dataset.turnoNumero && copias.length === 1
        && textoNormalizado(copias[0].value) === textoNormalizado(turno.textoParaCopiar);
    }
    var mensaje = resultado.querySelector("p");
    var esperado = turno.estado === "FALLO_MODELO" ? turno.avisoFalloModelo : turno.mensaje;
    return (turno.estado === "FALLO_MODELO" || turno.estado === "SIN_INFORMACION")
      && mensaje && esperado && textoNormalizado(mensaje.textContent) === textoNormalizado(esperado);
  }
  function respuestaDelTurno(documento, e) {
    var hilo = documento.getElementById("thread-list");
    if (!hilo || textoNormalizado(e.turno.consulta) !== e.consulta) { return null; }
    var coincidencias = Array.prototype.filter.call(hilo.querySelectorAll("[data-turno-numero]"), function (turno) {
      var consulta = turno.querySelector("p");
      var instante = turno.querySelector("time");
      return consulta && instante && textoNormalizado(consulta.textContent) === e.consulta
        && mismoInstante(instante.getAttribute("datetime"), e.turno.instanteIso)
        && coincideResultado(turno, e.turno);
    });
    return coincidencias.length === 1 ? coincidencias[0].nextElementSibling : null;
  }
  function borradorEditado(e) {
    return e.editado || texto.value !== e.borrador;
  }
  function mostrarRecuperacion(e, mensaje) {
    if (descartarSiObsoleta(e)) { return; }
    cerrarCanal(e);
    e.agotado = true;
    e.reconectando = false;
    e.actual = t("actividad.recuperar", "Recuperación necesaria");
    e.notaCancelacion = "";
    e.notaRecuperacion = mensaje || t("actividad.errorRecuperar", "No pudimos recuperar este turno. Reintenta la recuperación sin volver a enviar la pregunta.");
    document.getElementById("actividad").classList.toggle("actividad-sin-canal", true);
    document.getElementById("actividad-recuperar").hidden = false;
    document.getElementById("actividad-cancelar").disabled = true;
    fijarOcupado(true);
    texto.disabled = false;
    actualizarResumenActividad(e);
    anunciarActividad(t("actividad.pausa", "Recuperación pausada. Puedes reintentar sin duplicar el envío."));
  }
  function recuperarEjecucion() {
    var e = ejecucion;
    if (!e || !esActual(e)) { return; }
    e.agotado = false;
    e.notaRecuperacion = "";
    e.reintentos = 0;
    document.getElementById("actividad-recuperar").hidden = true;
    fijarReconexion(e, true);
    consultarEstado(e);
  }
  function recuperarHome(e, estadoFinal) {
    if (!esActual(e)) { return Promise.resolve(); }
    if (!e.turno) {
      if (estadoFinal === "FALLIDA") { falloEjecucion(e); }
      else { mostrarRecuperacion(e); }
      return Promise.resolve();
    }
    return fetch(formulario.action, {
      headers: { "Accept": "text/html" }, credentials: "same-origin"
    }).then(function (respuesta) {
      if (!respuesta.ok) { throw new Error("HTTP " + respuesta.status); }
      return respuesta.text();
    }).then(function (html) {
      if (descartarSiObsoleta(e)) { return; }
      var documento = new DOMParser().parseFromString(html, "text/html");
      e.respuesta = respuestaDelTurno(documento, e);
      if (!e.respuesta) { throw new Error("El HTML no contiene el turno ejecutado"); }
      estadoHttp = 200;
      aplicarRespuesta(documento, e.firmaInicial, e);
      terminarEjecucion(e);
    }).catch(function () {
      if (!esActual(e)) { return; }
      if (estadoFinal === "FALLIDA") { falloEjecucion(e); }
      else { mostrarRecuperacion(e); }
    });
  }
  function finalizarCancelacion(e, datos) {
    if (descartarSiObsoleta(e)) { return; }
    if (e.pregunta && e.pregunta.parentNode) {
      delete e.pregunta.dataset.envioPendiente;
      var estado = crear("li", "thread-item thread-item-status");
      var alerta = crear("div", "alert alert-warning");
      alerta.setAttribute("role", "status");
      var icono = crear("span");
      icono.dataset.icon = "circle-x";
      icono.setAttribute("aria-hidden", "true");
      var detalle = crear("div");
      var textoMarca = datos.marca === "pregunta_cancelada" ? t("chat.cancelada", "Pregunta cancelada") : (datos.marca || t("actividad.cancelado", "Turno cancelado"));
      detalle.append(crear("strong", "alert-title actividad-cancelada", textoMarca),
        crear("p", "", t("chat.conservada", "Tu pregunta se conservó. Puedes escribir una nueva.")));
      alerta.append(icono, detalle);
      estado.appendChild(alerta);
      e.pregunta.after(estado);
    }
    if (!borradorEditado(e)) { texto.value = ""; dimensionar(); }
    // Una cancelación confirmada no tiene búsqueda propia. Conservar solo las citas del historial.
    var fuentesAnteriores = document.getElementById("retrieved-sources");
    if (fuentesAnteriores) { fuentesAnteriores.remove(); }
    if (window.WellmartFuentes) { window.WellmartFuentes.preparar(); }
    document.getElementById("envio-id").value = nuevoEnvioId();
    huellaEnvio = null;
    anunciarActividad(t("actividad.conservada", "Turno cancelado. Tu pregunta se ha conservado."));
    terminarEjecucion(e);
    refrescarIconos();
  }
  function reintentarCanal(e) {
    if (!esActual(e)) { return; }
    if (e.reintentos >= 3) { mostrarRecuperacion(e); return; }
    fijarReconexion(e, true);
    e.reintentos += 1;
    if (e.finalSolicitado) {
      e.consultando = null;
      window.setTimeout(function () { if (esActual(e)) { consultarEstado(e); } }, 0);
    } else {
      abrirCanal(e);
    }
  }
  function consultarEstado(e) {
    if (descartarSiObsoleta(e)) { return Promise.resolve(); }
    if (e.consultando) { return e.consultando; }
    var controlador = new AbortController();
    e.controladorEstado = controlador;
    var consulta = fetch(urlEjecucion(e, ""), {
      headers: { "Accept": "application/json" }, credentials: "same-origin", signal: controlador.signal
    }).then(function (respuesta) {
      if (descartarSiObsoleta(e)) { return null; }
      if (respuesta.status === 403 || respuesta.status === 404) {
        descartarEjecucion(e);
        return null;
      }
      if (respuesta.status === 410) {
        e.finalSolicitado = true;
        if (e.turno) { recuperarHome(e, "RECUPERADA"); }
        else { mostrarRecuperacion(e, t("actividad.expiro", "El canal expiró. Reintenta la recuperación del mismo turno sin volver a enviarlo.")); }
        return null;
      }
      if (respuesta.status !== 200 && respuesta.status !== 202 && respuesta.status !== 409) {
        throw new Error("HTTP " + respuesta.status);
      }
      return respuesta.text().then(function (cuerpo) {
        var datos = JSON.parse(cuerpo);
        if (respuesta.status === 409 || !estadoPertenece(e, datos, respuesta.status === 202 && datos.estado === "RUNNING")) {
          descartarEjecucion(e);
          return null;
        }
        if ((respuesta.status === 202) !== (datos.estado === "RUNNING")) {
          throw new Error("Estado de ejecución incompatible con la respuesta HTTP");
        }
        return datos;
      });
    }).then(function (datos) {
      if (descartarSiObsoleta(e) || !datos) { return; }
      if (esContextoDesactualizado(datos)) { descartarEjecucion(e); return; }
      if (datos.error) { mostrarRecuperacion(e, datos.mensaje); return; }
      if (datos.estado === "RUNNING") {
        e.cancelando = false;
        if (e.finalSolicitado) { reintentarCanal(e); return; }
        fijarReconexion(e, false);
        if (!e.canalActivo) { reintentarCanal(e); }
        return;
      }
      if (datos.estado === "CANCELADA") {
        if (!datos.marca || (datos.consulta && textoNormalizado(datos.consulta) !== e.consulta)) {
          mostrarRecuperacion(e);
          return;
        }
        e.finalSolicitado = true;
        finalizarCancelacion(e, datos);
        return;
      }
      if (datos.estado === "COMPLETADA" || datos.estado === "FALLIDA") {
        e.finalSolicitado = true;
        e.estadoFinal = datos.estado;
        e.turno = datos.turno || null;
        cerrarCanal(e);
        if (datos.estado === "FALLIDA" && !e.turno) {
          falloEjecucion(e, datos);
          return;
        }
        return recuperarHome(e, datos.estado);
      }
      throw new Error("Estado de ejecución desconocido");
    }).catch(function (error) {
      if (!esActual(e) || controlador.signal.aborted) { return; }
      if (error.name !== "AbortError") { reintentarCanal(e); }
    });
    e.consultando = consulta;
    consulta.then(function () { if (e.consultando === consulta) { e.consultando = null; } });
    return consulta;
  }
  function procesarEvento(e, nombre, idSse, cuerpo) {
    if (descartarSiObsoleta(e) || eventosAgente.indexOf(nombre) < 0 || !cuerpo) { return; }
    var datos;
    try { datos = JSON.parse(cuerpo); }
    catch (error) {
      if (window.console) { window.console.warn("Evento de actividad inválido descartado"); }
      return;
    }
    var id = String(idSse || datos.eventId || "");
    if (!id || (datos.eventId && String(datos.eventId) !== id)
        || (datos.eventType && datos.eventType !== nombre)
        || datos.executionId !== e.id || datos.conversationId !== e.conversacionId
        || e.eventos[id]) { return; }
    e.eventos[id] = true;
    e.ultimoEvento = id;
    e.reintentos = 0;
    if (e.reconectando) { fijarReconexion(e, false); }
    if (nombre === "AGENT_ACTIVITY") {
      var estado = estadosActividad[datos.status];
      if (!estado || !datos.activityId || !datos.message) { return; }
      var actividad = null;
      e.actividades.forEach(function (item) {
        if (item.id === datos.activityId) { actividad = item; }
      });
      if (!actividad) {
        var fila = crear("li", "actividad-paso");
        var simbolo = crear("span");
        simbolo.setAttribute("aria-hidden", "true");
        var mensaje = crear("span");
        var accesible = crear("span", "sr-only");
        fila.append(simbolo, mensaje, accesible);
        document.getElementById("actividad-pasos").appendChild(fila);
        actividad = { id: datos.activityId, fila: fila, simbolo: simbolo,
          mensajeNodo: mensaje, accesible: accesible };
        e.actividades.push(actividad);
      }
      actividad.estado = datos.status;
      // El tipo y el estado son estables aunque el canal se reanude en otro idioma.
      var tipo = datos.activityType === "response_generation" ? "drafting" : datos.activityType;
      var fase = datos.status === "PENDING" ? "RUNNING" : datos.status;
      var clave = fase === "CANCELLED" ? "evento.CANCELLED" : "evento." + tipo + "." + fase;
      actividad.mensaje = document.documentElement?.lang === "en" ? t(clave, datos.message) : datos.message;
      actividad.fila.dataset.estado = datos.status;
      var svgAnterior = actividad.simbolo.querySelector("svg");
      if (svgAnterior) { svgAnterior.remove(); }
      actividad.simbolo.dataset.icon = estado[0];
      actividad.mensajeNodo.textContent = actividad.mensaje;
      actividad.accesible.textContent = estado[1];
      anunciarActividad(actividad.mensaje + ". " + estado[1] + ".");
      refrescarIconos();
    } else if (nombre === "AGENT_STARTED") {
      e.actual = t("actividad.trabajando", "El agente está trabajando…");
      anunciarActividad(e.actual);
    } else if (nombre === "RESPONSE_COMPLETED") {
      e.actual = t("actividad.comprobada", "Respuesta comprobada. Preparando el resultado…");
      anunciarActividad(e.actual);
    } else if (nombre !== "AGENT_ACTIVITY") {
      e.finalSolicitado = true;
      cerrarCanal(e);
      consultarEstado(e);
      return;
    }
    actualizarResumenActividad(e);
    if (estaAbajo()) { irAbajo(); }
  }
  function procesarBloque(e, bloque) {
    var nombre = "";
    var id = "";
    var datos = [];
    bloque.split("\n").forEach(function (linea) {
      if (!linea || linea.charAt(0) === ":") { return; }
      var corte = linea.indexOf(":");
      var campo = corte < 0 ? linea : linea.slice(0, corte);
      var valor = corte < 0 ? "" : linea.slice(corte + 1).replace(/^ /, "");
      if (campo === "event") { nombre = valor; }
      else if (campo === "id") { id = valor; }
      else if (campo === "data") { datos.push(valor); }
    });
    procesarEvento(e, nombre, id, datos.join("\n"));
  }
  function abrirCanal(e) {
    if (!esActual(e) || !e.id || e.finalSolicitado) { return; }
    cerrarCanal(e);
    e.canal = new AbortController();
    var controlador = e.canal;
    var cabeceras = { "Accept": "text/event-stream" };
    if (e.ultimoEvento) { cabeceras["Last-Event-ID"] = e.ultimoEvento; }
    e.canalActivo = true;
    fetch(urlEjecucion(e, "/eventos"), {
      headers: cabeceras, credentials: "same-origin", signal: controlador.signal
    }).then(function (respuesta) {
      if (descartarSiObsoleta(e)) { return null; }
      if (respuesta.status === 403 || respuesta.status === 404) {
        descartarEjecucion(e);
        return null;
      }
      if (respuesta.status === 409) {
        // validarCanal devuelve el conflicto de contexto sin cuerpo en SSE.
        descartarEjecucion(e);
        return null;
      }
      if (respuesta.status === 410) {
        cerrarCanal(e);
        consultarEstado(e);
        return null;
      }
      if (!respuesta.ok || !respuesta.body) { throw new Error("Canal SSE no disponible"); }
      var lector = respuesta.body.getReader();
      var decodificador = new TextDecoder();
      var restante = "";
      function leer() {
        return lector.read().then(function (parte) {
          if (controlador.signal.aborted || descartarSiObsoleta(e)) { return; }
          if (parte.done) {
            e.canalActivo = false;
            if (restante.trim()) { procesarBloque(e, restante); }
            if (esActual(e) && !e.finalSolicitado) { consultarEstado(e); }
            return;
          }
          restante += decodificador.decode(parte.value, { stream: true });
          restante = restante.replace(/\r\n/g, "\n").replace(/\r/g, "\n");
          var bloques = restante.split("\n\n");
          restante = bloques.pop();
          for (var i = 0; i < bloques.length && !controlador.signal.aborted; i++) { procesarBloque(e, bloques[i]); }
          if (!controlador.signal.aborted) { return leer(); }
        });
      }
      return leer();
    }).catch(function (error) {
      if (!esActual(e) || controlador.signal.aborted || error.name === "AbortError") { return; }
      e.canalActivo = false;
      fijarReconexion(e, true);
      consultarEstado(e);
    });
  }
  function cancelarTurno() {
    var e = ejecucion;
    if (!e || !esActual(e) || !e.id || e.cancelando || e.reconectando) { return; }
    e.cancelando = true;
    e.notaCancelacion = "";
    document.getElementById("actividad-cancelar").disabled = true;
    anunciarActividad(t("actividad.cancelando", "Solicitando la cancelación del turno."));
    fetch(urlEjecucion(e, "/cancelacion"), {
      method: "POST", body: new FormData(formulario), credentials: "same-origin",
      headers: { "Accept": "application/json", "X-Requested-With": "XMLHttpRequest" }
    }).then(function (respuesta) {
      if (descartarSiObsoleta(e)) { return null; }
      if (respuesta.status === 403 || respuesta.status === 404) {
        descartarEjecucion(e);
        return null;
      }
      if (respuesta.status !== 202 && respuesta.status !== 409) { throw new Error("HTTP " + respuesta.status); }
      return respuesta.text().then(function (cuerpo) {
        return { datos: JSON.parse(cuerpo), conflicto: respuesta.status === 409 };
      });
    }).then(function (resultado) {
      if (descartarSiObsoleta(e) || !resultado) { return; }
      var datos = resultado.datos;
      if (esContextoDesactualizado(datos)) { descartarEjecucion(e); return; }
      if (!estadoPertenece(e, datos, true)) { descartarEjecucion(e); return; }
      if (resultado.conflicto) {
        e.cancelando = false;
        e.notaCancelacion = datos.mensaje || t("actividad.sinConfirmar", "La cancelación no se confirmó. Comprobando el estado real del turno.");
        actualizarResumenActividad(e);
        consultarEstado(e);
        return;
      }
      if (datos.estado !== "CANCELADA" || !datos.marca) { throw new Error("Cancelación no confirmada"); }
      e.finalSolicitado = true;
      finalizarCancelacion(e, datos);
    }).catch(function () {
      if (descartarSiObsoleta(e)) { return; }
      e.cancelando = false;
      e.notaCancelacion = t("actividad.noCancelada", "No pudimos cancelar el turno. Puedes volver a intentarlo.");
      document.getElementById("actividad-cancelar").disabled = false;
      actualizarResumenActividad(e);
    });
  }
  function enviarEjecucion(alternativa) {
    var consulta = alternativa ? alternativa.consulta : texto.value.trim();
    if (ocupado || !consulta || !panel.dataset.conversacionId) { return; }
    var selectorModo = formulario.querySelector("[name=\"modo\"]");
    var modo = alternativa ? "texto" : (selectorModo ? selectorModo.value : "hibrida");
    var huella = consulta + "\n" + modo;
    if (huellaEnvio !== null && huellaEnvio !== huella) {
      document.getElementById("envio-id").value = nuevoEnvioId();
    }
    huellaEnvio = huella;
    var datos = new FormData(formulario);
    if (alternativa) {
      datos.set("consulta", consulta);
      datos.set("modo", modo);
    }
    var e = {
      solicitud: ++solicitud,
      firmaInicial: firma(),
      conversacionId: panel.dataset.conversacionId,
      envioId: document.getElementById("envio-id").value,
      consulta: consulta,
      modo: modo,
      editado: alternativa && borradorEditado(alternativa),
      borrador: texto.value,
      eventos: {}, actividades: [], reintentos: 0, id: null
    };
    ejecucion = e;
    var seguir = estaAbajo();
    var posicion = historial.scrollTop;
    quitarPendientes();
    quitarAvisoRed();
    quitarAvisosServicioObsoletos();
    e.pregunta = mostrarOperador(consulta, e.solicitud);
    iniciarActividad(e);
    if (seguir) { irAbajo(); }
    else { historial.scrollTop = posicion; nuevoAviso.hidden = true; }
    fijarOcupado(true);
    e.controladorInicio = new AbortController();
    estadoHttp = 0;
    fetch(formulario.dataset.ejecucionesUrl, {
      method: "POST", body: datos, credentials: "same-origin", signal: e.controladorInicio.signal,
      headers: { "Accept": "application/json", "X-Requested-With": "XMLHttpRequest" }
    }).then(function (respuesta) {
      return respuesta.text().then(function (cuerpo) { return { respuesta: respuesta, cuerpo: cuerpo }; });
    }).then(function (resultado) {
      if (descartarSiObsoleta(e)) { return; }
      var respuesta = resultado.respuesta;
      var datosRespuesta = JSON.parse(resultado.cuerpo);
      if (respuesta.status === 409) {
        cerrarConflicto(e, datosRespuesta);
        return;
      }
      if (!respuesta.ok || (respuesta.status !== 200 && respuesta.status !== 202)) {
        throw new Error("HTTP " + respuesta.status);
      }
      if (!datosRespuesta.executionId || datosRespuesta.conversationId !== e.conversacionId
          || datosRespuesta.envioId !== e.envioId) {
        throw new Error("Ejecución con contexto distinto");
      }
      e.id = datosRespuesta.executionId;
      if (["COMPLETADA", "FALLIDA", "CANCELADA"].indexOf(datosRespuesta.estado) >= 0) {
        e.finalSolicitado = true;
        consultarEstado(e);
      } else if (datosRespuesta.estado === "RUNNING"
          || (datosRespuesta.repetido === true && datosRespuesta.estado === "EN_CURSO")) {
        document.getElementById("actividad-cancelar").disabled = false;
        abrirCanal(e);
      } else {
        throw new Error("Estado de ejecución desconocido");
      }
    }).catch(function () {
      if (esActual(e)) { falloEjecucion(e); }
    });
  }

  panel.addEventListener("click", function (evento) {
    var vista = evento.target.closest("#actividad-vista");
    if (vista) {
      cambiarVistaActividad(vista.getAttribute("aria-expanded") !== "true");
      return;
    }
    if (evento.target.closest("#actividad-cancelar")) { cancelarTurno(); return; }
    if (evento.target.closest("#actividad-recuperar")) { recuperarEjecucion(); }
  });

  texto.addEventListener("input", function () {
    if (ejecucion) { ejecucion.editado = true; }
    dimensionar();
  });
  document.getElementById("ir-respuesta").addEventListener("click", function () {
    irAbajo();
    historial.focus({ preventScroll: true });
  });
  panel.addEventListener("scroll", function (evento) {
    if (evento.target === historial && estaAbajo()) { nuevoAviso.hidden = true; }
  }, true);
  panel.addEventListener("submit", function (evento) {
    if (ocupado && evento.target.closest(".conexion-form")) { evento.preventDefault(); }
  }, true);
  window.addEventListener("pagehide", function () {
    solicitud += 1;
    if (controlador) { controlador.abort(); }
    if (ejecucion) {
      cerrarCanal(ejecucion);
      if (ejecucion.controladorEstado) { ejecucion.controladorEstado.abort(); }
      if (ejecucion.controladorInicio) { ejecucion.controladorInicio.abort(); }
    }
  });

  formulario.addEventListener("submit", function (evento) {
    evento.preventDefault();
    if (formulario.dataset.ejecucionesUrl) { enviarEjecucion(); return; }
    var consulta = texto.value.trim();
    if (ocupado || !consulta || !panel.dataset.conversacionId) { return; }
    var selectorModo = formulario.querySelector("[name=\"modo\"]");
    var huella = consulta + "\n" + (selectorModo ? selectorModo.value : "hibrida");
    if (huellaEnvio !== null && huellaEnvio !== huella) {
      document.getElementById("envio-id").value = nuevoEnvioId();
    }
    huellaEnvio = huella;
    var datos = new FormData(formulario);
    var id = ++solicitud;
    var firmaInicial = firma();
    var seguir = estaAbajo();
    var posicion = historial.scrollTop;
    quitarPendientes();
    mostrarOperador(consulta, id);
    mostrarEspera(id);
    if (seguir) { irAbajo(); }
    else {
      historial.scrollTop = posicion;
      nuevoAviso.hidden = true;
    }
    fijarOcupado(true);
    controlador = new AbortController();
    estadoHttp = 0;
    fetch(formulario.action, {
      method: "POST",
      body: datos,
      credentials: "same-origin",
      signal: controlador.signal,
      headers: { "X-Requested-With": "XMLHttpRequest" }
    }).then(function (respuesta) {
      estadoHttp = respuesta.status;
      if (!respuesta.ok && respuesta.status !== 409) { throw new Error("HTTP " + respuesta.status); }
      return respuesta.text();
    }).then(function (html) {
      if (id !== solicitud) { return; }
      if (firma() !== firmaInicial) {
        quitarPendientes();
        nuevoAviso.hidden = true;
        fijarOcupado(false);
        return;
      }
      aplicarRespuesta(new DOMParser().parseFromString(html, "text/html"), firmaInicial);
      fijarOcupado(false);
      texto.focus({ preventScroll: true });
    }).catch(function () {
      if (id !== solicitud) { return; }
      quitarPendientes();
      nuevoAviso.hidden = true;
      fijarOcupado(false);
      if (firma() === firmaInicial) { mostrarErrorRed(); }
      texto.focus({ preventScroll: true });
    });
  });
  dimensionar();
}());

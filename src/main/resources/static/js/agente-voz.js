/* Sesión ElevenAgents con fábricas inyectables y Client Tools no bloqueantes. */
(function () {
  "use strict";

  var t = window.WellmartI18n || function (clave, respaldo) { return respaldo; };
  var raiz = document.getElementById("voz-agente");
  if (!raiz) { return; }

  var iniciarBoton = document.getElementById("voz-agente-iniciar");
  var detenerBoton = document.getElementById("voz-agente-detener");
  var estadoNodo = document.getElementById("voz-agente-estado");
  var avisoNodo = document.getElementById("voz-agente-aviso");
  var transcripcionNodo = document.getElementById("voz-agente-transcripcion");
  var opciones = { crearWebSocket: null, reproducirAudio: null };
  var requiereCliente = iniciarBoton.disabled;
  var estadoActual = "desconectado";
  var socket = null;
  var signedUrl = null;
  var dynamicVariables = null;
  var inicioEnCurso = null;
  var secuenciaInicio = 0;
  var audioActivo = null;

  function texto(clave, respaldo) { estadoNodo.textContent = t(clave, respaldo); }

  function detenerAudio() {
    var reproductor = audioActivo;
    audioActivo = null;
    try {
      if (typeof reproductor === "function") { reproductor(); }
      else if (reproductor && typeof reproductor.stop === "function") { reproductor.stop(); }
      else if (reproductor && typeof reproductor.pause === "function") { reproductor.pause(); }
    } catch (_) { /* La interfaz permanece operativa aunque falle el reproductor. */ }
  }

  function borrarCredenciales() {
    signedUrl = null;
    if (dynamicVariables) { delete dynamicVariables.session_token; }
    dynamicVariables = null;
  }

  function desconectarUI(clave, respaldo) {
    estadoActual = "desconectado";
    texto(clave || "voz.agente.desconectado", respaldo || "Agente desconectado");
    iniciarBoton.disabled = requiereCliente;
    iniciarBoton.removeAttribute("aria-busy");
    detenerBoton.hidden = true;
    detenerBoton.disabled = true;
    avisoNodo.hidden = true;
  }

  function conectarUI() {
    estadoActual = "conectado";
    texto("voz.agente.conectado", "Agente conectado");
    iniciarBoton.disabled = true;
    iniciarBoton.removeAttribute("aria-busy");
    detenerBoton.hidden = false;
    detenerBoton.disabled = false;
    avisoNodo.hidden = false;
  }

  function enviar(payload) {
    if (!socket) { return; }
    try { socket.send(JSON.stringify(payload)); } catch (_) { /* Un envío fallido no rompe el chat. */ }
  }

  function ejecutarClientTool(nombre, parametros) {
    var evidencia = window.WellmartEvidencia;
    var metodos = {
      resaltar_fuente: "resaltarFuente",
      mostrar_producto: "mostrarProducto",
      mostrar_alerta_escalamiento: "mostrarAlertaEscalamiento"
    };
    if (!metodos[nombre]) { return { ok: false, error: "unknown_tool" }; }
    if (!evidencia || typeof evidencia[metodos[nombre]] !== "function") {
      return { ok: false, error: "tool_unavailable" };
    }
    try {
      var resultado = evidencia[metodos[nombre]](parametros || {});
      return resultado && typeof resultado === "object" ? resultado : { ok: false, error: "tool_error" };
    } catch (_) {
      return { ok: false, error: "tool_error" };
    }
  }

  function atenderClientTool(mensaje) {
    var llamada = mensaje.client_tool_call || {};
    var nombre = llamada.tool_name || llamada.name;
    var callId = llamada.tool_call_id || llamada.call_id;
    var socketEsperado = socket;
    Promise.resolve().then(function () {
      return ejecutarClientTool(nombre, llamada.parameters || llamada.params || {});
    }).then(function (resultado) {
      if (!socketEsperado || socket !== socketEsperado || socketEsperado.readyState !== 1) { return; }
      enviar({
        type: "client_tool_result",
        tool_call_id: callId,
        result: resultado.error === "unknown_tool" ? "unknown_tool" : JSON.stringify(resultado),
        is_error: !resultado.ok
      });
    });
  }

  function actualizarTranscripcion(valor) {
    if (typeof valor !== "string") { return; }
    transcripcionNodo.textContent = valor;
    transcripcionNodo.hidden = false;
  }

  function atenderMensaje(evento) {
    var mensaje;
    try { mensaje = typeof evento.data === "string" ? JSON.parse(evento.data) : evento.data; }
    catch (_) { return; }
    if (!mensaje || typeof mensaje.type !== "string") { return; }
    if (mensaje.type === "ping") {
      var eventId = mensaje.ping_event && mensaje.ping_event.event_id;
      if (eventId !== undefined) { enviar({ type: "pong", event_id: eventId }); }
      return;
    }
    if (mensaje.type === "conversation_initiation_metadata") {
      estadoActual = "escuchando";
      texto("voz.agente.escuchando", "Escuchando…");
      return;
    }
    if (mensaje.type === "user_transcript") {
      var transcripcion = mensaje.user_transcription_event;
      actualizarTranscripcion(transcripcion ? transcripcion.user_transcript : mensaje.user_transcript);
      return;
    }
    if (mensaje.type === "agent_response") {
      var respuesta = mensaje.agent_response_event;
      estadoActual = "hablando";
      texto("voz.agente.hablando", "Hablando…");
      actualizarTranscripcion(respuesta ? respuesta.agent_response : mensaje.agent_response);
      return;
    }
    if (mensaje.type === "audio") {
      var audio = mensaje.audio_event;
      var base64 = audio ? (audio.audio_base_64 || audio.audio) : (mensaje.audio_base_64 || mensaje.audio);
      if (base64 && typeof opciones.reproducirAudio === "function") {
        Promise.resolve().then(function () { return opciones.reproducirAudio(base64); }).then(function (reproductor) {
          audioActivo = reproductor || null;
        }).catch(function () { audioActivo = null; });
      }
      return;
    }
    if (mensaje.type === "interruption") {
      detenerAudio();
      estadoActual = "escuchando";
      texto("voz.agente.escuchando", "Escuchando…");
      return;
    }
    if (mensaje.type === "client_tool_call") { atenderClientTool(mensaje); }
  }

  function abrirWebSocket() {
    var crear = opciones.crearWebSocket || function (url) { return new window.WebSocket(url); };
    var nuevoSocket = crear(signedUrl);
    socket = nuevoSocket;
    nuevoSocket.onopen = function () {
      if (socket !== nuevoSocket) { return; }
      enviar({
        type: "conversation_initiation_client_data",
        dynamic_variables: dynamicVariables,
        conversation_config_override: { agent: { language: dynamicVariables.locale || "es" } }
      });
      conectarUI();
    };
    nuevoSocket.onmessage = function (evento) {
      if (socket === nuevoSocket) { atenderMensaje(evento); }
    };
    nuevoSocket.onclose = function () {
      if (socket !== nuevoSocket) { return; }
      socket = null;
      borrarCredenciales();
      detenerAudio();
      desconectarUI();
    };
    nuevoSocket.onerror = function () {
      if (socket !== nuevoSocket) { return; }
      socket = null;
      borrarCredenciales();
      detenerAudio();
      desconectarUI("voz.agente.error", "El agente de voz no está disponible en este momento.");
      try { nuevoSocket.close(1000); } catch (_) { /* Cierre defensivo. */ }
    };
  }

  function csrf() {
    var tokenMeta = document.querySelector('meta[name="_csrf"]');
    var cabeceraMeta = document.querySelector('meta[name="_csrf_header"]');
    var campo = document.querySelector('input[name="_csrf"]');
    var token = tokenMeta ? tokenMeta.getAttribute("content") : (campo && campo.value);
    var cabecera = cabeceraMeta ? cabeceraMeta.getAttribute("content") : "X-CSRF-TOKEN";
    return token ? { token: token, cabecera: cabecera || "X-CSRF-TOKEN" } : null;
  }

  function solicitarCliente() {
    requiereCliente = true;
    desconectarUI("voz.agente.requiereCliente", "Identifica primero al cliente antes de iniciar el agente de voz.");
  }

  function falloInicio(respuesta, datos) {
    if (respuesta.status === 409 && datos && datos.error === "cliente_requerido") {
      solicitarCliente();
      return;
    }
    var noConfigurada = respuesta.status === 503 || (datos && datos.error === "voz_no_configurada");
    desconectarUI(noConfigurada ? "voz.agente.noConfigurado" : "voz.agente.error",
      noConfigurada ? "El agente de voz no está configurado para este entorno." : "El agente de voz no está disponible en este momento.");
  }

  function iniciar() {
    if (estadoActual === "conectando" || estadoActual === "conectado" || estadoActual === "escuchando" || estadoActual === "hablando") {
      return inicioEnCurso || Promise.resolve(false);
    }
    if (iniciarBoton.disabled || requiereCliente) {
      solicitarCliente();
      return Promise.resolve(false);
    }
    var intento = ++secuenciaInicio;
    estadoActual = "conectando";
    texto("voz.agente.conectando", "Conectando…");
    iniciarBoton.disabled = true;
    iniciarBoton.setAttribute("aria-busy", "true");
    detenerBoton.hidden = true;
    detenerBoton.disabled = true;
    avisoNodo.hidden = true;
    borrarCredenciales();

    inicioEnCurso = Promise.resolve().then(function () {
      if (intento !== secuenciaInicio) { return null; }
      var headers = { Accept: "application/json", "X-Requested-With": "XMLHttpRequest" };
      var proteccion = csrf();
      if (proteccion) { headers[proteccion.cabecera] = proteccion.token; }
      return window.fetch(raiz.dataset.sesionUrl, {
        method: "POST", credentials: "same-origin", headers: headers
      });
    }).then(async function (respuesta) {
      if (intento !== secuenciaInicio || !respuesta) { return false; }
      var datos = null;
      try { datos = await respuesta.json(); } catch (_) { /* El error HTTP conserva prioridad. */ }
      if (intento !== secuenciaInicio) { return false; }
      if (!respuesta.ok) { falloInicio(respuesta, datos); return false; }
      var urlValida = datos && typeof datos.signedUrl === "string" && /^wss?:\/\//i.test(datos.signedUrl);
      var idiomaValido = datos && (datos.locale === "es" || datos.locale === "en");
      var variablesValidas = datos && datos.dynamicVariables && typeof datos.dynamicVariables === "object" && !Array.isArray(datos.dynamicVariables);
      if (!urlValida || !idiomaValido || !variablesValidas) {
        falloInicio(respuesta, datos);
        return false;
      }
      signedUrl = datos.signedUrl;
      dynamicVariables = Object.assign({}, datos.dynamicVariables, { locale: datos.locale });
      try { abrirWebSocket(); }
      catch (_) {
        socket = null;
        borrarCredenciales();
        desconectarUI("voz.agente.error", "El agente de voz no está disponible en este momento.");
        return false;
      }
      return true;
    }).catch(function () {
      if (intento !== secuenciaInicio) { return false; }
      socket = null;
      borrarCredenciales();
      desconectarUI("voz.agente.error", "El agente de voz no está disponible en este momento.");
      return false;
    }).then(function (resultado) {
      if (intento === secuenciaInicio) { inicioEnCurso = null; }
      return resultado;
    });
    return inicioEnCurso;
  }

  function detener() {
    secuenciaInicio += 1;
    var actual = socket;
    socket = null;
    inicioEnCurso = null;
    borrarCredenciales();
    detenerAudio();
    desconectarUI();
    if (actual) {
      try { actual.close(1000); } catch (_) { /* La sesión local ya quedó limpia. */ }
    }
  }

  if (requiereCliente) { solicitarCliente(); }
  iniciarBoton.addEventListener("click", iniciar);
  detenerBoton.addEventListener("click", detener);
  window.WellmartAgenteVoz = {
    iniciar: iniciar,
    detener: detener,
    estado: function () { return estadoActual; },
    ejecutarClientTool: ejecutarClientTool,
    configurar: function (nuevas) {
      if (nuevas && Object.prototype.hasOwnProperty.call(nuevas, "crearWebSocket")) {
        opciones.crearWebSocket = nuevas.crearWebSocket;
      }
      if (nuevas && Object.prototype.hasOwnProperty.call(nuevas, "reproducirAudio")) {
        opciones.reproducirAudio = nuevas.reproducirAudio;
      }
    }
  };
})();

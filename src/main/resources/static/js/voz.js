/* Agent-Assist: Escuchar → Revisar → Leer, con hooks deterministas para pruebas. */
(function () {
  "use strict";

  var t = window.WellmartI18n || function (clave, respaldo) { return respaldo; };
  var formulario = document.getElementById("query-form");
  if (!formulario) { return; }
  var panelChat = document.getElementById("chat-panel");
  var campo = document.getElementById("customer-query");
  var botonEscuchar = document.getElementById("voz-escuchar");
  var panelEscucha = document.getElementById("voz-escucha-panel");
  var parcialNodo = document.getElementById("voz-escucha-parcial");
  var estadoEscuchaNodo = document.getElementById("voz-escucha-estado");
  var panelRevision = document.getElementById("voz-revisar-panel");
  var barraLectura = document.getElementById("voz-lectura-barra");
  var botonPausar = document.getElementById("voz-leer-pausar");
  var botonDetener = document.getElementById("voz-leer-detener");
  var estadoLecturaNodo = document.getElementById("voz-lectura-estado");
  var progresoNodo = document.getElementById("voz-leer-progreso");
  var tiempoNodo = document.getElementById("voz-leer-tiempo");
  var opciones = {
    crearWebSocket: null, capturarMicrofono: null, crearAudioContext: null, crearAudio: null,
    timeoutCommitMs: 1500, timeoutFinLecturaMs: 1200
  };

  var secuenciaEscucha = 0;
  var estadoEscucha = "desconectada";
  var socketEscucha = null;
  var tokenEscucha = null;
  var captura = null;
  var frecuenciaPCM = 16000;
  var inicioEscucha = null;
  var esperandoCommit = null;
  var timeoutCommit = null;

  var secuenciaSintesis = 0;
  var estadoLectura = "detenida";
  var audio = null;
  var turnoLectura = null;
  var frasesLectura = [];
  var indiceActivo = -1;
  var reproduciendo = false;
  var marcoLectura = null;
  var retornoLectura = null;
  var duracionLecturaMs = 0;
  var temporizadorFinLectura = null;

  function csrf() {
    var tokenMeta = document.querySelector('meta[name="_csrf"]');
    var cabeceraMeta = document.querySelector('meta[name="_csrf_header"]');
    var campoCsrf = document.querySelector('input[name="_csrf"]');
    var token = tokenMeta ? tokenMeta.getAttribute("content") : (campoCsrf && campoCsrf.value);
    var cabecera = cabeceraMeta ? cabeceraMeta.getAttribute("content") : "X-CSRF-TOKEN";
    return token ? { token: token, cabecera: cabecera || "X-CSRF-TOKEN" } : null;
  }

  function cabeceras(json) {
    var headers = { Accept: "application/json", "X-Requested-With": "XMLHttpRequest" };
    if (json) { headers["Content-Type"] = "application/json"; }
    var proteccion = csrf();
    if (proteccion) { headers[proteccion.cabecera] = proteccion.token; }
    return headers;
  }

  function sincronizarBotonEscuchar() {
    botonEscuchar.disabled = estadoEscucha === "inactiva" || Boolean(campo.disabled || !panelChat.dataset.conversacionId);
  }

  function liberarMicrofono(recurso) {
    if (!recurso) { return; }
    if (typeof recurso.getTracks === "function") {
      recurso.getTracks().forEach(function (pista) {
        try { pista.stop(); } catch (_) { /* Continuar con las demás pistas. */ }
      });
    } else if (typeof recurso === "function") { recurso(); }
    else if (typeof recurso.stop === "function") { recurso.stop(); }
  }

  function cerrarContexto(contexto) {
    try {
      if (contexto) { Promise.resolve(contexto.close()).catch(function () {}); }
    } catch (_) { /* El cierre del contexto no debe impedir liberar el micrófono. */ }
  }

  function detenerCaptura() {
    var actual = captura;
    captura = null;
    if (!actual) { return; }
    if (actual.procesador) { actual.procesador.onaudioprocess = null; }
    [actual.fuente, actual.procesador].forEach(function (nodo) {
      try { if (nodo) { nodo.disconnect(); } } catch (_) { /* Ya desconectado. */ }
    });
    cerrarContexto(actual.contexto);
    try { liberarMicrofono(actual.recurso); } catch (_) { /* Recurso ya liberado. */ }
  }

  function enviarAudio(ws, base64, commit) {
    ws.send(JSON.stringify({
      message_type: "input_audio_chunk", audio_base_64: base64, sample_rate: frecuenciaPCM, commit: commit
    }));
  }

  function codificarPCM(muestras) {
    var bytes = "";
    for (var i = 0; i < muestras.length; i++) {
      var valor = muestras[i];
      bytes += String.fromCharCode(valor & 255, (valor >> 8) & 255);
    }
    return window.btoa(bytes);
  }

  function crearProcesadorPCM(frecuencia, enviar) {
    if (!Number.isFinite(frecuencia) || frecuencia <= 0) { throw new Error("invalid_sample_rate"); }
    // Fase en unidades de 1/16000 de muestra de entrada, sin redondear entre bloques.
    var fase = 0;
    var anterior = 0;
    var pcm = new Int16Array(2048); // 128 ms a 16 kHz.
    var cantidad = 0;
    return {
      procesar: function (entrada) {
        if (!entrada.length) { return; }
        while (fase <= (entrada.length - 1) * frecuenciaPCM) {
          var posicion = fase / frecuenciaPCM;
          var indice = Math.floor(posicion);
          var a = indice < 0 ? anterior : entrada[indice];
          var b = entrada[indice + 1] ?? a;
          var valor = Math.max(-1, Math.min(1, a + (b - a) * (posicion - indice)));
          pcm[cantidad++] = Math.round(valor * (valor < 0 ? 32768 : 32767));
          fase += frecuencia;
          if (cantidad === pcm.length) {
            enviar(codificarPCM(pcm));
            cantidad = 0;
          }
        }
        anterior = entrada[entrada.length - 1];
        fase -= entrada.length * frecuenciaPCM;
      },
      vaciar: function () {
        if (cantidad === 0) { return ""; }
        var pendiente = codificarPCM(pcm.subarray(0, cantidad));
        cantidad = 0;
        return pendiente;
      }
    };
  }

  function iniciarAudio(actual, ws) {
    var recurso = actual.recurso;
    if (!recurso || typeof recurso.getTracks !== "function" || !recurso.getTracks().some(function (pista) {
      return (!pista.kind || pista.kind === "audio") && pista.readyState !== "ended" && pista.enabled !== false;
    })) { return; }
    var Contexto = window.AudioContext || window.webkitAudioContext;
    if (!Contexto && !opciones.crearAudioContext) { return; }
    var crear = opciones.crearAudioContext || function (config) { return new Contexto(config); };
    try {
      actual.contexto = crear({ sampleRate: frecuenciaPCM });
      actual.fuente = actual.contexto.createMediaStreamSource(recurso);
    } catch (_) {
      // Algunos navegadores solo admiten la frecuencia nativa al conectar el micrófono.
      cerrarContexto(actual.contexto);
      actual.contexto = null;
      actual.contexto = crear();
      actual.fuente = actual.contexto.createMediaStreamSource(recurso);
    }
    var contexto = actual.contexto;
    actual.procesador = contexto.createScriptProcessor(1024, 1, 1);
    var pcm = crearProcesadorPCM(contexto.sampleRate, function (base64) {
      enviarAudio(ws, base64, false);
    });
    actual.vaciar = pcm.vaciar;
    actual.procesador.onaudioprocess = function (evento) {
      if (captura !== actual || ws !== socketEscucha || ws.readyState !== 1 || esperandoCommit) { return; }
      try { pcm.procesar(evento.inputBuffer.getChannelData(0)); }
      catch (_) { falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta."); }
    };
    actual.fuente.connect(actual.procesador);
    // La salida se deja en silencio para que el operador no oiga su propio micrófono.
    actual.procesador.connect(contexto.destination);
    if (contexto.state === "suspended") { return contexto.resume(); }
  }

  function limpiarCommit() {
    if (timeoutCommit !== null) {
      window.clearTimeout(timeoutCommit);
      timeoutCommit = null;
    }
  }

  function cerrarSocketEscucha() {
    var actual = socketEscucha;
    socketEscucha = null;
    tokenEscucha = null;
    limpiarCommit();
    if (actual) {
      try { actual.close(1000); } catch (_) { /* La sesión local ya quedó cerrada. */ }
    }
  }

  function resolverCommit(valor) {
    var pendiente = esperandoCommit;
    esperandoCommit = null;
    if (pendiente) { pendiente(valor); }
  }

  function completarRevision(texto) {
    if (estadoEscucha === "revision") { return; }
    var contenido = typeof texto === "string" && texto ? texto : parcialNodo.textContent;
    secuenciaEscucha += 1;
    estadoEscucha = "revision";
    detenerCaptura();
    cerrarSocketEscucha();
    campo.value = contenido || "";
    campo.dispatchEvent(new window.Event("input", { bubbles: true }));
    panelEscucha.hidden = true;
    panelRevision.hidden = false;
    sincronizarBotonEscuchar();
    estadoEscuchaNodo.textContent = "";
    campo.focus();
    resolverCommit(true);
  }

  function falloEscucha(clave, respaldo, intento) {
    if (intento !== undefined && intento !== secuenciaEscucha) { return; }
    secuenciaEscucha += 1;
    estadoEscucha = "error";
    detenerCaptura();
    cerrarSocketEscucha();
    resolverCommit(false);
    estadoEscuchaNodo.textContent = t(clave, respaldo);
    sincronizarBotonEscuchar();
    panelEscucha.hidden = false;
  }

  function capturarMicrofono() {
    if (opciones.capturarMicrofono) { return opciones.capturarMicrofono(); }
    if (!window.navigator || !window.navigator.mediaDevices || typeof window.navigator.mediaDevices.getUserMedia !== "function") {
      return Promise.reject(new Error("microphone_unavailable"));
    }
    return window.navigator.mediaDevices.getUserMedia({
      audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true }
    });
  }

  function atenderMensajeEscucha(evento, ws) {
    if (ws !== socketEscucha) { return; }
    var mensaje;
    try { mensaje = typeof evento.data === "string" ? JSON.parse(evento.data) : evento.data; }
    catch (_) { return; }
    if (!mensaje) { return; }
    if (mensaje.message_type === "partial_transcript") {
      parcialNodo.textContent = typeof mensaje.text === "string" ? mensaje.text : "";
      return;
    }
    if (mensaje.message_type === "committed_transcript") {
      completarRevision(typeof mensaje.text === "string" ? mensaje.text : "");
      return;
    }
    if (mensaje.message_type === "error") {
      falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.");
    }
    /* keyterms_update_rejected no interrumpe la captura ni el dictado. */
  }

  function abrirEscucha(datos, intento) {
    tokenEscucha = datos.token;
    var url = "wss://api.elevenlabs.io/v1/speech-to-text/realtime?model_id=" + encodeURIComponent(datos.modelId)
      + "&language_code=" + encodeURIComponent(datos.languageCode)
      + "&commit_strategy=" + encodeURIComponent(datos.commitStrategy)
      + "&audio_format=pcm_16000&token=" + encodeURIComponent(datos.token);
    var crear = opciones.crearWebSocket || function (destino) { return new window.WebSocket(destino); };
    var ws = crear(url);
    socketEscucha = ws;
    ws.onopen = function () {
      if (ws !== socketEscucha || intento !== secuenciaEscucha) { return; }
      if (Array.isArray(datos.keyterms) && datos.keyterms.length > 0) {
        try { ws.send(JSON.stringify({ message_type: "update_keyterms", keyterms: datos.keyterms })); } catch (_) { /* Sigue sin keyterms. */ }
      }
      Promise.resolve().then(capturarMicrofono).then(function (recurso) {
        if (ws !== socketEscucha || intento !== secuenciaEscucha || esperandoCommit) {
          liberarMicrofono(recurso);
          return;
        }
        captura = { recurso: recurso };
        estadoEscucha = "escuchando";
        estadoEscuchaNodo.textContent = t("voz.escuchar.titulo", "Escuchando al cliente");
        return Promise.resolve().then(function () { return iniciarAudio(captura, ws); }).catch(function () {
          if (ws === socketEscucha && intento === secuenciaEscucha && !esperandoCommit) {
            falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.");
          }
        });
      }, function () {
        if (ws === socketEscucha && intento === secuenciaEscucha && !esperandoCommit) {
          falloEscucha("voz.escuchar.sinMicrofono", "No se detectó un micrófono; conecte uno o escriba la consulta.");
        }
      });
    };
    ws.onmessage = function (evento) { atenderMensajeEscucha(evento, ws); };
    ws.onclose = function () {
      if (ws !== socketEscucha) { return; }
      if (esperandoCommit) { completarRevision(parcialNodo.textContent); return; }
      socketEscucha = null;
      tokenEscucha = null;
      detenerCaptura();
      if (estadoEscucha !== "error") {
        estadoEscucha = "desconectada";
        sincronizarBotonEscuchar();
      }
    };
    ws.onerror = function () {
      if (ws === socketEscucha) {
        falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.");
      }
    };
  }

  function iniciarEscucha() {
    if (estadoEscucha === "conectando" || estadoEscucha === "escuchando") {
      return inicioEscucha || Promise.resolve(false);
    }
    var intento = ++secuenciaEscucha;
    estadoEscucha = "conectando";
    panelEscucha.hidden = false;
    panelRevision.hidden = true;
    parcialNodo.textContent = "";
    estadoEscuchaNodo.textContent = t("voz.escuchar.conectando", "Conectando el micrófono…");
    botonEscuchar.disabled = true;
    tokenEscucha = null;

    inicioEscucha = Promise.resolve().then(function () {
      if (intento !== secuenciaEscucha) { return null; }
      return window.fetch(formulario.dataset.scribeTokenUrl, {
        method: "POST", credentials: "same-origin", headers: cabeceras(false)
      });
    }).then(async function (respuesta) {
      if (intento !== secuenciaEscucha || !respuesta) { return false; }
      var datos = null;
      try { datos = await respuesta.json(); } catch (_) { /* Se informa un error recuperable. */ }
      if (intento !== secuenciaEscucha) { return false; }
      var valido = respuesta.ok && datos && typeof datos.token === "string" && datos.token
        && (datos.languageCode === "es" || datos.languageCode === "en")
        && typeof datos.modelId === "string" && datos.modelId
        && typeof datos.commitStrategy === "string" && datos.commitStrategy;
      if (!valido) {
        falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.", intento);
        return false;
      }
      try { abrirEscucha(datos, intento); }
      catch (_) {
        falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.", intento);
        return false;
      }
      return true;
    }).catch(function () {
      if (intento === secuenciaEscucha) {
        falloEscucha("voz.escuchar.error", "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.", intento);
      }
      return false;
    }).then(function (resultado) {
      if (intento === secuenciaEscucha) { inicioEscucha = null; }
      return resultado;
    });
    return inicioEscucha;
  }

  function terminarYRevisar() {
    if (estadoEscucha === "revision") { return Promise.resolve(true); }
    if (!socketEscucha || socketEscucha.readyState !== 1) {
      completarRevision(parcialNodo.textContent);
      return Promise.resolve(true);
    }
    if (esperandoCommit) { return new Promise(function (resolve) { var previo = esperandoCommit; esperandoCommit = function (valor) { previo(valor); resolve(valor); }; }); }
    return new Promise(function (resolve) {
      esperandoCommit = resolve;
      var restante = captura && typeof captura.vaciar === "function" ? captura.vaciar() : "";
      detenerCaptura();
      try { enviarAudio(socketEscucha, restante, true); }
      catch (_) { completarRevision(parcialNodo.textContent); return; }
      limpiarCommit();
      timeoutCommit = window.setTimeout(function () { completarRevision(parcialNodo.textContent); }, opciones.timeoutCommitMs);
    });
  }

  function escribirEnSuLugar() {
    secuenciaEscucha += 1;
    estadoEscucha = "escribiendo";
    inicioEscucha = null;
    detenerCaptura();
    cerrarSocketEscucha();
    resolverCommit(false);
    panelEscucha.hidden = true;
    panelRevision.hidden = true;
    sincronizarBotonEscuchar();
    campo.focus();
  }

  function actualizarKeyterms(lista) {
    if (!Array.isArray(lista) || !socketEscucha || socketEscucha.readyState !== 1) { return false; }
    try {
      socketEscucha.send(JSON.stringify({ message_type: "update_keyterms", keyterms: lista }));
      return true;
    } catch (_) { return false; }
  }

  function textoPausa(valor) {
    var span = botonPausar.querySelector("span");
    var reanudar = valor === "voz.leer.reanudar";
    (span || botonPausar).textContent = t(valor, reanudar ? "Reanudar" : "Pausar");
    var icono = reanudar ? "player-play" : "player-pause";
    if (botonPausar.getAttribute("data-icon") === icono) { return; }
    var svg = botonPausar.querySelector("svg.icon");
    if (svg && svg.remove) { svg.remove(); }
    else if (svg && svg.parentNode) { svg.parentNode.removeChild(svg); }
    botonPausar.setAttribute("data-icon", icono);
    if (window.WellmartChatUI && typeof window.WellmartChatUI.actualizar === "function") {
      window.WellmartChatUI.actualizar();
    }
  }

  function limpiarFraseActiva() {
    if (turnoLectura) {
      turnoLectura.querySelectorAll(".voz-frase-activa").forEach(function (nodo) { nodo.classList.remove("voz-frase-activa"); });
    }
    indiceActivo = -1;
  }

  function sincronizarEvidencia(frase) {
    var evidencia = window.WellmartEvidencia;
    if (!evidencia) { return; }
    if (frase.cita && typeof evidencia.seleccionar === "function") {
      var pestanaEvidencia = document.getElementById("tab-evidencia");
      var pestanaActiva = !pestanaEvidencia || pestanaEvidencia.getAttribute("aria-selected") === "true";
      if (frase.cita.getAttribute("aria-current") === "true" && pestanaActiva) { return; }
      evidencia.seleccionar(frase.cita);
    } else if (frase.esProducto && frase.claveCita && typeof evidencia.mostrarProducto === "function") {
      evidencia.mostrarProducto({ sku: frase.claveCita.replace(/^producto?:/i, "") });
    } else if (frase.claveCita && typeof evidencia.resaltarFuente === "function") {
      evidencia.resaltarFuente({ id: frase.claveCita, extracto: frase.texto || "" });
    }
  }

  function sincronizarTiempo(ms) {
    var encontrado = -1;
    for (var i = 0; i < frasesLectura.length; i += 1) {
      if (ms >= frasesLectura[i].inicioMs) { encontrado = i; }
      if (ms >= frasesLectura[i].inicioMs && ms <= frasesLectura[i].finMs) { encontrado = i; break; }
    }
    if (encontrado < 0 || encontrado === indiceActivo) { return; }
    limpiarFraseActiva();
    indiceActivo = encontrado;
    var frase = frasesLectura[encontrado];
    if (frase.nodo) { frase.nodo.classList.add("voz-frase-activa"); }
    sincronizarEvidencia(frase);
  }

  function buscarCita(turno, frase) {
    if (!frase.claveCita) { return null; }
    var clave = String(frase.claveCita).replace(/#/g, "-").toLowerCase();
    function coincide(cita) {
      if (!cita) { return false; }
      var actual = String(cita.dataset.cite || "").replace(/#/g, "-").toLowerCase();
      if (actual === clave) { return true; }
      return frase.esProducto && actual.replace(/^producto?:/, "") === clave.replace(/^producto?:/, "");
    }
    var vecina = frase.nodo && frase.nodo.nextElementSibling;
    if (vecina && vecina.matches(".cite-inline[data-cite]") && coincide(vecina)) { return vecina; }
    return Array.from(turno.querySelectorAll(".cite-inline[data-cite]")).find(coincide) || null;
  }

  function prepararNodoFrase(nodo, frase) {
    if (!nodo) { return; }
    nodo.dataset.vozInicioMs = String(frase.inicioMs);
    nodo.dataset.vozFraseIndice = String(frase.indice);
    nodo.classList.add("voz-frase-saltable");
    nodo.setAttribute("title", t("voz.leer.irAFrase", "Ir a la frase"));
    nodo.setAttribute("aria-label", t("voz.leer.irAFrase", "Ir a la frase"));
    if (nodo.tagName !== "BUTTON" && nodo.tagName !== "A") {
      nodo.setAttribute("role", "button");
      nodo.tabIndex = 0;
    }
  }

  function vincularFrases(turno, frases) {
    var usados = [];
    frases.forEach(function (frase) {
      var nodo = Array.from(turno.querySelectorAll("span")).find(function (candidato) {
        return !usados.includes(candidato) && !candidato.closest(".cite") && candidato.textContent === (frase.texto || "");
      }) || null;
      if (nodo) { usados.push(nodo); }
      frase.nodo = nodo;
      frase.cita = buscarCita(turno, frase);
      prepararNodoFrase(nodo, frase);
      prepararNodoFrase(frase.cita, frase);
    });
  }

  function formatearTiempo(ms) {
    var segundos = Math.floor(Math.max(0, ms) / 1000);
    var minutos = Math.floor(segundos / 60);
    var horas = Math.floor(minutos / 60);
    var prefijo = horas ? horas + ":" + String(minutos % 60).padStart(2, "0") : String(minutos);
    return prefijo + ":" + String(segundos % 60).padStart(2, "0");
  }

  function actualizarProgreso(actualMs) {
    var ms = Number.isFinite(actualMs) ? Math.max(0, Math.round(actualMs)) : 0;
    if (duracionLecturaMs > 0) { ms = Math.min(ms, duracionLecturaMs); }
    var textoTiempo = formatearTiempo(ms) + " / " + formatearTiempo(duracionLecturaMs);
    if (progresoNodo) {
      var total = String(duracionLecturaMs);
      if (progresoNodo.max !== total) { progresoNodo.max = total; }
      // El último intervalo puede medir menos de 100 ms. Permitir llegar al máximo exacto.
      var paso = estadoLectura === "completada" && duracionLecturaMs % 100 ? "any" : "100";
      if (progresoNodo.step !== paso) { progresoNodo.step = paso; }
      progresoNodo.value = String(ms);
      progresoNodo.disabled = !audio || duracionLecturaMs <= 0;
      var porcentaje = duracionLecturaMs > 0 ? Math.min(100, Math.max(0, (ms / duracionLecturaMs) * 100)) : 0;
      if (progresoNodo.style && typeof progresoNodo.style.setProperty === "function") {
        progresoNodo.style.setProperty("--wm-progreso-voz", porcentaje.toFixed(2) + "%");
      }
      if (progresoNodo.getAttribute("aria-valuetext") !== textoTiempo) {
        progresoNodo.setAttribute("aria-valuetext", textoTiempo);
      }
    }
    if (tiempoNodo && tiempoNodo.textContent !== textoTiempo) { tiempoNodo.textContent = textoTiempo; }
  }

  function actualizarPosicion(ms) {
    actualizarProgreso(ms);
    sincronizarTiempo(ms);
  }

  function limpiarFinLectura() {
    if (temporizadorFinLectura !== null) {
      window.clearTimeout(temporizadorFinLectura);
      temporizadorFinLectura = null;
    }
  }

  function detenerMarco() {
    if (marcoLectura !== null) { window.cancelAnimationFrame(marcoLectura); marcoLectura = null; }
  }

  function programarLectura() {
    if (!reproduciendo || !audio) { return; }
    actualizarPosicion(audio.currentTime * 1000);
    marcoLectura = window.requestAnimationFrame(programarLectura);
  }

  function falloLectura(intento) {
    if (intento !== secuenciaSintesis) { return; }
    liberarLectura();
    estadoLectura = "error";
    estadoLecturaNodo.textContent = t("voz.leer.error", "No se pudo leer la respuesta; intente de nuevo.");
    botonPausar.disabled = true;
    botonDetener.disabled = false;
  }

  function reproducirActual() {
    if (!audio) { return Promise.resolve(false); }
    try {
      var actual = audio;
      return Promise.resolve(actual.play()).then(function () {
        if (audio !== actual) { return false; }
        reproduciendo = true;
        estadoLectura = "leyendo";
        estadoLecturaNodo.textContent = t("voz.leer.leyendo", "Leyendo…");
        botonPausar.disabled = false;
        textoPausa("voz.leer.pausar");
        detenerMarco();
        programarLectura();
        return true;
      }).catch(function () { return false; });
    } catch (_) { return Promise.resolve(false); }
  }

  function prepararAudio(datos, intento, turnoIndice) {
    var turno = document.querySelector('li[data-turno-respuesta="' + String(turnoIndice) + '"]');
    if (!turno) { return false; }
    var src = "data:" + datos.mimeType + ";base64," + datos.audioBase64;
    var crear = opciones.crearAudio || function (fuente) { return new window.Audio(fuente); };
    audio = crear(src);
    turnoLectura = turno;
    frasesLectura = datos.frases.slice().sort(function (a, b) { return a.inicioMs - b.inicioMs; });
    indiceActivo = -1;
    vincularFrases(turno, frasesLectura);
    duracionLecturaMs = Number.isFinite(datos.duracionTotalMs) && datos.duracionTotalMs > 0
      ? datos.duracionTotalMs
      : frasesLectura.reduce(function (maximo, frase) {
        return Number.isFinite(frase.finMs) ? Math.max(maximo, frase.finMs) : maximo;
      }, 0);
    actualizarProgreso(0);
    function actualizarDuracion() {
      if (intento !== secuenciaSintesis || !Number.isFinite(audio.duration) || audio.duration <= 0) { return; }
      duracionLecturaMs = Math.round(audio.duration * 1000);
      actualizarProgreso(estadoLectura === "completada" ? duracionLecturaMs : audio.currentTime * 1000);
    }
    audio.addEventListener("loadedmetadata", actualizarDuracion);
    audio.addEventListener("durationchange", actualizarDuracion);
    audio.addEventListener("timeupdate", function () {
      if (intento === secuenciaSintesis && estadoLectura !== "completada") {
        actualizarPosicion(audio.currentTime * 1000);
      }
    });
    audio.addEventListener("error", function () { falloLectura(intento); });
    audio.addEventListener("ended", function () {
      if (intento !== secuenciaSintesis) { return; }
      var focoEnPausa = document.activeElement === botonPausar;
      reproduciendo = false;
      estadoLectura = "completada";
      detenerMarco();
      limpiarFraseActiva();
      actualizarProgreso(duracionLecturaMs);
      botonPausar.disabled = true;
      textoPausa("voz.leer.pausar");
      estadoLecturaNodo.textContent = t("voz.leer.completado", "Lectura completada");
      limpiarFinLectura();
      temporizadorFinLectura = window.setTimeout(function () {
        if (intento === secuenciaSintesis && estadoLectura === "completada") {
          var activo = document.activeElement;
          var focoSueltoDesdePausa = focoEnPausa && (!activo || activo === document.body);
          detenerLectura(barraLectura.contains(activo) || focoSueltoDesdePausa);
        }
      }, opciones.timeoutFinLecturaMs);
    });
    return true;
  }

  function leerTurno(turnoIndice) {
    detenerLectura(false);
    var intento = ++secuenciaSintesis;
    retornoLectura = document.activeElement && document.activeElement.isConnected ? document.activeElement : null;
    estadoLectura = "cargando";
    barraLectura.hidden = false;
    estadoLecturaNodo.textContent = t("voz.leer.cargando", "Preparando la lectura…");
    botonPausar.disabled = true;
    botonDetener.disabled = false;
    return Promise.resolve().then(function () {
      if (intento !== secuenciaSintesis) { return null; }
      return window.fetch(formulario.dataset.sintetizarUrl, {
        method: "POST", credentials: "same-origin", headers: cabeceras(true),
        body: JSON.stringify({ conversacionId: panelChat.dataset.conversacionId || null, turnoIndice: turnoIndice })
      });
    }).then(async function (respuesta) {
      if (intento !== secuenciaSintesis || !respuesta) { return false; }
      var datos = null;
      try { datos = await respuesta.json(); } catch (_) { /* Error recuperable. */ }
      if (intento !== secuenciaSintesis) { return false; }
      var valido = respuesta.ok && datos && typeof datos.audioBase64 === "string" && datos.audioBase64
        && typeof datos.mimeType === "string" && datos.mimeType && Array.isArray(datos.frases);
      if (!valido || !prepararAudio(datos, intento, turnoIndice)) {
        falloLectura(intento);
        return false;
      }
      return reproducirActual().then(function (iniciado) {
        if (!iniciado && intento === secuenciaSintesis) { falloLectura(intento); }
        return iniciado;
      });
    }).catch(function () {
      falloLectura(intento);
      return false;
    });
  }

  function pausarLectura() {
    if (!audio || !reproduciendo) { return; }
    try { audio.pause(); } catch (_) { /* El estado local igual se detiene. */ }
    mostrarPausa();
  }

  function mostrarPausa() {
    reproduciendo = false;
    estadoLectura = "pausada";
    botonPausar.disabled = false;
    detenerMarco();
    textoPausa("voz.leer.reanudar");
    estadoLecturaNodo.textContent = t("voz.leer.pausada", "Lectura en pausa");
  }

  function reanudarLectura() {
    if (!audio || estadoLectura === "completada") { return Promise.resolve(false); }
    limpiarFinLectura();
    return reproducirActual();
  }

  function liberarLectura() {
    limpiarFinLectura();
    secuenciaSintesis += 1;
    var anterior = audio;
    audio = null;
    reproduciendo = false;
    estadoLectura = "detenida";
    detenerMarco();
    limpiarFraseActiva();
    if (anterior) {
      try { anterior.pause(); anterior.currentTime = 0; } catch (_) { /* Limpieza defensiva. */ }
    }
    frasesLectura = [];
    turnoLectura = null;
    duracionLecturaMs = 0;
    actualizarProgreso(0);
  }

  function detenerLectura(devolverFoco) {
    liberarLectura();
    barraLectura.hidden = true;
    estadoLecturaNodo.textContent = t("voz.leer.estadoInicial", "Cada frase se resalta junto a su prueba mientras se lee.");
    botonPausar.disabled = true;
    textoPausa("voz.leer.pausar");
    if (devolverFoco && retornoLectura && retornoLectura.isConnected) { retornoLectura.focus(); }
    retornoLectura = null;
  }

  function irAFrase(indice) {
    var posicion = frasesLectura.findIndex(function (frase) { return frase.indice === indice; });
    if (!audio || posicion < 0) { return false; }
    return moverLectura(frasesLectura[posicion].inicioMs);
  }

  function moverLectura(destinoMs) {
    if (!audio || !Number.isFinite(destinoMs)) { return false; }
    limpiarFinLectura();
    if (estadoLectura === "completada") { mostrarPausa(); }
    audio.currentTime = destinoMs / 1000;
    actualizarPosicion(destinoMs);
    return true;
  }

  function activarSeek(evento) {
    var nodo = evento.target.closest("[data-voz-inicio-ms]");
    if (!nodo || !turnoLectura || !turnoLectura.contains(nodo)) { return; }
    var indice = Number(nodo.dataset.vozFraseIndice);
    if (evento.type === "keydown" && evento.key !== "Enter" && evento.key !== " ") { return; }
    evento.preventDefault();
    irAFrase(indice);
  }

  function asegurarBotones() {
    (panelChat || document).querySelectorAll("#thread-list [data-turno-respuesta]").forEach(function (turno) {
      var acciones = turno.querySelector(".copilot-actions");
      if (!acciones || acciones.querySelector("[data-voz-leer]")) { return; }
      var boton = document.createElement("button");
      boton.className = "btn btn-secondary";
      boton.type = "button";
      boton.setAttribute("data-voz-leer", "");
      boton.dataset.turnoIndice = turno.dataset.turnoRespuesta;
      boton.setAttribute("data-icon", "volume-2");
      var texto = document.createElement("span");
      texto.textContent = t("voz.leer.iniciar", "Leer la respuesta");
      boton.append(texto);
      acciones.append(boton);
    });
    if (window.WellmartChatUI && typeof window.WellmartChatUI.actualizar === "function") {
      window.WellmartChatUI.actualizar();
    }
  }

  botonEscuchar.addEventListener("click", iniciarEscucha);
  document.getElementById("voz-terminar-revisar").addEventListener("click", terminarYRevisar);
  document.getElementById("voz-escribir-lugar").addEventListener("click", escribirEnSuLugar);
  formulario.addEventListener("submit", function () { panelRevision.hidden = true; });
  if (progresoNodo) {
    var desplazar = function () { moverLectura(Number(progresoNodo.value)); };
    progresoNodo.addEventListener("input", desplazar);
    progresoNodo.addEventListener("change", desplazar);
  }
  botonPausar.addEventListener("click", function () { if (reproduciendo) { pausarLectura(); } else { reanudarLectura(); } });
  botonDetener.addEventListener("click", function () { detenerLectura(true); });
  document.addEventListener("click", function (evento) {
    var boton = evento.target.closest("[data-voz-leer]");
    if (boton) { leerTurno(Number(boton.dataset.turnoIndice)); return; }
    activarSeek(evento);
  }, true);
  document.addEventListener("keydown", activarSeek, true);
  if (panelChat) {
    new MutationObserver(asegurarBotones).observe(panelChat, { childList: true, subtree: true });
  }
  asegurarBotones();
  sincronizarBotonEscuchar();

  window.WellmartVoz = {
    iniciarEscucha: iniciarEscucha,
    terminarYRevisar: terminarYRevisar,
    escribirEnSuLugar: escribirEnSuLugar,
    actualizarKeyterms: actualizarKeyterms,
    leerTurno: leerTurno,
    pausarLectura: pausarLectura,
    reanudarLectura: reanudarLectura,
    detenerLectura: function () { detenerLectura(true); },
    irAFrase: irAFrase,
    estado: function () { return { escucha: estadoEscucha, lectura: estadoLectura, fraseActiva: indiceActivo }; },
    configurar: function (nuevas) {
      if (!nuevas) { return; }
      Object.keys(opciones).forEach(function (clave) {
        if (Object.prototype.hasOwnProperty.call(nuevas, clave)) { opciones[clave] = nuevas[clave]; }
      });
    }
  };
})();

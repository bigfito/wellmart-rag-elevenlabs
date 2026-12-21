/* RF-52/RF-53: conexión del agente. El servidor decide el estado; este script refuerza la
   inhabilitación de la escritura desconectado y evita el doble clic (una llamada por conexión). */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo) => respaldo);

  function fijarEstado(conexion, tieneCliente) {
    var conectado = tieneCliente && conexion === "conectado";
    var texto = document.getElementById("customer-query");
    var enviar = document.getElementById("send-submit");
    var conectar = document.getElementById("conectar");
    var desconectar = document.getElementById("desconectar");
    var etiqueta = document.getElementById("conexion-estado-texto");
    if (texto) {
      texto.disabled = !conectado;
      texto.placeholder = conectado
        ? t("chat.placeholder", "Escribe la consulta del cliente…")
        : tieneCliente ? t("chat.conectarParaEscribir", "Conecta al agente para escribir")
          : t("chat.identificarParaConectar", "Identifica a un cliente para conectar al agente");
    }
    if (enviar) { enviar.disabled = !conectado; }
    if (conectar) { conectar.disabled = conectado || !tieneCliente; }
    if (desconectar) { desconectar.disabled = !conectado; }
    if (etiqueta) { etiqueta.textContent = conectado ? t("chat.conectado", "Agente conectado") : t("chat.desconectado", "Agente desconectado"); }
  }

  function configurar() {
    var panel = document.getElementById("conexion-agente");
    if (!panel) { return; }
    var tieneCliente = panel.dataset.clienteIdentificado === "true";
    fijarEstado(panel.dataset.conexion || "desconectado", tieneCliente);
    var formularios = panel.querySelectorAll("form");
    for (var i = 0; i < formularios.length; i++) {
      formularios[i].addEventListener("submit", function (ev) {
        var boton = ev.currentTarget.querySelector("button[type='submit']");
        if (boton) {
          boton.setAttribute("aria-busy", "true");
          window.setTimeout(function () { boton.disabled = true; }, 0);
        }
      });
    }
  }

  document.addEventListener("DOMContentLoaded", configurar);
})();

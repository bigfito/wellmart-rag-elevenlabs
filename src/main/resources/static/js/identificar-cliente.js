/* Mejora progresiva del formulario RF-57; el servidor conserva la validación completa. */
(function () {
  "use strict";

  var t = window.WellmartI18n || ((clave, respaldo) => respaldo);

  var acciones = document.querySelector(".cliente-acciones");
  if (acciones) {
    function cerrarAlSalir(evento) {
      if (!acciones.contains(evento.target)) { acciones.open = false; }
    }
    document.addEventListener("click", cerrarAlSalir);
    document.addEventListener("focusin", cerrarAlSalir);
    acciones.addEventListener("keydown", function (evento) {
      if (evento.key === "Escape" && acciones.open) {
        acciones.open = false;
        acciones.querySelector("summary").focus();
      }
    });
  }

  var formulario = document.getElementById("client-form");
  if (!formulario) { return; }
  var entrada = document.getElementById("client-query");
  var error = document.getElementById("client-query-error");
  var digitos = function (valor) { return valor.replace(/\D/g, ""); };
  var campos = {
    nombre: {
      etiqueta: t("cliente.nombre", "Nombre del cliente"), ejemplo: t("cliente.ejemplo.nombre", "Ejemplo: Ana Solís"), teclado: "text",
      ayuda: t("cliente.ayuda.nombre", "Escribe el nombre, el apellido o una parte. Respeta los acentos."),
      valido: function (v) { return /\p{L}/u.test(v) && !/[\p{Nd}@]/u.test(v); },
      error: t("validar.nombre", "Escribe un nombre parcial, con letras y acentos, sin dígitos ni @.")
    },
    correo: {
      etiqueta: t("cliente.correo", "Correo electrónico"), ejemplo: t("cliente.ejemplo.correo", "Ejemplo: ana.solis@correo.demo"), teclado: "email",
      ayuda: t("cliente.ayuda.correo", "Escribe el correo completo."),
      valido: function (v) { return /^\S+@\S+\.\S+$/.test(v); },
      error: t("validar.correo", "Escribe un correo completo, por ejemplo, nombre@dominio.com.")
    },
    numero: {
      etiqueta: t("cliente.numero", "Número de cliente"), ejemplo: t("cliente.ejemplo.numero", "Ejemplo: 1"), teclado: "numeric",
      ayuda: t("cliente.ayuda.numero", "Escribe solo el número, sin prefijo."),
      valido: function (v) { return /^\d+$/.test(v) && /[1-9]/.test(v); },
      error: t("validar.numero", "El número de cliente debe ser un entero mayor que cero.")
    },
    telefono: {
      etiqueta: t("cliente.telefono", "Teléfono celular"), ejemplo: t("cliente.ejemplo.telefono", "Ejemplo: +52 55 0001 0001"), teclado: "tel",
      ayuda: t("cliente.ayuda.telefono", "Escribe al menos ocho dígitos. El código del país es opcional."),
      valido: function (v) { return /^\+?[\d\s().-]+$/.test(v) && digitos(v).length >= 8; },
      error: t("validar.telefono", "Escribe un teléfono con al menos ocho dígitos y, opcionalmente, el prefijo internacional con +.")
    },
    folio: {
      etiqueta: t("cliente.folio", "Folio de pedido"), ejemplo: t("cliente.ejemplo.folio", "Ejemplo: WM-0010"), teclado: "text",
      ayuda: t("cliente.ayuda.folio", "Escribe el folio completo. Se identifica al titular del pedido."),
      valido: function (v) { return /^WM-\d+$/i.test(v); },
      error: t("validar.folio", "Escribe un folio con el formato WM- seguido de dígitos.")
    }
  };

  function elegido() {
    var radio = formulario.querySelector("input[name='campo']:checked");
    return radio ? radio.value : "nombre";
  }

  function limpiarError() {
    error.hidden = true;
    error.textContent = "";
    entrada.removeAttribute("aria-invalid");
  }

  function adaptarCampo() {
    var campo = campos[elegido()];
    document.getElementById("client-query-label").textContent = campo.etiqueta;
    document.getElementById("client-query-help").textContent = campo.ayuda;
    entrada.placeholder = campo.ejemplo;
    entrada.inputMode = campo.teclado;
  }

  formulario.querySelectorAll("input[name='campo']").forEach(function (radio) {
    radio.addEventListener("change", function () {
      adaptarCampo();
      limpiarError();
      ["client-resultados", "client-error-anterior"].forEach(function (id) {
        var anterior = document.getElementById(id);
        if (anterior) { anterior.remove(); }
      });
    });
  });
  formulario.addEventListener("submit", function (evento) {
    var campo = campos[elegido()];
    if (campo.valido(entrada.value.trim())) {
      limpiarError();
      return;
    }
    evento.preventDefault();
    error.textContent = campo.error;
    error.hidden = false;
    entrada.setAttribute("aria-invalid", "true");
    entrada.focus();
  });
  adaptarCampo();
}());

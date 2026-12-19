/* Mejora progresiva del formulario RF-57; el servidor conserva la validación completa. */
(function () {
  "use strict";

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
      etiqueta: "Nombre del cliente", ejemplo: "Ejemplo: Ana Solís", teclado: "text",
      ayuda: "Escribe el nombre, el apellido o una parte. Respeta los acentos.",
      valido: function (v) { return /\p{L}/u.test(v) && !/[\p{Nd}@]/u.test(v); },
      error: "Escribe un nombre parcial, con letras y acentos, sin dígitos ni @."
    },
    correo: {
      etiqueta: "Correo electrónico", ejemplo: "Ejemplo: ana.solis@correo.demo", teclado: "email",
      ayuda: "Escribe el correo completo.",
      valido: function (v) { return /^\S+@\S+\.\S+$/.test(v); },
      error: "Escribe un correo completo, por ejemplo, nombre@dominio.com."
    },
    numero: {
      etiqueta: "Número de cliente", ejemplo: "Ejemplo: 1", teclado: "numeric",
      ayuda: "Escribe solo el número, sin prefijo.",
      valido: function (v) { return /^\d+$/.test(v) && /[1-9]/.test(v); },
      error: "El número de cliente debe ser un entero mayor que cero."
    },
    telefono: {
      etiqueta: "Teléfono celular", ejemplo: "Ejemplo: +52 55 0001 0001", teclado: "tel",
      ayuda: "Escribe al menos ocho dígitos. El código del país es opcional.",
      valido: function (v) { return /^\+?[\d\s().-]+$/.test(v) && digitos(v).length >= 8; },
      error: "Escribe un teléfono con al menos ocho dígitos y, opcionalmente, el prefijo internacional con +."
    },
    folio: {
      etiqueta: "Folio de pedido", ejemplo: "Ejemplo: WM-0010", teclado: "text",
      ayuda: "Escribe el folio completo. Se identifica al titular del pedido.",
      valido: function (v) { return /^WM-\d+$/i.test(v); },
      error: "Escribe un folio con el formato WM- seguido de dígitos."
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

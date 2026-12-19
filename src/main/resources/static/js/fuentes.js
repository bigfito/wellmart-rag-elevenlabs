/*
 * Copia la consulta y el tipo escritos al formulario GET de fuentes.
 * El botón es type="submit" y pertenece a ese formulario, así que Enter y Espacio también lo envían.
 * Si este archivo no carga, el botón abre /fuentes con la consulta y el tipo que ya venían en la página,
 * no con lo que el operador acaba de cambiar en la caja.
 */
(function () {
  "use strict";

  var formulario = document.getElementById("form-fuentes");
  if (!formulario) {
    return;
  }

  var consultaEscrita = document.getElementById("customer-query");
  var tipoElegido = document.getElementById("search-mode");
  var consulta = document.getElementById("fuentes-consulta");
  var tipo = document.getElementById("fuentes-tipo");

  formulario.addEventListener("submit", function () {
    if (consultaEscrita && consulta) {
      consulta.value = consultaEscrita.value;
    }
    if (tipoElegido && tipo) {
      tipo.value = tipoElegido.value;
    }
  });
})();

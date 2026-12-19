/* RF-66. Mejoras progresivas para el HTML de /home y los turnos confirmados por RF-63. */
(function () {
  "use strict";
  var observador;

  function elemento(tipo, clase, texto) {
    var el = document.createElement(tipo);
    el.className = clase;
    if (texto) { el.textContent = texto; }
    return el;
  }

  function contexto(seccion, turno) {
    var cabecera = elemento("div", "fuentes-cabecera");
    var titulo = elemento("h2", "", "Fuentes de la consulta");
    titulo.id = "retrieved-sources-title";
    cabecera.append(titulo);
    var total = seccion.querySelectorAll(".fuentes-citada").length;
    if (total) {
      var filtro = elemento("label", "fuentes-filtro");
      var control = elemento("input", "");
      control.type = "checkbox";
      control.setAttribute("role", "switch");
      filtro.append(control, "Solo las citadas (" + total + ")");
      cabecera.append(filtro);
    }
    var bloque = elemento("div", "fuentes-contexto");
    var imagen = elemento("img", "");
    imagen.src = document.getElementById("fuentes-js").dataset.imagen;
    imagen.alt = "";
    var texto = elemento("div", "");
    var hibrida = turno.modalidadEtiqueta === "Híbrida";
    var explicacion = hibrida
      ? "La búsqueda híbrida comparó las palabras y el sentido de tu consulta con políticas y preguntas frecuentes vigentes."
      : turno.modalidadEtiqueta === "Semántica"
        ? "La búsqueda semántica encontró políticas y preguntas frecuentes vigentes con un significado similar al de tu consulta."
        : "La búsqueda por texto encontró políticas y preguntas frecuentes vigentes que coinciden con las palabras de tu consulta.";
    texto.append(elemento("p", "fuentes-rotulo", "Consulta del operador"),
      elemento("p", "fuentes-pregunta", turno.consulta),
      elemento("p", "", explicacion + " Revisa los fragmentos para comprobar qué información se aplica a tu caso."),
      elemento("p", "fuentes-guia", total
        ? "Las fuentes citadas respaldan la respuesta. Las demás aportan contexto."
        : "Estas coincidencias aportan contexto. El agente no citó ninguna en este turno."));
    bloque.append(imagen, texto);
    seccion.prepend(cabecera, bloque);
    var ayuda = elemento("details", "fuentes-metodo");
    ayuda.append(elemento("summary", "", "¿Cómo se ordenan los resultados?"),
      elemento("p", "", "Fuentes vigentes recuperadas por relevancia en dos listas independientes. Cada modalidad usa su propia escala. El puntaje indica relevancia y la marca «Citada» indica respaldo."));
    if (hibrida) {
      ayuda.append(elemento("p", "", "La búsqueda híbrida combina las posiciones por texto y por significado mediante la fusión de rangos recíprocos (RRF)."));
    }
    seccion.append(ayuda);
  }

  function resaltar(extracto, palabras) {
    var partes = extracto.textContent.split(/([\p{L}\p{N}]+)/u);
    var fragmento = document.createDocumentFragment();
    partes.forEach(function (parte) {
      if (palabras.has(parte.toLocaleLowerCase("es"))) {
        fragmento.append(elemento("mark", "", parte));
      } else {
        fragmento.append(parte);
      }
    });
    extracto.replaceChildren(fragmento);
  }

  function pieDeLista(panel, lista, titulo) {
    var pie = elemento("div", "fuentes-pie");
    var rango = elemento("span", "");
    pie.append(rango);
    function flecha(sentido) {
      var boton = elemento("button", "", sentido < 0 ? "⌃" : "⌄");
      boton.type = "button";
      boton.setAttribute("aria-label", (sentido < 0 ? "Subir en " : "Bajar en ") + titulo.toLowerCase());
      boton.addEventListener("click", function () {
        lista.scrollBy({ top: sentido * Math.max(60, lista.clientHeight - 50) });
      });
      pie.append(boton);
      return boton;
    }
    var subir = flecha(-1);
    var bajar = flecha(1);
    panel.append(pie);
    // Si la otra pestaña está oculta, solo se puede restaurar su scroll al volver a verla.
    var posicion = 0;
    var restaurar = false;
    lista.addEventListener("scroll", function () {
      if (!restaurar && lista.clientHeight && !panel.classList.contains("fuentes-filtradas")) {
        posicion = lista.scrollTop;
      }
    });
    function medir() {
      var alto = lista.clientHeight;
      if (restaurar && alto) {
        lista.scrollTop = posicion;
        restaurar = false;
      }
      pie.hidden = !alto || lista.scrollHeight <= alto + 1;
      if (pie.hidden) { return; }
      var y = lista.getBoundingClientRect().top;
      var filas = Array.from(lista.children).filter(function (fila) { return !fila.hidden; });
      var visibles = filas.map(function (fila, indice) {
        var rect = fila.getBoundingClientRect();
        return rect.bottom > y + 28 && rect.top < y + alto - 28 ? indice + 1 : 0;
      }).filter(Boolean);
      var inicio = visibles[0] || 1;
      var fin = visibles.at(-1) || inicio;
      rango.textContent = (inicio === fin ? inicio : inicio + "–" + fin) + " de " + filas.length;
      subir.disabled = lista.scrollTop <= 1;
      bajar.disabled = lista.scrollTop + alto >= lista.scrollHeight - 1;
    }
    lista.addEventListener("scroll", medir);
    lista.medir = medir;
    lista.filtrar = function (solo) {
      if (solo && lista.clientHeight) { posicion = lista.scrollTop; }
      panel.classList.toggle("fuentes-filtradas", solo);
      restaurar = !solo;
      if (solo) { lista.scrollTop = 0; }
    };
    observador.observe(lista);
    return medir;
  }

  function preparar() {
    if (observador) { observador.disconnect(); }
    var seccion = document.getElementById("retrieved-sources");
    if (!seccion || seccion.classList.contains("fuentes-activas")) { return; }
    var palabras = new Set(seccion.querySelector(".fuentes-pregunta").textContent
      .toLocaleLowerCase("es").match(/[\p{L}\p{N}]{4,}/gu) || []);
    seccion.querySelectorAll(".fuentes-extracto").forEach(function (el) { resaltar(el, palabras); });

    var filtro = seccion.querySelector(".fuentes-filtro input");
    var grupo = elemento("div", "fuentes-pestanas");
    grupo.setAttribute("role", "group");
    grupo.setAttribute("aria-label", "Tipo de fuente");
    seccion.querySelector(".fuentes-columnas").before(grupo);
    var paneles = Array.from(seccion.querySelectorAll(".fuentes-panel"));
    observador = new ResizeObserver(function (cambios) {
      cambios.forEach(function (cambio) { cambio.target.medir(); });
    });
    var actualizadores = paneles.map(function (panel, i) {
      var titulo = panel.querySelector("h3").textContent;
      var lista = panel.querySelector("ol");
      var boton = elemento("button", "");
      boton.type = "button";
      panel.id = "fuentes-panel-" + i;
      boton.setAttribute("aria-controls", panel.id);
      grupo.append(boton);
      var medir = lista ? pieDeLista(panel, lista, titulo) : function () {};
      boton.addEventListener("click", function () {
        paneles.forEach(function (otro, n) {
          otro.classList.toggle("fuentes-actual", i === n);
          grupo.children[n].setAttribute("aria-pressed", String(i === n));
        });
        medir();
      });

      return function () {
        var solo = Boolean(filtro && filtro.checked);
        var cantidad = 0;
        if (lista) {
          lista.filtrar(solo);
          Array.from(lista.children).forEach(function (fila) {
            fila.hidden = solo && fila.dataset.citada !== "true";
            if (!fila.hidden) { cantidad++; }
          });
          lista.hidden = cantidad === 0;
          panel.classList.toggle("fuentes-sin-citas", cantidad === 0);
        }
        var unidad = i ? (cantidad === 1 ? " pregunta" : " preguntas") : (cantidad === 1 ? " sección" : " secciones");
        panel.querySelector(".fuentes-cuenta").textContent = cantidad + unidad;
        boton.textContent = titulo + " (" + cantidad + ")";
        medir();
      };
    });
    function actualizar() { actualizadores.forEach(function (fn) { fn(); }); }
    seccion.classList.add("fuentes-activas");
    if (filtro) { filtro.addEventListener("change", actualizar); }
    grupo.children[paneles[0].querySelector("ol") ? 0 : 1].click();
    actualizar();
  }
  window.WellmartFuentes = { contexto: contexto, preparar: preparar };
  document.addEventListener("DOMContentLoaded", preparar);
})();

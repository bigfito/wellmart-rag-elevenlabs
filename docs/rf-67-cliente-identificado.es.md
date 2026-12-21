# RF-67 · Barra compacta de cliente identificado

[English](rf-67-cliente-identificado.md) · **Español (México)**

**Cerrado · Aprobado el 13 de diciembre de 2026 · Ola 7 · Propuesta B**

[Documento base, secciones 6.2 y 7](wellmart-mongodb-rag-v1.docx) · [Matriz de trazabilidad](matriz-trazabilidad.es.md) · [Línea del cliente en v2](../frontend-mockups/v2/home.html)

## Objetivo

Una vez que se identifica al cliente en `/home`, el operador ve su identidad y puede abrir sus pedidos sin perder espacio de conversación. En v2 la identidad ocupa una línea compacta sobre el hilo. En la maqueta, abre **Contacto** para ver el correo y el teléfono.

## Criterios de aceptación

1. La barra muestra «Cliente identificado», número y nombre completo. Los nombres de hasta 100 caracteres, incluso sin espacios, se ajustan en varias líneas sin recortes, puntos suspensivos, superposiciones ni desplazamiento horizontal.
2. «Ver pedidos» abre los pedidos del cliente seleccionado y muestra el total de pedidos. «Contacto» despliega y oculta correo y teléfono, inicialmente ocultos.
3. «Más acciones del cliente» agrupa «Cambiar cliente» y «Quitar cliente». Las acciones conservan las rutas POST, los controles de sesión y la protección CSRF.
4. Los controles funcionan con teclado, con y sin JavaScript. En pantallas estrechas, los botones se acomodan debajo del nombre. Sin cliente seleccionado se conservan la identificación de RF-57 y los criterios horizontales de RF-65.

## Referencia visual

[Escritorio](img/rf-67-escritorio.png) · [Móvil](img/rf-67-movil.png)

## Verificación

Se probaron en Chromium las vistas generadas por el controlador y Thymeleaf con nombres cortos, de 100 caracteres con espacios y de 100 caracteres sin espacios. Las 72 combinaciones cubrieron 12 anchos de 320 a 1440 px, con y sin JavaScript. Se verificaron el nombre completo, la ausencia de desbordamiento, el acceso a los pedidos y la visualización del total, el despliegue del contacto mediante teclado y los dos formularios del menú.

Capturas de la implementación con un nombre de 100 caracteres en [escritorio](img/rf-67-escritorio.png) y [móvil](img/rf-67-movil.png).

El [cierre de 7A](historico/pruebas-7a/progreso/INDICE.es.md) complementa la verificación anterior. Los [casos de prueba](historico/pruebas-7a/CASOS.es.md) B03, B10, C06 y C07 incluyen RF-67 en sus recorridos.

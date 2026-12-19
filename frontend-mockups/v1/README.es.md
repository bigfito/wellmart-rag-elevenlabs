# Wellmart ROC · Catálogo de pantallas estáticas

[English](README.md) · **Español (México)**

Abre el [catálogo](index.html) directamente en el navegador. Sus 23 vistas cubren el inicio de sesión, los estados de la conversación, la actividad del agente, los pedidos, el historial, las preguntas frecuentes, las políticas, los resultados de búsqueda y un error controlado. Para usar el servidor local, ejecuta `npm run dev` desde este directorio.

## Explora una conversación

En la [conversación de Ana Solís](home.html), abre **Contacto**, selecciona una cita, despliega **Cómo se obtuvo la respuesta** y activa **Solo las citadas**. Alterna entre **Historial** y **Memoria** en el panel del cliente. En el celular, usa **Historial y memoria** para abrir el panel.

El pedido [WM-0016](pedido-detalle.html) y los demás ejemplos usan datos sintéticos. Los formularios muestran un aviso de modo estático. No autentican usuarios, guardan memorias, ejecutan búsquedas ni envían solicitudes. Las cinco vistas de RF-63 muestran momentos fijos de un turno.

## Regeneración

Desde la raíz del repositorio, usa Java 25 y el wrapper de Maven.

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```

El exportador de `src/test/java/cloud/bigfito/rag/mockups/` usa MockMvc con servicios aislados, las plantillas Thymeleaf de producción y el corpus sintético de Wellmart. La ruta real `/fuentes` redirige a las preguntas frecuentes. Para el [ejemplo de búsqueda híbrida](fuentes.html), el exportador comprueba esa redirección y renderiza la plantilla de fuentes existente con resultados de ejemplo. Completa la sección de actividad sin abrir un canal de eventos.

La regeneración reemplaza los HTML, el CSS, los recursos y el script del navegador. Para cambiar el resultado, edita las plantillas de origen o los datos de prueba. La plantilla del catálogo y el único adaptador estático se encuentran en `src/test/resources/`. El exportador comprueba los enlaces locales, las anclas, los recursos y los estados principales antes de informar el resultado.

El CSS y los recursos se copian directamente de `src/main/resources/static/`. Se conservan los avisos de licencia de [Source Sans 3](assets/fonts/SourceSans3-OFL.md), [Fraunces](assets/fonts/Fraunces-OFL.txt), [IBM Plex Mono](assets/fonts/IBMPlexMono-OFL.txt) y los [iconos](assets/icons/LICENSE).

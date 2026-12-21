# RF-66 · Fuentes de la consulta

[English](rf-66-fuentes-consulta.md) · **Español (México)**

**Cerrado · Aprobado el 13 de diciembre de 2026 · Ola 7**

[Documento base, secciones 6.2 y 7](wellmart-mongodb-rag-v1.docx) · [Matriz de trazabilidad](matriz-trazabilidad.es.md) · [Maqueta v2](../frontend-mockups/v2/home.html)

## Objetivo

El operador puede comprobar por qué aparece una fuente en la pestaña Evidencia del panel lateral de `/home`, qué relación tiene con su pregunta y si respalda la respuesta del agente. Desde 1024 px el panel queda a la derecha del hilo; por debajo, las fuentes siguen en ese panel. Puede recorrer una colección sin perder la posición en la otra.

## Criterios de aceptación

1. El panel identifica la consulta y explica con lenguaje sencillo cómo se localizaron las fuentes vigentes. La explicación corresponde a la modalidad de búsqueda del turno, ya sea por texto, semántica o híbrida.
2. Las políticas y las preguntas frecuentes tienen encabezados, conteos, desplazamiento y controles de navegación independientes. Las listas respetan el orden de recuperación y pueden tener tamaños distintos. Una colección vacía tiene un aviso propio.
3. La marca «Citada» y el filtro «Solo las citadas» se basan en las citas de la respuesta actual. Las fuentes consultadas sin cita siguen disponibles como contexto. Un turno sin citas no atribuye respaldo a ningún documento.
4. El operador puede identificar los términos relacionados, leer el pasaje completo y consultar su identificador, vigencia, verificación y puntaje. En búsqueda híbrida se muestran las posiciones disponibles por texto y semántica. El puntaje expresa relevancia para la búsqueda.
5. En dispositivos móviles se puede alternar entre las dos colecciones. Se mantiene el acceso mediante teclado y el contenido esencial se puede leer sin JavaScript.
6. El envío con recarga de la página y el envío con actividad en tiempo real muestran la misma información. Al volver a la conversación se usan solo las fuentes disponibles de ese turno. Un nuevo turno sin fuentes retira los resultados anteriores.

La maqueta usa una consulta, posiciones y citas ilustrativas. La aplicación usa los datos del turno, sin alterar el orden de las listas ni la verificación de fuentes. Los turnos de cortesía, capacidades y aclaración que se resuelven localmente omiten la búsqueda documental. Este rediseño es independiente de la evaluación de Atlas.

## Referencia visual

[Escritorio](img/rf-66-escritorio.png) · [Móvil](img/rf-66-movil.png)

## Verificación

En Chromium se realizaron 152 comprobaciones de la vista de fuentes en ocho anchos de 320 a 1440 px, con y sin JavaScript. Se usaron las plantillas de la aplicación y datos de prueba. Se revisaron las tres modalidades, ocho secciones frente a cinco preguntas, una colección vacía, turnos sin citas, detalle, navegación con teclado y recuperación de la posición de desplazamiento al quitar el filtro. Con JavaScript se simuló el canal de eventos y se comprobó que la vista se actualizara al concluir el turno.

La recarga reutiliza la vista del último turno autorizado de la conversación activa si sigue disponible en la sesión o en la ejecución. Si expiró, el historial conserva sus citas. No se repite la búsqueda ni se reconstruyen puntajes a partir de datos incompletos.

Capturas de la implementación con datos de prueba en [escritorio](img/rf-66-escritorio.png) y [móvil](img/rf-66-movil.png).

El [cierre de 7A](historico/pruebas-7a/progreso/INDICE.es.md) complementa la verificación anterior. Los [casos de prueba](historico/pruebas-7a/CASOS.es.md) A04, A05, A08, C07, S03 y S04 incluyen RF-66 en sus recorridos.

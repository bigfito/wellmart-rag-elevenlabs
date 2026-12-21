# Wellmart ROC v1.3.0 · Trazabilidad

[Informe de auditoría](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de remediación](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

El [documento base](../../../wellmart-mongodb-rag-v1.pdf) y la [matriz](../../../matriz-trazabilidad.md) coinciden en **68 RF**. Hay **64 Cerrado + 2 Unido + 2 Aprobado opcional**. Cada enlace lleva a la fila que identifica código, prueba y evidencia. Las páginas corresponden a 0.61. Las columnas de relaciones permiten reconstruir la inversa. Un guion indica conjunto vacío. La ausencia de prueba automática requiere leer la evidencia manual o documental de la fila.

| Requisito | Objeto | Página | Estado | Avance o unión | Depende de | Lo requieren |
|---|---|---:|---|---|---|---|
| [RF-01](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L140) | Consultar al copiloto en lenguaje natural | 23 | Cerrado | Probado | RF-02, RF-03, RF-08, RF-10, RF-25 | RF-03, RF-22, RF-23, RF-24, RF-29, RF-31, RF-50, RF-51 |
| [RF-02](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L141) | Decidir el camino que sigue cada petición | 24 | Cerrado | Probado | RF-03, RF-04, RF-05, RF-07, RF-23, RF-35 | RF-01, RF-03, RF-09, RF-10, RF-20, RF-41, RF-42, RF-43, RF-46, RF-49, RF-50, RF-56, RF-63 |
| [RF-03](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L142) | Recordar la conversación en curso | 25 | Cerrado | Probado | RF-01, RF-02, RF-10, RF-25, RF-28, RF-29, RF-44 | RF-01, RF-02, RF-04, RF-25, RF-28, RF-29, RF-30, RF-33, RF-41, RF-42, RF-44, RF-49, RF-50, RF-52, RF-53, RF-55, RF-63, RF-64 |
| [RF-04](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L143) | Conservar datos útiles del cliente entre sesiones | 26 | Cerrado | Probado | RF-03, RF-34, RF-64 | RF-02, RF-20, RF-25, RF-28, RF-29, RF-33, RF-34, RF-41, RF-42, RF-44, RF-50, RF-53, RF-64 |
| [RF-05](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L144) | Recuperar políticas y FAQs por significado | 27 | Cerrado | Probado | RF-06, RF-34, RF-64 | RF-02, RF-08, RF-23, RF-30, RF-34, RF-43, RF-45, RF-64 |
| [RF-06](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L145) | Cargar políticas y FAQs en la base de conocimiento | 28 | Cerrado | Probado | RF-11, RF-34, RF-64 | RF-05, RF-15, RF-19, RF-27, RF-34, RF-45, RF-47 |
| [RF-07](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L146) | Consultar el estado de un pedido | 29 | Cerrado | Probado | RF-25, RF-28 | RF-02, RF-08, RF-22, RF-25, RF-28, RF-32, RF-35, RF-41, RF-45, RF-46, RF-63, RF-68 |
| [RF-08](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L147) | Responder solo con información respaldada por los datos | 30 | Cerrado | Probado | RF-05, RF-07, RF-10, RF-20, RF-23, RF-41, RF-43 | RF-01, RF-20, RF-35, RF-41, RF-49, RF-51, RF-54, RF-55, RF-56, RF-63, RF-64, RF-66 |
| [RF-09](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L148) | Limitar las acciones que puede ejecutar el agente | 31 | Cerrado | Probado | RF-02, RF-29, RF-30, RF-38 | RF-38, RF-41, RF-54 |
| [RF-10](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L149) | Mostrar qué hizo el agente en cada turno | 32 | Cerrado | Probado | RF-02 | RF-01, RF-03, RF-08, RF-22, RF-28, RF-30, RF-42, RF-50, RF-51, RF-55, RF-63 |
| [RF-11](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L150) | Organizar en carpetas de la aplicación los documentos fuente de FAQs y de políticas | 33 | Cerrado | Probado | — | RF-06, RF-12, RF-14, RF-16 |
| [RF-12](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L151) | Contar con cinco documentos de FAQs, uno por categoría | 34 | Cerrado | Probado | RF-11 | RF-13 |
| [RF-13](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L152) | Dar a cada FAQ una estructura uniforme y una sola intención | 35 | Cerrado | Probado | RF-12 | RF-14, RF-15 |
| [RF-14](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L153) | Mantener la trazabilidad y la vigencia de cada FAQ | 36 | Cerrado | Probado | RF-11, RF-13 | RF-59, RF-60 |
| [RF-15](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L154) | Cargar cada FAQ como un fragmento independiente | 37 | Cerrado | Probado | RF-06, RF-13 | RF-19, RF-23, RF-59 |
| [RF-16](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L155) | Contar con un corpus de políticas propio, separado de las FAQs | 38 | Cerrado | Probado | RF-11 | RF-17, RF-21 |
| [RF-17](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L156) | Dar a cada política una estructura uniforme, dividida en reglas | 39 | Cerrado | Probado | RF-16 | RF-18, RF-19 |
| [RF-18](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L157) | Controlar el ámbito, la vigencia y el estado de cada política | 40 | Cerrado | Probado | RF-17 | RF-43, RF-61, RF-62 |
| [RF-19](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L158) | Cargar cada regla de política como un fragmento trazable | 41 | Cerrado | Probado | RF-06, RF-15, RF-17 | RF-20, RF-23, RF-61, RF-62 |
| [RF-20](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L159) | Gobernar al agente con reglas propias, separadas de las políticas comerciales | 42 | Cerrado | Probado | RF-02, RF-04, RF-08, RF-19, RF-21, RF-28 | RF-08, RF-21, RF-22, RF-41, RF-54, RF-56 |
| [RF-21](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L160) | Escalar las situaciones que el agente no debe resolver solo | 43 | Cerrado | Probado | RF-16, RF-20 | RF-20, RF-33, RF-41, RF-54 |
| [RF-22](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L161) | Usar la zona horaria de la Ciudad de México en toda la aplicación | 44 | Cerrado | Probado | RF-01, RF-07, RF-10, RF-20 | RF-24, RF-43 |
| [RF-23](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L162) | Elegir el tipo de búsqueda sobre políticas y FAQs: texto, semántica o híbrida | 45 | Cerrado | Probado | RF-01, RF-05, RF-15, RF-19 | RF-02, RF-08, RF-27, RF-30, RF-31, RF-34, RF-41, RF-42, RF-43, RF-45, RF-46, RF-51, RF-59, RF-61, RF-64, RF-66 |
| [RF-24](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L163) | Aplicar la guía de imagen corporativa en todas las pantallas | 46 | Cerrado | Probado | RF-01, RF-22 | RF-32, RF-51, RF-57, RF-58, RF-63 |
| [RF-25](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L164) | Identificar al cliente al iniciar una conversación | 47 | Cerrado | Probado | RF-03, RF-04, RF-07, RF-29 | RF-01, RF-03, RF-07, RF-29, RF-30, RF-31, RF-32, RF-52, RF-53, RF-57, RF-68 |
| [RF-26](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L165) | Buscar y consultar directamente las políticas y las FAQs | 48 | Unido | RF-31 | RF-31 | — |
| [RF-27](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L166) | Ejecutar la demostración en el entorno local | 49 | Cerrado | Probado | RF-06, RF-23 | RF-40, RF-42, RF-45, RF-47, RF-64 |
| [RF-28](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L167) | Separar los datos personales de pantalla de las herramientas y la memoria aprobada. El texto libre se conserva (RF-28) | 50 | Cerrado | Probado | RF-03, RF-04, RF-07, RF-10 | RF-03, RF-07, RF-20, RF-44, RF-46, RF-50, RF-52, RF-53, RF-54, RF-55, RF-57, RF-63, RF-64, RF-67, RF-68 |
| [RF-29](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L168) | Iniciar sesión como agente de atención a clientes | 51 | Cerrado | Probado | RF-01, RF-03, RF-04, RF-25, RF-38 | RF-03, RF-09, RF-25, RF-36, RF-37, RF-38, RF-39, RF-44, RF-52 |
| [RF-30](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L169) | Ver y buscar el historial de conversaciones del cliente identificado | 52 | Cerrado | Probado | RF-03, RF-05, RF-10, RF-23, RF-25, RF-34, RF-44 | RF-09, RF-34, RF-44, RF-50, RF-51, RF-53, RF-64 |
| [RF-31](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L170) | Mostrar los resultados de una consulta en una página propia, paginada y ordenable | 53 | Cerrado | Probado | RF-01, RF-23, RF-25 | RF-26, RF-46, RF-49, RF-51, RF-58 |
| [RF-32](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L171) | Ver los pedidos del cliente y el resumen de un pedido | 54 | Cerrado | Probado | RF-07, RF-24, RF-25 | RF-68 |
| [RF-33](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L172) | Eliminar lo que el copiloto guarda de un cliente | 55 | Cerrado | Probado | RF-03, RF-04, RF-21 | RF-50 |
| [RF-34](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L173) | Calcular todos los vectores de la misma forma | 56 | Cerrado | Probado | RF-04, RF-05, RF-06, RF-23, RF-30 | RF-04, RF-05, RF-06, RF-30, RF-45, RF-47, RF-49, RF-50, RF-59, RF-61, RF-64 |
| [RF-35](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L174) | Consultar el catálogo de productos | 57 | Cerrado | Probado | RF-07, RF-08 | RF-02, RF-41 |
| [RF-36](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L175) | Proteger las pantallas y la sesión del operador | 58 | Cerrado | Probado | RF-29 | RF-37, RF-40, RF-58, RF-63 |
| [RF-37](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L176) | Cerrar la sesión | 59 | Cerrado | Probado | RF-29, RF-36 | — |
| [RF-38](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L177) | Dar de alta a los operadores | 60 | Cerrado | Probado | RF-09, RF-29 | RF-09, RF-29, RF-47 |
| [RF-39](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L178) | Limitar los intentos fallidos de acceso | 61 | Cerrado | Probado | RF-29 | RF-40 |
| [RF-40](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L179) | Preparar el acceso para un ambiente que no sea local. Opcional | 62 | Aprobado opcional | Diseñado | RF-27, RF-36, RF-39 | — |
| [RF-41](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L180) | Comprobar con un conjunto de preguntas que el copiloto responde bien | 63 | Cerrado | Probado | RF-02, RF-03, RF-04, RF-07, RF-08, RF-09, RF-20, RF-21, RF-23, RF-35, RF-43 | RF-08, RF-42, RF-48, RF-50, RF-56, RF-64, RF-68 |
| [RF-42](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L181) | Contar con un guion para presentar la demostración | 64 | Cerrado | Probado | RF-02, RF-03, RF-04, RF-10, RF-23, RF-27, RF-41 | — |
| [RF-43](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L182) | Impedir que una fuente no vigente llegue a una respuesta | 65 | Cerrado | Probado | RF-02, RF-05, RF-18, RF-22, RF-23 | RF-08, RF-41, RF-45, RF-59, RF-60, RF-61, RF-62, RF-64 |
| [RF-44](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L183) | Aislar los datos de cada cliente e ignorar lo caducado | 66 | Cerrado | Probado | RF-03, RF-04, RF-28, RF-29, RF-30 | RF-03, RF-30, RF-55, RF-63, RF-64 |
| [RF-45](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L184) | Comprobar la aplicación con pruebas automáticas | 67 | Cerrado | Probado | RF-05, RF-06, RF-07, RF-23, RF-27, RF-34, RF-43 | RF-48, RF-64, RF-68 |
| [RF-46](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L185) | Construir una sola aplicación, con responsabilidades separadas | 68 | Cerrado | Probado | RF-02, RF-07, RF-23, RF-28, RF-31 | RF-49, RF-52 |
| [RF-47](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L186) | Comprobar el entorno con un solo comando | 69 | Cerrado | Probado | RF-06, RF-27, RF-34, RF-38 | — |
| [RF-48](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L187) | Aceptar cada entrega de código con la misma lista de comprobación | 70 | Cerrado | Probado | RF-41, RF-45 | — |
| [RF-49](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L188) | Avisar con claridad cuando un servicio falla | 71 | Cerrado | Probado | RF-02, RF-03, RF-08, RF-31, RF-34, RF-46 | RF-51, RF-52, RF-53, RF-57, RF-59, RF-60, RF-61, RF-62, RF-63, RF-64, RF-68 |
| [RF-50](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L189) | Recuperar del historial de la conversación activa lo que ya salió de la vista del modelo. Opcional | 72 | Unido | RF-55 | RF-01, RF-02, RF-03, RF-04, RF-10, RF-28, RF-30, RF-33, RF-34, RF-41 | RF-55 |
| [RF-51](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L190) | Conversar con el agente de IA como en un chat tradicional | 73 | Cerrado | Probado | RF-01, RF-08, RF-10, RF-23, RF-24, RF-30, RF-31, RF-49, RF-52, RF-53 | RF-52, RF-53, RF-57, RF-63, RF-66 |
| [RF-52](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L191) | Iniciar la interacción al conectar al agente de IA | 74 | Cerrado | Probado | RF-03, RF-25, RF-28, RF-29, RF-46, RF-49, RF-51, RF-54 | RF-51, RF-53, RF-54, RF-55, RF-63 |
| [RF-53](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L192) | Terminar la interacción al desconectar al agente de IA | 75 | Cerrado | Probado | RF-03, RF-04, RF-25, RF-28, RF-30, RF-49, RF-51, RF-52, RF-54 | RF-51, RF-54, RF-57, RF-63 |
| [RF-54](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L193) | Definir la identidad y la personalidad del agente en un documento propio | 76 | Cerrado | Probado | RF-08, RF-09, RF-20, RF-21, RF-28, RF-52, RF-53, RF-55, RF-56 | RF-52, RF-53, RF-56 |
| [RF-55](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L194) | Recordar los mensajes anteriores a partir de los eventos de la conversación | 77 | Cerrado | Probado | RF-03, RF-08, RF-10, RF-28, RF-44, RF-50, RF-52 | RF-54, RF-56 |
| [RF-56](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L195) | Conversar con naturalidad sin perder el respaldo de las respuestas | 78 | Cerrado | Probado | RF-02, RF-08, RF-20, RF-41, RF-54, RF-55 | RF-54, RF-66 |
| [RF-57](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L196) | Elegir el campo por el que se busca al cliente | 79 | Cerrado | Probado | RF-24, RF-25, RF-28, RF-49, RF-51, RF-53 | RF-65, RF-67, RF-68 |
| [RF-58](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L197) | Separar FAQs y Políticas en el menú principal | 80 | Cerrado | Probado | RF-24, RF-31, RF-36, RF-59, RF-61 | RF-59, RF-61 |
| [RF-59](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L198) | Listar, ordenar y buscar todas las FAQs | 81 | Cerrado | Probado | RF-14, RF-15, RF-23, RF-34, RF-43, RF-49, RF-58, RF-60 | RF-58, RF-60 |
| [RF-60](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L199) | Ver el documento completo de una FAQ | 82 | Cerrado | Probado | RF-14, RF-43, RF-49, RF-59, RF-62 | RF-59, RF-62 |
| [RF-61](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L200) | Listar, ordenar y buscar todas las políticas | 83 | Cerrado | Probado | RF-18, RF-19, RF-23, RF-34, RF-43, RF-49, RF-58, RF-62 | RF-58, RF-62 |
| [RF-62](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L201) | Ver el documento completo de una política | 84 | Cerrado | Probado | RF-18, RF-19, RF-43, RF-49, RF-60, RF-61 | RF-60, RF-61 |
| [RF-63](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L202) | Actividad del agente en tiempo real. Opcional | 85 | Cerrado | Probado | RF-02, RF-03, RF-07, RF-08, RF-10, RF-24, RF-28, RF-36, RF-44, RF-49, RF-51, RF-52, RF-53 | — |
| [RF-64](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L203) | Migrar los datos y las búsquedas de MongoDB Community Server a MongoDB Atlas | 86 | Cerrado | Probado | RF-03, RF-04, RF-05, RF-08, RF-23, RF-27, RF-28, RF-30, RF-34, RF-41, RF-43, RF-44, RF-45, RF-49 | RF-04, RF-05, RF-06 |
| [RF-65](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L204) | Alinear en horizontal los criterios de búsqueda para identificar al cliente | 87 | Cerrado | Probado | RF-57 | RF-67 |
| [RF-66](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L205) | Explicar las fuentes de la consulta y explorar las políticas y preguntas frecuentes por separado | 88 | Cerrado | Probado | RF-08, RF-23, RF-51, RF-56 | — |
| [RF-67](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L206) | Mostrar la barra compacta del cliente identificado, propuesta B | 89 | Cerrado | Probado | RF-28, RF-57, RF-65 | — |
| [RF-68](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/matriz-trazabilidad.md#L207) | Migrar PostgreSQL 18 local a Cloud SQL para PostgreSQL 18 en Google Cloud | 90 | Aprobado opcional | Diseñado | RF-07, RF-25, RF-28, RF-32, RF-41, RF-45, RF-49, RF-57 | — |

## Contraste inverso

Las 311 aristas tienen 311 contrapartes. El inventario distingue 200 rutas directas, 207 derivadas y 6 de soporte. El vínculo funcional se obtiene de la unión de código y prueba. RF-38 reúne seis rutas distintas. El recuento técnico MongoDB (9) se mantiene separado.

| Componente histórico | Destino actual | Evidencia |
|---|---|---|
| PropuestaMemoriaController | RF-04 | Aprobación de propuesta |
| Rutas de cierre compatibles | RF-53 | Desconexión del agente |
| HistorialService | RF-30 | Consulta por título |
| ValidacionLocal | RF-64 | Selección de perfil |
| OperadorVistaAdvice | RF-24 y RF-29 | Presentación e identidad del operador |

RF-34 incluye pruebas de Atlas con dobles y la distinción entre índices remotos y vectores locales. RF-65 conserva la [prueba manual](../../../rf-65-criterios-horizontales.md). RF-40 y RF-68 son opcionales. RF-26 se une a RF-31 y RF-50 a RF-55. El [registro de paquetes](DOCUMENTATION_CHANGELOG.md) identifica quién aporta cada familia de evidencias.

## Muestra independiente de la evaluación

Cinco comprobaciones de Q01 confirmadas contra la [política](../../../../knowledge-base/fuentes/policies/pol-devo-001.txt). Se conservan las huellas SHA-256 de muestra. La entrada del juez queda fuera de distribución.

1. `9ccafcdfe49a492c3576ac9b5b5d1444cef3cf47d73423ed38c086c8d8996f32`
2. `097a7eb3df98cc4ff574fb6ebb4fecc988d6eca7a302ea1ee99f0cae5c218841`
3. `e6025c68fbfab0865d2351ac54e874de30312263c1774692aabc774ae762720e`
4. `b7d73c312b469269d46a5b95c32daed22c7e106f53b288b2402f78724b39adfc`
5. `57c774de6107e57368700a1ee61f02d87098de015c14d934cbd71e5316e2e581`

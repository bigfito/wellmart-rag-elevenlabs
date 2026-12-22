# Operar Wellmart ROC con Atlas o en el laboratorio local

**Español (México)** · [English (US)](operacion-y-decisiones.en.md)

El [corte a Atlas](../migration/8H-VERIFICACION.md#resultado-del-corte) estableció el M10 como destino operativo. El [laboratorio v1.0.2](historico/estabilizacion-v1.0.2/README.md) es la referencia previa a la migración. Para preparar un equipo nuevo sigue la [guía técnica](guia-tecnica.md#-puesta-en-marcha). Para consultar parámetros, estados HTTP o eventos de un turno usa los [contratos MVC y SSE](contratos-aplicacion.md).

## Elegir el destino

Inicia la aplicación desde la raíz para que lea el archivo de entorno. Comprueba el perfil efectivo y el destino antes de operar. Las dos bases se llaman `wellmart`. La selección de perfil no sincroniza los datos.

| Ejecución | MongoDB | Servicios de Compose |
|---|---|---|
| Aplicación sin perfil explícito o con `atlas` | M10 por TLS. La [configuración](../docs/guia-tecnica.md#-puesta-en-marcha) compone `MONGODB_ATLAS_URI` con el DNS, el usuario y la contraseña de Atlas. | `postgres` y `fechas`. Atlas genera los vectores con `autoEmbed` |
| Aplicación con `local` | Community mediante `MONGODB_URI`. | `postgres`, `fechas`, `embeddings`, `mongod` y `mongot` |
| [Pruebas y evaluaciones](../src/test/resources/config/application.properties) | Local por omisión. Revisar cualquier selección explícita de perfil. | Según el alcance de la prueba |

El [lanzador](../scripts/iniciar-atlas.ps1) solicita la contraseña si MONGODB_ATLAS_PASSWORD está vacía y la URI conserva el marcador de esa variable. El inicio directo requiere que ya esté disponible. No combines ambos perfiles. Reserva `atlas,seed` o `local,seed` para el alta autorizada con la cuenta correspondiente. Consulta la [guía de configuración](../migration/8G-CONFIGURACION.md#perfiles-de-ejecución). Para volver a operar con Community después de escribir en Atlas, aplica el [procedimiento de reversión](../migration/MIGRATION-TO-ATLAS.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios).

## Perfiles, índices y umbrales

Esta tabla distingue una combinación que el arranque acepta de una combinación con soporte probado. La fuente de los valores efectivos es `application.yml`, `application-atlas.yml` y `application-local.yml`. La fuente del comportamiento de arranque es `ValidacionLocal`, `ValidacionAtlas` y `PerfilesMongoTests`. Esas pruebas no abren MongoDB: solo comprueban que el contexto arranca o se rechaza. No miden recuperación.

La [medición por perfil](guia-tecnica.md#recuperación-por-perfil) confirmó los umbrales. Cada umbral ya medido tiene su propia fuente, en la revisión `4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1`:

| Umbral | Perfil | Fuente que lo acredita |
|---|---|---|
| Historial 0,70 | `atlas` | [Registro de la Subfase B](../migration/SUBFASE-B-PLAN.md) y `application-atlas.yml` |
| Memoria del cliente 0,68 | `atlas` | El mismo registro de la Subfase B y `application-atlas.yml` |
| Semántico e híbrido 0,667 | `atlas` | [Recuperación y relevancia](../migration/OLA-8-AVANCE.md#recuperación-y-relevancia). El mínimo de negocio fue 0,66803 y el máximo ajeno 0,66544 |
| Historial 0,69, memoria 0,66 y copiloto 0,66 | `local` | Mediciones del 11 dic 2026 en `application.yml` |

| Perfil | Búsqueda | Memoria de títulos y cliente | Índices que el modo asegura | Umbral de historial | Umbral de memoria | Umbral semántico e híbrido | Comando |
|---|---|---|---|---|---|---|---|
| `local` | `local` | `local` | `faq_search_index`, `faq_vector_index`, `policy_search_index`, `policy_vector_index`, `session_text_index`, `session_vector_index`, `memory_vector_index` | 0,69 | 0,66 | 0,66 | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"` |
| `atlas`, también el predeterminado | `atlas-auto-embed` | `atlas-auto-embed` | `faq_search_index`, `faq_vector_index` y `policy_search_index`, `policy_vector_index` con definición `autoEmbed` sobre `content`; `session_text_index`, `session_autoembed_index`, `memory_autoembed_index` | 0,70 | 0,68 | 0,667 | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"` o `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=atlas" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"` |

El umbral de texto del copiloto permanece en 0 en ambos perfiles. El modelo local es `voyage-4-nano`. El de Atlas es `voyage-4`.

Las dos órdenes de la tabla escuchan solo en el equipo local, igual que la [guía técnica](guia-tecnica.md#mongodb-community--laboratorio-local) en el arranque con perfil `local`. El perfil predeterminado ya es `atlas`, así que la primera orden de Atlas no repite el perfil y sí fija `--server.address=127.0.0.1`. La segunda lo hace explícito con `-Dspring-boot.run.profiles=atlas`. El [lanzador](../scripts/iniciar-atlas.ps1) no usa el wrapper: arranca el JAR con `SPRING_PROFILES_ACTIVE=atlas` y `SERVER_ADDRESS=127.0.0.1`.

**Soporte probado.** El perfil `local` con ambos modos en `local` es el laboratorio. El perfil `atlas` con ambos modos en `atlas-auto-embed` es la operación descrita en la Subfase B, incluida la retirada B9. En ese modo el script `04` no recrea `session_vector_index` ni `memory_vector_index`. El validador sigue admitiendo `title_embedding` y `memory_embedding` por compatibilidad, y la aplicación no los escribe.

**Aceptado por configuración, sin soporte probado.** Con el perfil `atlas`, `PerfilesMongoTests` deja arrancar `wellmart.memoria.modo-vector=local` y `atlas-auto-embed`. `ValidacionAtlas` no rechaza el valor `local`. Después de B9 la base operativa ya no tiene los índices vectoriales locales, así que esa combinación no recupera títulos ni memorias por vector local. Volver a usarla exige recrear esos índices y rehidratar los vectores, como registra la Subfase B. No es una combinación de operación.

**Rechazado.** El perfil `local` no admite `atlas-auto-embed` ni en la búsqueda ni en la memoria. `local` y `atlas` juntos tampoco arrancan. Si `WELLMART_ATLAS_HOST` está definido, la búsqueda del perfil `atlas` tiene que ser `atlas-auto-embed`.

El script de memoria se aplica aparte del perfil de Spring. En el laboratorio, la [guía técnica](guia-tecnica.md#-crear-las-colecciones-y-probarlas) lo ejecuta con mongosh dentro de Compose y sin `WELLMART_VECTOR_MODE` (el valor efectivo es `local`). En Atlas, `migration/aplicar_subfase_b.ps1` fija `WELLMART_VECTOR_MODE=atlas_autoembed` y no abre una sesión de la aplicación:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\migration\aplicar_subfase_b.ps1 -Base wellmart_prueba
```

La base por omisión del lanzador es `wellmart_prueba`. `wellmart` pide una confirmación explícita. El lanzador no sustituye un script `04` antiguo: comprueba que el archivo de esta copia defina `session_autoembed_index` antes de conectar.

## Antes de una demostración

1. Identifica la copia con `git rev-parse --short HEAD`. Comprueba que `docker context show` apunta al motor previsto. Desde la raíz revisa `docker compose ps -a` y `docker compose config --services`. Evita publicar la configuración expandida porque puede contener credenciales.
2. Distingue una primera instalación de una reanudación. En la segunda conserva los datos, usuarios y secretos locales. El [archivo de Compose](../docker-compose.yml) define el proyecto `rag-mongodb-atlas-11labs`. Una rama o un worktree distinto no aísla sus puertos, bases ni volúmenes.
3. Comprueba el destino de las escrituras en la tabla siguiente. Reserva un entorno independiente y sin actividad concurrente para las pruebas de integración. Si no puedes confirmar el destino, detente antes de ejecutar el comando.
4. Para una instalación ya configurada, levanta los servicios según la [guía técnica](guia-tecnica.md#-cómo-arrancar-la-aplicación). Abre la aplicación con la dirección de escucha limitada al equipo local. Comprueba el acceso y los dos catálogos antes de conectar al agente. El saludo y las consultas al proveedor consumen cuota. Para una demostración sin llamadas nuevas utiliza los [resultados históricos](cierre-rf41.md).

## Qué puede cambiar cada operación

Los scripts de administración no seleccionan el destino mediante el perfil de Spring. RF-47 usa Compose. [RF-33](guia-tecnica.md#-eliminar-los-datos-de-un-cliente) exige elegir local o atlas e identidad restringida. Se probó en Community y Atlas aislados, sin permiso de borrado operativo. Los operadores están en usuario de MongoDB y el acceso comercial en PostgreSQL es de solo lectura sobre 6 vistas SQL. En [8H](../migration/8H-VERIFICACION.md#controles-de-servicio-y-aislamiento) se verificó RF-33 en Atlas solo por recuento y se probó el borrado en una copia aislada. Para la [carga](../knowledge-base/carga/mongosh_runner.py), verifica por separado `CARGA_MONGODB_URI`, `WELLMART_DB` y `CARGA_EMBEDDINGS`. En Atlas este último debe ser `atlas_autoembed`.

| Operación | Datos afectados y precaución | Comprobación |
|---|---|---|
| [RF-47](../scripts/verificar-entorno.ps1) | Preserva los datos de la aplicación. Las pruebas [03](../data-models/mongodb-model/03-prueba-indices.js), [06](../data-models/mongodb-model/06-prueba-memoria.js) y [09](../data-models/mongodb-model/09-prueba-operadores.js) crean y eliminan una base desechable exclusiva, también al comenzar. El resto de los datos queda fuera de ese permiso. | Confirmar en el contenedor el valor efectivo de `WELLMART_PRUEBA_DB` o el valor por omisión `wellmart_prueba`. Debe ser una base reservada sin datos que conservar y distinta de la aplicación. Verificar el resultado de cada etapa y comparar los datos de negocio antes y después en la copia aislada. |
| [Corpus](../knowledge-base/README.md) | La carga reemplaza documentos y elimina los ausentes en `wellmart.faq` y `wellmart.policy`. La comprobación de repetibilidad vuelve a cargar por omisión. | Contrastar los PDF sin MongoDB con `python knowledge-base/verificar_corpus.py`. Para omitir la recarga usar `python knowledge-base/carga/verificar_mongodb.py --skip-repeat`. La prueba de repetibilidad queda sin ejecutar. |
| [Borrado RF-33](../scripts/eliminar-datos-cliente.ps1) | El recuento y la eliminación tienen efectos distintos. Mantener el modo de conteo hasta confirmar cliente, instancia y autorización. | Verificar comprobante, recuentos, índices y cerrojo. Ante código 3 o 4, usar -SoloVerificar sin repetir el borrado. Verificar que las conversaciones de otros clientes y los pedidos no cambien. |
| [Fechas](../data-models/postgresql-model/06-actualizar-fechas.sql) | El servicio `fechas` ajusta las fechas de pedidos. Un cambio concurrente altera una comparación de dos copias. | Comparar el mismo corte de `retail.control_fechas` y ejecutar las [56 reglas](../data-models/postgresql-model/05-verificar-datos.sql) con la cuenta de verificación. |

El aislamiento de RF-47 es una condición operativa. El nombre configurable por sí solo no garantiza que la base esté vacía. Una interrupción puede dejar datos de prueba. Si el destino es dudoso, no repitas la ejecución para intentar limpiarlo.

## Diagnóstico y recuperación

| Síntoma | Qué revisar primero | Cómo confirmar la recuperación |
|---|---|---|
| No se puede iniciar sesión | En Atlas, comprobar DNS, acceso de red, TLS y cuenta de aplicación. En local, comprobar `mongod`. En ambos casos revisar el alta del operador y el mensaje de bloqueo o caducidad. Evitar repetir el alta y los intentos de acceso sin diagnóstico. | El operador autorizado entra en Conversación y puede cerrar la sesión. |
| No aparece el saludo | Configuración del proveedor, disponibilidad y permiso de consumo. No compartir la clave ni el archivo local. | El catálogo funciona por separado. Con autorización, comprobar un único saludo al conectar y al recargar. |
| Falla la búsqueda semántica | En Atlas, revisar los índices `autoEmbed` de FAQ, políticas, historial y memorias. Un fallo de Voyage afecta a la vez al conocimiento, al historial y a la memoria. En Community revisar `embeddings`, `mongot` y los índices. Distinguir indisponibilidad de una lista vacía. | Probar la alternativa de texto y repetir la consulta semántica una vez recuperado el servicio. |
| Fallan clientes o pedidos | Estado de PostgreSQL y permisos sobre las seis vistas. La cuenta del copiloto es de lectura. | Repetir la consulta con un cliente sintético y confirmar que se mantiene el contexto. |
| Se interrumpen los eventos | Consultar la ejecución existente según [RF-63](rf-63-actividad-agente.md). Evitar enviar dos veces el turno. | Recuperar el resultado una vez y comprobar que no hay duplicados. |

El [registro](../src/main/resources/application.yml) se escribe en `target/logs/rag-mongodb-atlas-11labs.log`. La bitácora de auditoría operativa va aparte, en `target/logs/auditoria-operativa.log`. Antes de una limpieza, conserva fuera del repositorio solo las evidencias necesarias, sin datos personales ni credenciales. Para comunicar un fallo usa la revisión, la hora, la etapa, la categoría de error y el resultado de la comprobación. No copies la pregunta del cliente ni el contenido del perfil de depuración.

## Sondas de salud y metadatos (Spring Boot Actuator)

[La configuración](../src/main/resources/application.yml) de Spring Boot Actuator 4.2.1 expone solo `health` e `info`. Con `probes.enabled: true` y `show-details: never`, las rutas de salud admiten `GET` y `HEAD` públicos sin crear sesión HTTP ni revelar detalles internos.

| Ruta | Uso |
|---|---|
| `/actuator/health` | Consultar el estado general de la aplicación. |
| `/actuator/health/liveness` | Comprobar si la aplicación sigue activa. El `HEALTHCHECK` de Docker consulta esta sonda. |
| `/actuator/health/readiness` | Comprobar si la aplicación está lista para recibir tráfico. |
| `/actuator/info` | Consultar los metadatos de compilación que genera `build-info`. Requiere una sesión autenticada. |

Actuator no expone `env`, `beans`, `configprops`, `heapdump`, `mappings`, `loggers` ni `threaddump` por HTTP.

## Bitácora de auditoría operativa

La auditoría es 100 % de servidor y no persiste eventos en MongoDB ni en PostgreSQL. [`logback-spring.xml`](../src/main/resources/logback-spring.xml) escribe el logger `wellmart.auditoria` en la consola y en el archivo rotativo `target/logs/auditoria-operativa.log`. `WELLMART_AUDIT_LOG_FILE` cambia la ruta. Si queda vacía, [`RutaArchivoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/RutaArchivoAuditoria.java) coloca el archivo junto al log principal.

La rotación combina tamaño y día: cada archivo llega a `10MB`, se conservan `14` días y el tope total es `100MB`. Los archivos rotados usan el patrón `auditoria-operativa.log.%d{yyyy-MM-dd}.%i.gz`. El log principal de la aplicación conserva su propia retención de 7 días en `application.yml`.

Cada línea usa `clave=valor`. [`SanitizadorAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/SanitizadorAuditoria.java) conserva una dirección IP solo si es IPv4 o IPv6 sintácticamente válida (`ofuscarIp`) y redacta el resto de valores sensibles. No copies de la bitácora nombres, correos, teléfonos, consultas, respuestas del modelo, tokens ni URL firmadas: esos datos no deben aparecer. El contrato de campos y eventos está en [contratos de la aplicación](contratos-aplicacion.md#auditoría-operativa-sin-pii).

Para detener la aplicación usa la consola o la configuración de ejecución que la inició. En una copia de uso exclusivo ejecuta `docker compose down` desde su raíz, sin borrar volúmenes. Confirma con `docker compose ps -a` y comprueba que se liberó el puerto de la aplicación. Mantén los directorios de datos y el volumen de secretos para la siguiente sesión.

## Decisiones vigentes y alcance de los diagramas

El siguiente registro resume decisiones acreditadas en el repositorio. Las referencias originales conservan el detalle histórico.

| Decisión | Necesidad y alternativa | Consecuencia y fuente |
|---|---|---|
| D1. Pedidos en PostgreSQL | Mostrar cómo el agente decide consultar una herramienta externa para responder. Evitar duplicar en MongoDB los pedidos y el catálogo relacional. | Consultas parametrizadas y rol limitado a vistas. El [modelo de pedidos](../data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.md) explica las once tablas de negocio y la tabla auxiliar. El [detalle](#d1--postgresql-como-herramienta-del-agente) recoge la intención. |
| D2. Recuperación por perfil | Combinar texto y significado con índices por colección. El almacén de vectores genérico de una sola colección no cubre los cuatro campos. | Atlas usa `voyage-4` con `autoEmbed` para conocimiento, títulos y memorias ([Subfase B](../migration/SUBFASE-B-PLAN.md)). El laboratorio usa `voyage-4-nano` en local para todos. Las [consultas de conocimiento](../data-models/mongodb-model/MODELO-DATOS-MONGODB.md) y las de [memoria](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md) tienen filtros y usos distintos. Un cambio de modelo exige revisar índices y umbrales. |
| D3. Separación de datos | Separar las vistas de pantalla de los resultados que reciben las herramientas del modelo. | El texto libre del operador se conserva y puede enviarse al modelo. La regla de [RF-28](matriz-trazabilidad.md) no equivale a anonimización automática del texto. |
| D4. Migraciones independientes | Variar un motor por vez para atribuir los cambios observados. | [RF-64](rf-64-mongodb-atlas.md) mantiene la aplicación y PostgreSQL 18 en local tras la migración a Atlas. |
| D5. RF-68 opcional (14 dic 2026) | Concentrar el proyecto en los servicios de MongoDB. | [RF-68](matriz-trazabilidad.md#rf-68-migración-opcional-a-cloud-sql) queda aprobado como opcional, sin implementación prevista. Se retiraron los recursos de preparación de la ola 9. |
| D6. Orquestación con Spring AI (15 dic 2026) | Incorporar un agente con recuperación a una aplicación Java y Spring Boot sin añadir complejidad que el caso no requiere. La alternativa era LangGraph, solicitado en el reto. | El turno sigue una secuencia fija con un tope opcional de llamadas a herramientas, sin grafo de agentes. El [detalle](#d6--spring-ai-en-lugar-de-langgraph) recoge el motivo y cuándo revisarlo. |
| D7. MongoDB Atlas para la memoria y el conocimiento (15 dic 2026) | Gestionar información semiestructurada, memoria conversacional y conocimiento empresarial con búsqueda textual y vectorial. La opción anterior, Community Server en local, se conserva como laboratorio. | La memoria y el conocimiento comparten plataforma y Atlas genera los vectores. Los pedidos siguen en PostgreSQL (D1). El [detalle](#d7--mongodb-atlas-para-la-memoria-y-el-conocimiento) recoge el motivo. |

El [diagrama de arquitectura](wellmart-roc-architecture.html) representa un turno que consulta al modelo. El saludo, los turnos resueltos en local y el canal de actividad tienen recorridos diferentes. En los diagramas de datos, los campos y las relaciones dibujados son una selección. Para los validadores y restricciones completos consulta los scripts enlazados en cada modelo.

### D1 · PostgreSQL como herramienta del agente

Decisión vigente. El responsable del proyecto confirmó la intención el 15 de diciembre de 2026.

- **Intención.** La base relacional de pedidos y del catálogo de productos da una pequeña noción de cómo trabaja un agente. A partir de la consulta del cliente, el modelo razona y determina si necesita una herramienta externa para responder. PostgreSQL es esa herramienta adicional, que le ayuda a entregar la mejor respuesta a quien lo consulta.
- **Uso en el código.** El [servicio del copiloto](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) ofrece al modelo las cuatro herramientas de pedidos y productos en la llamada del turno. La [configuración](../src/main/java/cloud/bigfito/rag/config/copiloto/CopilotoAiConfig.java) no fuerza su uso, así que el modelo decide si las pide. La aplicación ejecuta entonces una consulta fija y parametrizada con el rol de solo lectura, y devuelve el resultado al modelo.
- **Alcance.** Es una muestra acotada: una fuente externa de solo lectura sin tope de llamadas por defecto. El modelo decide cuándo consultar. La aplicación decide qué herramientas existen, qué SQL se ejecuta y a qué cliente pertenece el pedido.

### D6 · Spring AI en lugar de LangGraph

Decisión vigente. El responsable del proyecto confirmó el motivo el 15 de diciembre de 2026.

- **Contexto.** Wellmart ROC incorpora capacidades de Agentic RAG a una arquitectura empresarial basada en Java y Spring Boot. El reto pedía orquestar el agente con LangGraph.
- **Alternativa.** LangGraph ofrece orquestación avanzada, persistencia de estados y coordinación de varios agentes. El proyecto no requería inicialmente ese nivel de sofisticación.
- **Motivo.** Spring AI no se eligió por ser superior a LangGraph. Ofrecía un mejor equilibrio entre capacidades funcionales, integración tecnológica, simplicidad arquitectónica y mantenibilidad para este caso de uso.
- **Uso en el código.** Spring AI 2.1.1 aporta el [cliente del modelo y el ciclo de herramientas](../src/main/java/cloud/bigfito/rag/config/copiloto/CopilotoAiConfig.java), con un tope por turno solo si `wellmart.copiloto.maximo-herramientas` es positivo. Con sus anotaciones se declaran las cuatro herramientas de [pedidos](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java) y [productos](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/ProductoHerramientas.java), que leen PostgreSQL. Su módulo de sesiones gestiona la memoria de la conversación, que se guarda en MongoDB con un [repositorio propio](../src/main/java/cloud/bigfito/rag/repository/memoria/MongoSessionRepository.java). La recuperación de conocimiento, historial y memorias del cliente usa las agregaciones propias de D2. El almacén de vectores de Spring AI está desactivado.
- **Consecuencias.** El [servicio del copiloto](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) ejecuta los pasos del turno en un orden fijo. No hay un grafo declarado, varios agentes ni ramas con estado propio. El estado entre turnos se conserva en MongoDB.
- **Revisión.** La decisión se revisaría si el caso llegara a necesitar la coordinación de varios agentes o la persistencia de estados que ofrece LangGraph.

### D7 · MongoDB Atlas para la memoria y el conocimiento

Decisión vigente. El responsable del proyecto confirmó el motivo el 15 de diciembre de 2026. Las autorizaciones del destino constan en [RF-64](rf-64-mongodb-atlas.md#destino-confirmado).

- **Contexto.** El sistema Agentic RAG gestiona información semiestructurada, memoria conversacional y conocimiento empresarial. Necesita una plataforma de persistencia documental y de recuperación de conocimiento.
- **Motivo.** La decisión responde a la necesidad de combinar flexibilidad documental, persistencia de contexto y recuperación semántica dentro de una arquitectura coherente y mantenible. El modelo documental almacena conversaciones, mensajes, preferencias de clientes, FAQ y políticas sin imponer un esquema relacional rígido. Atlas incorpora búsqueda textual y vectorial, que permiten recuperar por palabras clave y por similitud semántica.
- **Alternativa.** Antes del corte, la aplicación usaba MongoDB Community Server con su motor de búsqueda en local. Ese entorno se conserva como laboratorio. Ofrece las mismas modalidades de búsqueda, pero exige mantener en local el motor de búsqueda y el servicio que calcula los vectores.
- **Uso en el repositorio.** La base `wellmart` tiene seis colecciones: conocimiento (`faq` y `policy`), conversaciones (`session` y `session_event`), memorias del cliente (`customer_memory`) y operadores (`usuario`). El modelo es documental, y cada colección tiene además un validador de esquema, definido en los scripts de [conocimiento](../data-models/mongodb-model/01-colecciones-e-indices.js), [memoria](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) y [operadores](../data-models/mongodb-model/08-operadores-coleccion-e-indices.js). Las búsquedas de D2 usan `$search`, `$vectorSearch` y `$rankFusion`. Atlas genera los vectores con `autoEmbed`. Los repositorios de la aplicación acceden con Spring Data MongoDB y el controlador de MongoDB, y la memoria de la conversación de Spring AI se guarda con el repositorio propio de D6.
- **Consecuencias.** La memoria y el conocimiento se consolidan en una misma plataforma. Con el perfil `atlas`, la aplicación no necesita en local el motor de búsqueda ni el servicio de vectores. Los pedidos y el catálogo de productos siguen en PostgreSQL (D1). La aplicación depende de la conexión con Atlas. El laboratorio local queda disponible para comparar y para la [reversión](../migration/MIGRATION-TO-ATLAS.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios).

### Seguimiento del umbral del historial en Atlas

El 15 de diciembre de 2026 se mantuvo el mínimo de **0,70** para los títulos. Se recalcularon los resultados de [B2](../migration/b2-puntajes.csv) y de la [medición con títulos de dos temas](../migration/umbral-historial-dos-temas.csv) comparando cada puntaje con el mínimo inclusivo. Los datos son sintéticos.

| Tipo de consulta | Títulos de un tema | Títulos de dos temas |
|---|---:|---:|
| Paráfrasis válidas | 20/20 | 20/20 |
| Búsquedas cortas válidas | 10/10 | 9/10 |
| Ajenas al comercio | 0/20 | 0/20 |
| Cercanas al comercio sin coincidencia esperada | 2/15 | 0/15 |

Estas fracciones indican cuántas consultas alcanzaron el umbral semántico. El término corto «puntos Aura» quedó por debajo con un título de dos temas. La búsqueda híbrida lo recuperó por texto. Para la decisión y los otros valores ensayados, consulta el [registro de la Subfase B](../migration/SUBFASE-B-PLAN.md#registro).

Queda pendiente contrastar el valor con el uso real. En las revisiones del historial, distinguir la modalidad, la longitud de la consulta y si el título trata uno o varios temas. Contar por separado los resultados irrelevantes y las conversaciones esperadas que faltan. Conservar solo agregados, sin preguntas, títulos, identificadores ni datos de clientes. Antes de ajustar el umbral, comparar ambos errores sobre los mismos casos. RF-41 evalúa las respuestas del copiloto y la memoria del cliente, cuyo umbral en Atlas es **0,68**. El historial requiere una medición distinta.

### Fuentes editables de los diagramas

| Diagrama | Fuente editable | Vista interactiva |
|---|---|---|
| Arquitectura | [wellmart-roc.architecture.json](diagramas/wellmart-roc.architecture.json) | [Flujo de un turno](wellmart-roc-architecture.html) |
| MongoDB | [modelo-documental.erd.json](diagramas/modelo-documental.erd.json) | [Políticas y preguntas frecuentes](../data-models/mongodb-model/modelo-documental.html) |
| MongoDB | [modelo-memoria.erd.json](diagramas/modelo-memoria.erd.json) | [Memoria y operadores](../data-models/mongodb-model/modelo-memoria.html) |
| PostgreSQL | [modelo-relacional.erd.json](diagramas/modelo-relacional.erd.json) | [Pedidos](../data-models/postgresql-model/modelo-relacional.html) |

Edita el JSON correspondiente y regenera la vista desde la raíz del repositorio. El campo `meta.output` identifica el HTML de destino. Git ignora el directorio de trabajo `.archify/` y los recibos de generación, que pueden contener rutas locales. Comprueba los archivos preparados con `git diff --cached --name-only` antes de publicar.

## Mantener las evidencias

Cuando cambie una ruta o una regla, actualiza los contratos, las pruebas y la [matriz](matriz-trazabilidad.md) en la misma entrega. Relaciona cualquier cambio de alcance aprobado con el documento base. Conserva el commit de cada corrida, sus exclusiones y su entorno. Si se modifica un diagrama, actualiza la fuente editable y comprueba que la vista HTML, la imagen del README y la copia del documento base correspondan a la misma revisión.

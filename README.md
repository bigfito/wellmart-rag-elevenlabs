# Wellmart ROC

**Español (México)** · [English (US)](README.en.md)

[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml) [![Versión v0.1.0](https://img.shields.io/badge/versi%C3%B3n-v0.1.0-294F72)](pom.xml)

**Compré hace 35 días y recibí el pedido hace 21. ¿Aún puedo pedir la devolución?** Sí. Los 30 días naturales cuentan desde la entrega. La aceptación depende del producto y de su estado.

Wellmart ROC (Retail Operations Copilot) ayuda al personal de una tienda ficticia a comprobar la política y el pedido. **Adolfo Orozco eligió PostgreSQL para los pedidos (D1)**. La aplicación limita cada consulta al cliente de la sesión. MongoDB aporta la política vigente. Con datos sintéticos, **30/30 casos aprobados** tras un único rejuicio de las respuestas originales.

[Caso de estudio](docs/case-study.md) · [Wiki (Guía no técnica)](https://github.com/bigfito/wellmart-rag-elevenlabs/wiki/Home) · [Demo ejecutiva](guided-demo/demos.md#pieza-1--ejecutiva-117-s) · [Demo técnica](guided-demo/demos.md#pieza-2--técnica-592-s--9-min-52-s) · [Arranque rápido](#arranque-rápido) · [Idioma ES / EN](#idioma-es--en) · [Pruebas E2E](e2e-agent/README.md)

[Arquitectura interactiva](docs/wellmart-roc-architecture.html) · [Guía técnica](docs/guia-tecnica.md) · [Resultados de pruebas](docs/guia-tecnica.md#-resultados-de-pruebas) · [Snapshots de datos](data-backup/README.md) · [Maquetas UI](frontend-mockups/README.md) · [Instalación de Atlas](docs/guia-tecnica.md#atlas-m10-desde-cero)

![El pasaje citado sitúa el inicio del plazo en la entrega](guided-demo/img/demo-01-plazo-politica.png)

## Demostraciones en español

2 MP4 silenciosos con rótulos en español y 0 pistas de audio. La [ficha](guided-demo/demos.md) incluye capturas y huellas. Los videos se distribuyen por separado.

[Guía textual ejecutiva · 117 s](guided-demo/guia-textual-ejecutiva.md) · [Guía textual técnica · 592 s](guided-demo/guia-textual-tecnica.md)

[![Demo ejecutiva · la respuesta](guided-demo/img/miniatura-ejecutiva-respuesta.png)](guided-demo/demos.md#pieza-1--ejecutiva-117-s)

[![Demo técnica · siete pasos](guided-demo/img/miniatura-tecnica-siete-pasos.png)](guided-demo/demos.md#pieza-2--técnica-592-s--9-min-52-s)

<picture>
  <source media="(max-width: 720px)" srcset="docs/img/rf-66-movil.png">
  <img src="docs/img/rf-66-escritorio.png" alt="El panel de fuentes marca la política de devoluciones citada y muestra las preguntas relacionadas">
</picture>

[Vista móvil](docs/img/rf-66-movil.png) · [Cómo se seleccionan las fuentes](docs/rf-66-fuentes-consulta.md)

## Cómo se construye una respuesta

Las búsquedas textual y vectorial recuperan políticas y preguntas frecuentes vigentes. El operador puede abrir el pasaje citado y revisar otras coincidencias. La aplicación pide su aprobación antes de guardar una memoria de largo plazo del cliente.

[![Arquitectura de una consulta de soporte](docs/img/arquitectura.png)](docs/img/arquitectura.png)

[Abrir el diagrama completo](docs/img/arquitectura.png) · [Leer los pasos](docs/guia-tecnica.md#-el-flujo-de-un-turno)

**Adolfo Orozco** tomó tres decisiones de arquitectura.

- [D1 · PostgreSQL](docs/operacion-y-decisiones.md#d1--postgresql-como-herramienta-del-agente) conserva pedidos y productos en tablas relacionales. El modelo puede solicitar una herramienta. La aplicación controla el SQL y el alcance por cliente.
- [D6 · Spring AI](docs/operacion-y-decisiones.md#d6--spring-ai-en-lugar-de-langgraph) integra el ciclo de herramientas en Java y Spring Boot. El flujo no requería coordinación de varios agentes con LangGraph.
- [D7 · MongoDB Atlas](docs/operacion-y-decisiones.md#d7--mongodb-atlas-para-la-memoria-y-el-conocimiento) reúne documentos, contexto de conversación e índices textuales y vectoriales. El laboratorio local usa su propio servicio de vectores.

<a name="-modelo-de-datos-en-mongodb"></a><a name="-el-flujo-de-un-turno"></a>[Flujo de un turno](docs/guia-tecnica.md#-el-flujo-de-un-turno) · [Conocimiento](data-models/mongodb-model/modelo-documental.html) · [Memoria](data-models/mongodb-model/modelo-memoria.html) · [Pedidos](data-models/postgresql-model/modelo-relacional.html) · [68 requerimientos](docs/matriz-trazabilidad.md) · [Modelo de datos en MongoDB](docs/guia-tecnica.md#-modelo-de-datos-en-mongodb)

[Auditoría documental](docs/historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md)

## Evidencia de la versión v1.3.0

- **La aplicación** convierte los instantes a la zona horaria configurada y conserva las fechas sin hora.
- **El ensayo** cubrió una instalación en un M10 aislado sin LLM. Los 32 pasos incluyeron 7 comprobaciones de permisos y 50 reglas SQL. Se retiraron los accesos temporales.
- [Especificación v0.61](docs/wellmart-mongodb-rag-v1.docx), 90 páginas en DOCX y [PDF](docs/wellmart-mongodb-rag-v1.pdf). [68 requerimientos](docs/matriz-trazabilidad.md) = 64 cerrados + 2 unidos + 2 aprobados opcionales. La auditoría cotejó 311 aristas directas y 311 inversas sobre un inventario de 413 rutas.
- **La regresión** registró **1 747 pruebas locales** en la versión de pruebas congelada. Otras **133 comprobaciones PowerShell** usaron dobles y se cuentan aparte.
- **La integración continua** registró la [validación histórica 6/6](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213) en `b5b01e7`. La insignia ahora sigue la rama `main`, donde CI cierra 6/6 en verde.
- <a name="️-eliminar-los-datos-de-un-cliente"></a>**[El procedimiento](docs/guia-tecnica.md#-eliminar-los-datos-de-un-cliente)** cubrió el borrado en Community y Atlas aislados. Las cuentas de operadores en la colección `usuario` de MongoDB y los pedidos en PostgreSQL quedan fuera de su alcance. El acceso comercial es de solo lectura en 6 vistas SQL. Borrar la memoria de un cliente preservó los registros del otro.
- [Recuperación entre los 3 primeros](docs/guia-tecnica.md#recuperación-por-perfil) en 19 preguntas. Las búsquedas textual y semántica encontraron las fuentes esperadas en 14/19 y 17/19 en ambos perfiles. La híbrida alcanzó 19/19 en Community y 18/19 en Atlas.
- **Calidad de las respuestas** · [30/30 evaluadas y aprobadas](docs/guia-tecnica.md#evaluación-vigente), 29/30 estrictas, 9/9 críticas (Q22–Q30), 0 citas no vigentes y 5/5 revisiones independientes. La conversación separada (23a–23e) superó 5/5 controles. El gasto total de LLM con conversación y rejuicio fue de 6,057800 USD.

## Bitácora de auditoría operativa sin PII

La aplicación escribe eventos de acceso, cliente, conversación, voz, memoria, pedidos, historial y catálogos en el logger `wellmart.auditoria`. Cada línea usa `clave=valor` y llega a la consola y al archivo rotativo `target/logs/auditoria-operativa.log`. `FiltroContextoAuditoria` correlaciona `reqId`, el operador, un `sessionHash` y, si existen, `clienteId` y `conversacionId`. `SanitizadorAuditoria` descarta datos personales, secretos y saltos de línea. La bitácora vive solo en el servidor: no guarda telemetría del navegador ni documentos nuevos en MongoDB o PostgreSQL. El contrato está en [contratos de la aplicación](docs/contratos-aplicacion.md#auditoría-operativa-sin-pii).

## Estado verificado actual en `feat/auditoria-operativa-sin-pii` · `4b43ed1`

El corte histórico de `v1.3.0` permanece en [docs/auditoria-documental/v1.3.0/](docs/historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md). Las cifras siguientes corresponden a la rama `feat/auditoria-operativa-sin-pii` en el commit `4b43ed1`, sin un tag de release nuevo.

- **Java.** Surefire ejecutó **1 828** pruebas en **129** clases, con 0 fallos. De ellas, **323** cubren la auditoría operativa.
- **Node/JS.** **459** casos en **21** archivos. Los **6** archivos de frontend suman **138** pruebas repartidas entre `actividad-agente`, `agente-voz`, `chat`, `conexion-agente`, `evidencia` y `voz`. El total incluye las pruebas de `e2e-agent/scripts/`.
- **PowerShell.** **133** comprobaciones de contratos con dobles (2/2 contratos).
- **Python.** **121** pruebas (**13** de corpus + **108** de migración) y paridad ES↔EN de **87/87** FAQs y **55/55** políticas (**227/227** secciones).
- **Suite E2E.** [M1–M9](e2e-agent/README.md) se ejecutó en navegador real. M8 cerró **21/21** en `--sin-llm` y **26/26** en `--completo` con el modelo configurado `claude-opus-5-5` (Claude Opus 5.5). M9 cerró **8/8** en `--sin-llm` con 0 créditos de ElevenLabs o Anthropic. El preparador expande 257 casos en `--sin-llm` y 278 en `--completo`.

La [skill portátil](.agents/skills/wellmart-e2e-browser/SKILL.md) puede dirigir la misma corrida desde Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build o Visual Studio.

## Idioma ES / EN

La interfaz, los catálogos, el copiloto y el corpus operan en español o en inglés.

- **Detección inicial.** Sin cookie válida, `IdiomaLocaleResolver` lee `Accept-Language`. Si la primera preferencia con peso positivo es `en` o una variante `en-*` (`en`, `en-US`, `en-GB`, etc.), sirve **EN**. En cualquier otro caso, cabecera ausente o inválida, el valor predeterminado es **ES**.
- **Persistencia.** La cookie `wellmart_lang` guarda `es` o `en` durante 30 días (`Max-Age=2592000`, `Path=/`, `HttpOnly`, `SameSite=Lax`; `Secure` depende de `wellmart.acceso.cookie-segura`). Una cookie inválida se ignora. La cookie tiene prioridad sobre `Accept-Language` y vale también en `/login`.
- **Selector `ES | EN`.** El fragmento `fragments/header.html` envía `POST /idioma` con CSRF. Aparece en `.home-topbar` de `/login`, en `.app-topbar` por debajo de `64rem` y en el carril `.carril` de `80px` desde `64rem`, encima de `.cuenta` y sin tapar `.app-nav`. Los botones nativos responden a ratón y teclado.
- **Cambio con conversación activa.** `POST /idioma` acepta solo `lang` en `{es, en}` y redirige con `303` a una ruta interna segura. Recarga la vista, conserva el hilo y el cliente identificado. Los mensajes ya emitidos permanecen en su idioma; los turnos nuevos usan el idioma activo.
- **Corpus y datos.** `knowledge-base/fuentes/` y `knowledge-base/fuentes-en/` cubren 87 FAQs y 55 políticas / 227 secciones por idioma. MongoDB guarda 174 FAQs y 454 secciones, con `metadata.locale` y sufijo `@en` en los `_id` ingleses. PostgreSQL expone columnas `_en` de catálogo en las vistas de solo lectura.

**Carga y reindexación.** En local, `python knowledge-base\carga\cargar_base_conocimiento.py` lee los TXT de ambos idiomas, aplica `01-colecciones-e-indices.js` y deja 174 FAQs y 454 secciones. En Atlas vacío la misma carga usa `CARGA_EMBEDDINGS=atlas_autoembed` y solo admite `faq` y `policy` vacías. Si `wellmart` ya tiene los 628 documentos, verifica con `--skip-repeat`. Si solo conserva el corpus en español, la ampliación inserta las traducciones `@en` sin vaciar las colecciones. El detalle está en [knowledge-base/README.md](knowledge-base/README.md). El modelo documental está en [MODELO-DATOS-MONGODB.md](data-models/mongodb-model/MODELO-DATOS-MONGODB.md) y el relacional en [MODELO-DATOS-POSTGRESQL.md](data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.md).

## Voz bilingüe

En `/home`, identifica al cliente y pulsa **Conectar agente**. El chat de Spring AI con Claude Opus 5.5 permite dictar, revisar y escuchar las respuestas. El panel de ElevenAgents está oculto por defecto (`wellmart.voz.agente-conversacional.habilitado=false`). `/api/elevenlabs/**` usa una cadena `@Order(0)` propia. `/voz/**` permanece en la sesión web. Las herramientas de pedido toman al cliente solo del `sessionToken` opaco de voz (D1, RF-28). Las respuestas siguen pasando RF-08, y un resumen posterior a la llamada queda solo como propuesta pendiente de RF-04. Las notas más largas están en `docs/elevenlabs-voz.md`. M9 sin conexión usa los simuladores locales y gasta 0 créditos.

## Arranque rápido

Usa Java 25, Docker Compose y PostgreSQL 18. Parte de la raíz del repositorio con la [guía de configuración](docs/guia-tecnica.md#-puesta-en-marcha). Protege las credenciales y usa solo un entorno de ensayo autorizado. La aplicación y PostgreSQL se ejecutan en local.

- <a name="mongodb-atlas--entorno-operativo"></a>**Atlas** es el perfil predeterminado. [Prepara un M10 vacío](docs/guia-tecnica.md#atlas-m10-desde-cero), [carga Atlas desde el snapshot de Community](data-backup/ATLAS-MIGRATION-GUIDE.md) o [arranca una instalación existente](docs/guia-tecnica.md#mongodb-atlas--entorno-operativo) con los índices, el operador y el rol SQL de lectura ya configurados.
- <a name="-puesta-en-marcha"></a>**Community** usa el perfil `local`. [Restaura los snapshots precargados](data-backup/README.md) (opción más rápida), [prepara un laboratorio nuevo desde cero](docs/guia-tecnica.md#-puesta-en-marcha) o [reanuda uno existente](docs/guia-tecnica.md#mongodb-community--laboratorio-local). La carga puede reemplazar datos. Confirma primero el destino.

<a name="️-cómo-arrancar-la-aplicación"></a>[Ejecutar las pruebas](docs/guia-tecnica.md#-cómo-ejecutar-las-suites-de-pruebas) · [Pruebas E2E](e2e-agent/README.md) · [Evaluación](docs/guia-tecnica.md#-evaluación) · [Límites y precauciones](docs/guia-tecnica.md#-notas-y-limitaciones) · [Arrancar la aplicación](docs/guia-tecnica.md#-cómo-arrancar-la-aplicación)

En una instalación **ya preparada**, ejecuta solo el bloque de tu perfil en PowerShell. Puedes correr la aplicación **dockerizada** (imagen delgada Java 25 con `jlink` en `docker-compose.yml`, orden de arranque `postgres` → `fechas` → `app`) o directamente en el equipo con Maven:

**Atlas (Docker, perfil predeterminado)**

```powershell
docker compose up -d --wait app
```

**Atlas (lanzador en el equipo)** — lee el archivo privado de configuración de la raíz y solo solicita la contraseña cuando `MONGODB_ATLAS_PASSWORD` está vacía y la plantilla de URI contiene `${MONGODB_ATLAS_PASSWORD}`.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\iniciar-atlas.ps1
```

**Community (Docker, stack local completo)** · [Revisa los controles del laboratorio](docs/guia-tecnica.md#-comprobar-el-entorno). Las pruebas de humo recrean la base desechable.

```powershell
$env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait
```

**Community (arranque directo con Maven)**

```powershell
docker compose up -d --wait mongod mongot postgres fechas embeddings
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

Abre `http://127.0.0.1:8081/login`. El inicio de sesión, los catálogos, las vistas de pedidos y la búsqueda vectorial local (`voyage-4-nano`) funcionan sin claves externas. Las respuestas generativas del copiloto requieren tu propia `ANTHROPIC_API_KEY` y autorización aparte. Mantén la dirección local explícita en el arranque directo. Detén con `Ctrl+C` y apaga solo los servicios que iniciaste.

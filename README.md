# Wellmart ROC

**Español (México)** · [English (US)](README.en.md)

[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml) [![Versión v1.0.0](https://img.shields.io/badge/versi%C3%B3n-v1.0.0-294F72)](https://github.com/bigfito/wellmart-rag-elevenlabs/releases/tag/v1.0.0)

> **«Compré hace 35 días y recibí el pedido hace 21. ¿Aún puedo pedir la devolución?»**
> Sí. Los 30 días naturales cuentan desde la entrega, no desde la compra. La aceptación final depende del producto y de su estado.

## El problema

En atención a clientes de retail, un operador necesita cruzar en segundos tres fuentes distintas para responder con precisión: las políticas vigentes, las preguntas frecuentes actualizadas y los pedidos reales del cliente. Cuando esa información vive separada, aparecen dos riesgos frecuentes: citar una regla desactualizada o exponer por error datos de otro cliente.

**Wellmart ROC** (*Retail Operations Copilot*) es un **copiloto de demostración** construido sobre una tienda ficticia con datos sintéticos que resuelve ese flujo en una sola pantalla. Reúne búsqueda documental, consulta transaccional de solo lectura, verificación automática de citas, voz bilingüe opcional y bitácora de auditoría sin datos personales.

[Caso de estudio](docs/case-study.md) · [Wiki (Guía no técnica)](https://github.com/bigfito/wellmart-rag-elevenlabs/wiki/Home) · [Demo ejecutiva](guided-demo/demos.md#pieza-1--ejecutiva-117-s) · [Demo técnica](guided-demo/demos.md#pieza-2--técnica-592-s--9-min-52-s) · [Arranque rápido](#arranque-rápido) · [Idioma ES / EN](#idioma-es--en) · [Pruebas E2E](e2e-agent/README.md)

[Arquitectura interactiva](docs/wellmart-roc-architecture.html) · [Guía técnica](docs/guia-tecnica.md) · [Resultados de pruebas](docs/guia-tecnica.md#-resultados-de-pruebas) · [Snapshots de datos](data-backup/README.md) · [Instalación de Atlas](docs/guia-tecnica.md#atlas-m10-desde-cero)

![El pasaje citado sitúa el inicio del plazo en la entrega](guided-demo/img/demo-01-plazo-politica.png)

## Cómo se arma una respuesta

1. **Identificación obligatoria del cliente.** El operador busca y selecciona al cliente antes de conectar al agente. El servidor fija ese contexto en la sesión y nunca permite que un mensaje del chat consulte pedidos de otro cliente.
2. **Búsqueda híbrida de políticas y FAQs vigentes.** MongoDB Atlas combina coincidencia textual y similitud semántica (`voyage-4` con `autoEmbed`), filtrando por idioma y vigencia para descartar documentos sustituidos.
3. **Consulta controlada de pedidos y productos.** Cuando la pregunta requiere datos de un pedido o precio, el modelo solicita una herramienta, pero la aplicación ejecuta SQL fijo de solo lectura sobre seis vistas en PostgreSQL restringidas al cliente de la sesión.
4. **Redacción verificada con citas literales.** Spring AI con Claude Opus 5.5 redacta la respuesta y un verificador determinista comprueba cada cita y cada cifra antes de mostrarla al operador, quien puede inspeccionar el pasaje exacto en el **Hilo de Evidencia**.
5. **Memoria aprobada, voz y auditoría sin PII.** Cualquier preferencia de largo plazo requiere aprobación explícita del operador. El operador puede dictar en vivo con **ElevenLabs Scribe v3 Live** y escuchar respuestas verificadas con **ElevenLabs Text-to-Speech** (con sincronía al milisegundo sobre la evidencia y soporte opcional de **ElevenAgents**), y el servidor registra toda la operación en una bitácora estructurada libre de datos personales.

[![Arquitectura de una consulta de soporte](docs/img/arquitectura.png)](docs/img/arquitectura.png)

[Abrir el diagrama completo](docs/img/arquitectura.png) · [Leer los pasos técnicos](docs/guia-tecnica.md#-el-flujo-de-un-turno)

### Decisiones clave de arquitectura

- **PostgreSQL para pedidos y productos:** el modelo nunca se conecta a la base de datos; la aplicación controla las consultas de solo lectura y el aislamiento por cliente ([detalle](docs/operacion-y-decisiones.md#d1--postgresql-como-herramienta-del-agente)).
- **Spring AI en Java 25 y Spring Boot:** orquesta el turno y las herramientas en una sola aplicación tipada, sin introducir un grafo multiagente innecesario ([detalle](docs/operacion-y-decisiones.md#d6--spring-ai-en-lugar-de-langgraph)).
- **MongoDB Atlas para conocimiento y memoria:** concentra políticas, FAQs, historial conversacional, memorias aprobadas e índices textuales y vectoriales en un mismo almacén, con perfil local en Community para laboratorio ([detalle](docs/operacion-y-decisiones.md#d7--mongodb-atlas-para-la-memoria-y-el-conocimiento)).

<a name="-modelo-de-datos-en-mongodb"></a><a name="-el-flujo-de-un-turno"></a>[Flujo de un turno](docs/guia-tecnica.md#-el-flujo-de-un-turno) · [Conocimiento](data-models/mongodb-model/modelo-documental.html) · [Memoria](data-models/mongodb-model/modelo-memoria.html) · [Pedidos](data-models/postgresql-model/modelo-relacional.html) · [Matriz de trazabilidad](docs/matriz-trazabilidad.md) · [Modelo de datos en MongoDB](docs/guia-tecnica.md#-modelo-de-datos-en-mongodb)

## Qué se midió (`v1.0.0` · `main`)

Todas las mediciones se realizaron sobre datos sintéticos de la tienda de demostración (no sobre tráfico de una tienda real):

- **Calidad de respuestas y recuperación:** en la evaluación sobre un banco de 30 preguntas sintéticas, el copiloto obtuvo [**30/30 casos aprobados**](docs/guia-tecnica.md#evaluación-vigente) (`29/30` estrictos, `9/9` casos críticos, `0` citas no vigentes y `5/5` controles conversacionales; gasto total de LLM de `6.06 USD`). En las 19 preguntas documentales medibles, la [recuperación híbrida entre los 3 primeros](docs/guia-tecnica.md#recuperación-por-perfil) alcanzó **19/19** en laboratorio local y **18/19** en Atlas (frente a `14/19` textual y `17/19` semántica).
- **Regresión automatizada en `v1.0.0` (`main`):**
  - **Java (Surefire):** **1,839** pruebas en **130** clases con `0` fallos, errores u omisiones (`323` dedicadas a la bitácora de auditoría operativa sin PII).
  - **Node/JS:** **459** casos en **21** archivos (`138` pruebas de frontend en `6` archivos: `actividad-agente`, `agente-voz`, `chat`, `conexion-agente`, `evidencia` y `voz`).
  - **PowerShell y Python:** **133** comprobaciones de contratos PowerShell con dobles y **121** pruebas Python (`13` de corpus + `108` de migración), con paridad ES↔EN de **87/87** FAQs y **55/55** políticas (**227/227** secciones).
  - **Integración continua en este repositorio:** **6/6** trabajos en verde sobre `main` en el lanzamiento `v1.0.0` ([ejecución `50956745321`](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/runs/50956745321)).
- **Suite E2E en navegador real:** [M1–M9](e2e-agent/README.md) cubre **257** casos en `--sin-llm` y **278** en `--completo` con `claude-opus-5-5` (M8 cerró `21/21` sin LLM y `26/26` completo; M9 de voz cerró `8/8` sin conexión y `0` créditos). Puede dirigirse con la [skill portátil](.agents/skills/wellmart-e2e-browser/SKILL.md) desde Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build o Visual Studio.
- **Operación y borrado de datos:** <a name="️-eliminar-los-datos-de-un-cliente"></a>el [procedimiento de borrado por cliente](docs/guia-tecnica.md#-eliminar-los-datos-de-un-cliente) se probó en entornos aislados de Community y Atlas preservando cuentas de operadores, pedidos en PostgreSQL y registros de otros clientes. La instalación en Atlas M10 cubrió 32 pasos, 7 permisos y 56 reglas SQL; la especificación completa de 90 páginas está en [PDF](docs/wellmart-mongodb-rag-v1.pdf).

## Demostraciones en español

2 MP4 silenciosos con rótulos en español y 0 pistas de audio. La [ficha](guided-demo/demos.md) incluye capturas y huellas verificadas. Los videos se distribuyen por separado.

[Guía textual ejecutiva · 117 s](guided-demo/guia-textual-ejecutiva.md) · [Guía textual técnica · 592 s](guided-demo/guia-textual-tecnica.md)

[![Demo ejecutiva · la respuesta](guided-demo/img/miniatura-ejecutiva-respuesta.png)](guided-demo/demos.md#pieza-1--ejecutiva-117-s)

[![Demo técnica · siete pasos](guided-demo/img/miniatura-tecnica-siete-pasos.png)](guided-demo/demos.md#pieza-2--técnica-592-s--9-min-52-s)

<picture>
  <source media="(max-width: 720px)" srcset="docs/img/rf-66-movil.png">
  <img src="docs/img/rf-66-escritorio.png" alt="El panel de fuentes marca la política de devoluciones citada y muestra las preguntas relacionadas">
</picture>

[Vista móvil](docs/img/rf-66-movil.png) · [Cómo se seleccionan las fuentes](docs/rf-66-fuentes-consulta.md)

## Bitácora de auditoría operativa sin PII

La aplicación escribe eventos de acceso, cliente, conversación, voz, memoria, pedidos, historial y catálogos en el logger `wellmart.auditoria`. Cada línea usa `clave=valor` y llega a la consola y al archivo rotativo `target/logs/auditoria-operativa.log`. `FiltroContextoAuditoria` correlaciona `reqId`, el operador, un `sessionHash` y, si existen, `clienteId` y `conversacionId`. `SanitizadorAuditoria` descarta datos personales, secretos y saltos de línea. La bitácora vive solo en el servidor: no guarda telemetría del navegador ni documentos nuevos en MongoDB o PostgreSQL. El contrato completo está en [contratos de la aplicación](docs/contratos-aplicacion.md#auditoría-operativa-sin-pii).

## Idioma ES / EN

La interfaz, los catálogos, el copiloto y el corpus operan en español o en inglés.

- **Detección inicial.** Sin cookie válida, `IdiomaLocaleResolver` lee `Accept-Language`. Si la primera preferencia con peso positivo es `en` o una variante `en-*` (`en`, `en-US`, `en-GB`, etc.), sirve **EN**. En cualquier otro caso, cabecera ausente o inválida, el valor predeterminado es **ES**.
- **Persistencia.** La cookie `wellmart_lang` guarda `es` o `en` durante 30 días (`Max-Age=2592000`, `Path=/`, `HttpOnly`, `SameSite=Lax`; `Secure` depende de `wellmart.acceso.cookie-segura`). Una cookie inválida se ignora. La cookie tiene prioridad sobre `Accept-Language` y vale también en `/login`.
- **Selector `ES | EN`.** El fragmento `fragments/header.html` envía `POST /idioma` con CSRF. Aparece en `.home-topbar` de `/login`, en `.app-topbar` por debajo de `64rem` y en el carril `.carril` de `80px` desde `64rem`, encima de `.cuenta` y sin tapar `.app-nav`. Los botones nativos responden a ratón y teclado.
- **Cambio con conversación activa.** `POST /idioma` acepta solo `lang` en `{es, en}` y redirige con `303` a una ruta interna segura. Recarga la vista, conserva el hilo y el cliente identificado. Los mensajes ya emitidos permanecen en su idioma; los turnos nuevos usan el idioma activo.
- **Corpus y datos.** `knowledge-base/fuentes/` y `knowledge-base/fuentes-en/` cubren 87 FAQs y 55 políticas / 227 secciones por idioma. MongoDB guarda 174 FAQs y 454 secciones, con `metadata.locale` y sufijo `@en` en los `_id` ingleses. PostgreSQL expone columnas `_en` de catálogo en las vistas de solo lectura.

**Carga y reindexación.** En local, `python knowledge-base\carga\cargar_base_conocimiento.py` lee los TXT de ambos idiomas, aplica `01-colecciones-e-indices.js` y deja 174 FAQs y 454 secciones. En Atlas vacío la misma carga usa `CARGA_EMBEDDINGS=atlas_autoembed` y solo admite `faq` y `policy` vacías. Si `wellmart` ya tiene los 628 documentos, verifica con `--skip-repeat`. Si solo conserva el corpus en español, la ampliación inserta las traducciones `@en` sin vaciar las colecciones. El detalle está en [knowledge-base/README.md](knowledge-base/README.md). El modelo documental está en [MODELO-DATOS-MONGODB.md](data-models/mongodb-model/MODELO-DATOS-MONGODB.md) y el relacional en [MODELO-DATOS-POSTGRESQL.md](data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.md).

## Voz bilingüe (ElevenLabs)

En `/home`, tras identificar al cliente y pulsar **Conectar agente**, la aplicación integra tres servicios de **ElevenLabs** en español e inglés sobre el copiloto verificado:

- **ElevenLabs Scribe v3 Live (STT en tiempo real):** dictado en vivo con cierre manual y *keyterms* dinámicos ES/EN sin PII (`POST /voz/scribe-token`, modelo `scribe_v3_live`), permitiendo al operador revisar el texto antes de enviarlo al copiloto.
- **ElevenLabs Text-to-Speech con marcas de tiempo:** lectura en voz alta de cada respuesta verificada (`POST /voz/sintetizar`, modelo `eleven_flash_v2_5` o alternativa `eleven_v4_turbo` y diccionarios de pronunciación W3C PLS 1.0 ES/EN) con barra interactiva sincronizada al milisegundo con el **Hilo de Evidencia**.
- **ElevenAgents (agente conversacional opcional):** integración híbrida ES/EN con *Custom LLM* (`POST /api/elevenlabs/v1/chat/completions`), herramientas de servidor (`/api/elevenlabs/tools/*`) y *webhook* posterior a la llamada (`/api/elevenlabs/webhooks/post-call`). Su panel permanece oculto por defecto (`wellmart.voz.agente-conversacional.habilitado=false`).

Los endpoints `/api/elevenlabs/**` usan una cadena de seguridad `@Order(0)` dedicada, mientras `/voz/**` permanece en la sesión web del operador. Las herramientas de pedido resuelven al cliente únicamente mediante un `sessionToken` opaco, las respuestas siguen pasando la verificación de citas y cualquier resumen posterior a la llamada queda como propuesta pendiente de aprobación. El detalle técnico está en [docs/elevenlabs-voz.md](docs/elevenlabs-voz.md).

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

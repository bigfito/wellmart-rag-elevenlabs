# 🌿 Wellmart ROC · Guía técnica

**Español (México)** · [English (US)](guia-tecnica.en.md)

[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml) [![Versión v1.0.0](https://img.shields.io/badge/versi%C3%B3n-v1.0.0-294F72)](../pom.xml)

[Portada del proyecto](../README.md) · [Índice](#-contenido)

Las rutas de los comandos son relativas a la raíz del repositorio. En PowerShell, usa `powershell.exe -NoProfile -ExecutionPolicy Bypass -File` para los scripts de confianza revisados, con sus argumentos después de la ruta. Comprueba el código de salida antes de continuar.

**Wellmart ROC** (*Retail Operations Copilot*) es un copiloto de IA para los operadores de
atención a clientes de Wellmart. Busca **políticas y preguntas frecuentes** en MongoDB
por texto, por significado o con ambos métodos. Consulta **pedidos y productos** en
PostgreSQL. Recuerda la conversación en curso y lo que un operador aprobó guardar de
cada cliente. Cuando explica una política o una FAQ, cita la fuente vigente.

> [!NOTE]
> Wellmart Care Stores es una empresa ficticia. Este proyecto de demostración usa datos sintéticos. La aplicación y PostgreSQL se ejecutan localmente. MongoDB Atlas es el destino operativo desde el [corte de la ola 8](../migration/8H-VERIFICACION.md#resultado-del-corte). El acceso desde otros entornos (RF-40) es opcional y no está previsto implementarlo.
> Consulta los [resultados de pruebas](#-resultados-de-pruebas) y el
> [estado del proyecto](#-estado-del-proyecto).

## 📑 Contenido
- [Arquitectura](#-arquitectura)
  - [El flujo de un turno](#-el-flujo-de-un-turno)
  - [Por qué los pedidos siguen en PostgreSQL](#-por-qué-los-pedidos-siguen-en-postgresql)
- [Stack tecnológico](#-stack-tecnológico)
- [Estructura del repositorio](#-estructura-del-repositorio)
- [Puesta en marcha](#-puesta-en-marcha)
  - [Atlas M10 desde cero](#atlas-m10-desde-cero)
    - [Preparación y aislamiento](#preparación-y-aislamiento)
    - [Datos de pedidos](#datos-de-pedidos)
    - [Colecciones, índices y corpus](#colecciones-índices-y-corpus)
    - [Alta, sesión y retirada](#alta-sesión-y-retirada)
  - [Comprobar el entorno](#-comprobar-el-entorno)
  - [Eliminar los datos de un cliente](#-eliminar-los-datos-de-un-cliente)
  - [Evaluación](#-evaluación)
- [Servicios y conexiones](#-servicios-y-conexiones)
  - [Embeddings en local](#-embeddings-en-local)
- [Datos de pedidos en PostgreSQL](#-datos-de-pedidos-en-postgresql)
- [Modelo de datos en MongoDB](#-modelo-de-datos-en-mongodb)
  - [Base de conocimiento](#-base-de-conocimiento)
  - [Memoria](#-memoria)
  - [Operadores](#-operadores)
  - [Crear las colecciones y probarlas](#-crear-las-colecciones-y-probarlas)
- [Corpus de políticas y FAQs](#-corpus-de-políticas-y-faqs)
- [Imagen de marca](#-imagen-de-marca)
- [Aplicación rag-mongodb-atlas-11labs](#-aplicación-rag-mongodb-atlas-11labs)
  - [El turno sobre la base de conocimiento](#-el-turno-sobre-la-base-de-conocimiento)
  - [Navegación y consulta de fuentes](#navegación-y-consulta-de-fuentes)
  - [Catálogo de FAQs](#catálogo-de-faqs)
  - [Catálogo de políticas](#catálogo-de-políticas)
  - [Historial](#historial)
  - [Rastro de la respuesta](#rastro-de-la-respuesta)
  - [Escalamiento](#escalamiento)
  - [Fallos de servicios](#fallos-de-servicios)
  - [Clientes y pedidos](#-clientes-y-pedidos)
  - [Cómo arrancar la aplicación](#-cómo-arrancar-la-aplicación)
    - [MongoDB Atlas · entorno operativo](#mongodb-atlas--entorno-operativo)
    - [MongoDB Community · laboratorio local](#mongodb-community--laboratorio-local)
  - [Acceso](#-acceso)
  - [Memoria](#-memoria-1)
  - [Memoria del cliente](#-memoria-del-cliente)
  - [Voz bilingüe](#voz-bilingüe)
  - [Auditoría operativa sin PII](#auditoría-operativa-sin-pii)
- [Probar MongoDB Search](#-probar-mongodb-search)
- [Resultados de pruebas](#-resultados-de-pruebas)
  - [Evidencia y límites de la versión propuesta](#evidencia-y-límites-de-la-versión-propuesta)
  - [Recuperación por perfil](#recuperación-por-perfil)
  - [Evaluación vigente](#evaluación-vigente)
  - [Cómo leer las series históricas](#cómo-leer-las-series-históricas)
  - [Verificación de RF-41 posterior a v1.2.0](#verificación-de-rf-41-posterior-a-v120)
  - [Versión estable v1.2.0](#versión-estable-v120)
  - [Versión estable v1.1.0](#versión-estable-v110)
  - [Ola 8 · 14 de diciembre de 2026](#ola-8--14-de-diciembre-de-2026)
  - [Referencia local v1.0.2](#referencia-local-v102)
  - [Calidad de la búsqueda y de las respuestas](#calidad-de-la-búsqueda-y-de-las-respuestas)
  - [Cómo ejecutar las suites de pruebas](#-cómo-ejecutar-las-suites-de-pruebas)
- [Estado del proyecto](#-estado-del-proyecto)
- [Notas y limitaciones](#-notas-y-limitaciones)

## 🏗 Arquitectura

Adolfo Orozco eligió PostgreSQL como herramienta de consulta (D1), Spring AI para coordinar el turno en Java (D6) y Atlas para reunir el contexto y la búsqueda documental (D7).

El perfil predeterminado **`atlas`** usa el M10 para las seis colecciones y las búsquedas de texto, semánticas e híbridas. El perfil opcional **`local`** usa MongoDB Community y `mongot` en Docker. Cada perfil trabaja con su propia base `wellmart`. El cambio de perfil requiere reiniciar y no sincroniza datos.

<p align="center">
  <img src="img/arquitectura.png" alt="Diagrama de arquitectura de Wellmart ROC" width="100%">
</p>

El servidor ejecuta las consultas y controla qué resultados recibe el modelo. Abre la [imagen a tamaño completo](img/arquitectura.png) o consulta el
[diagrama interactivo](wellmart-roc-architecture.html), su
[fuente editable](diagramas/wellmart-roc.architecture.json) y el
[índice de diagramas](operacion-y-decisiones.md#fuentes-editables-de-los-diagramas).
La bitácora de auditoría operativa corre en el mismo servidor y se describe en [Auditoría operativa sin PII](#auditoría-operativa-sin-pii).

### 🧭 El flujo de un turno

El diagrama representa un turno con recuperación documental y llamada a Claude.
[CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
también resuelve localmente la cortesía, las preguntas de capacidades, las aclaraciones y
los recuerdos sin mensajes previos en una conversación con memoria. En esos casos omite
la búsqueda en FAQ y políticas y la llamada al modelo. Una pregunta ajena al negocio
puede pasar por la búsqueda y recibir una redirección local al tema de atención.

La actividad por SSE, la cancelación y la recuperación del turno se describen en los
[contratos de la aplicación](contratos-aplicacion.md). Las flechas del diagrama
representan los intercambios del flujo principal. La separación de datos personales de
RF-28 se aplica a las vistas y herramientas. La pregunta del operador se conserva en
la conversación y puede enviarse al modelo. Evita incluir información personal en ella.

| Paso | Qué hace | Quién decide | Qué lee o escribe |
|:-:|---|---|---|
| — | 🧑‍💼 Recibir la pregunta del operador | Código | El operador ya inició sesión. El cliente ya está identificado, incluso para consultas generales |
| 1 | 💬 Cargar la conversación | Código | Lee `session` y la vista activa de `session_event` |
| 2 | 🧠 Recuperar la memoria del cliente | Código | `$vectorSearch` en `customer_memory`, filtrado por el cliente. Solo si hay cliente |
| 3 | 🔎 Buscar conocimiento | Código | `$search`, `$vectorSearch` o `$rankFusion` en `faq` y `policy`, según la modalidad del turno. El chat usa búsqueda híbrida de forma predeterminada. Cuando procede, combina la consulta sola con otra contextualizada. En el primer turno o ante un código documental exacto basta una búsqueda |
| 4 | ✍ Llamar al modelo | Código | Claude recibe la pregunta, la memoria y los pasajes. Responde, o pide datos de un pedido o de un producto |
| 5 | 🛒 Ejecutar la herramienta | Código | Solo si el modelo la pide. Es una consulta fija y parametrizada en PostgreSQL, sobre pedidos o productos, con el rol de solo lectura. Vuelve al paso 4 |
| 6 | ✅ Comprobar la respuesta | Código | Cada dato de política lleva una fuente vigente; sin respaldo, la respuesta es «no tengo información suficiente». Marca si el caso se escala |
| 7 | 📝 Guardar el turno | Código | Agrega a `session_event` la respuesta comprobada, con su rastro. La pregunta y las herramientas ya se guardaron durante el turno. Cada escritura es una transacción |
| — | 📎 Mostrar la respuesta | Código | Con sus fuentes citadas, el rastro y, si aplica, el aviso de escalamiento |

El modelo puede solicitar datos de un pedido o producto, redactar la respuesta y
proponer un escalamiento o un recuerdo. El servidor comprueba las referencias y aplica
las reglas de escalamiento. El operador decide si guarda la propuesta.

Lo que **nunca decide el modelo**: cuántas veces se busca y con qué texto, qué herramientas
existen, el SQL que se ejecuta, los
filtros de vigencia y de cliente, cuántas veces puede llamar herramientas en un turno y qué
se guarda en la memoria de largo plazo. Guardar un dato del cliente exige que el operador
lo apruebe.

Tres barreras impiden una acción no permitida: las herramientas son solo de lectura, el
usuario de PostgreSQL solo puede leer vistas y el usuario de MongoDB no puede escribir en
la base de conocimiento.

### 🐘 Por qué los pedidos siguen en PostgreSQL

El objetivo es mostrar cómo trabaja un agente. A partir de la consulta
del cliente, el modelo razona y determina si necesita una herramienta externa para
responder. PostgreSQL es esa herramienta adicional
([decisión D1](operacion-y-decisiones.md#d1--postgresql-como-herramienta-del-agente)).
Además:

1. **Es su sistema de origen.** Los escriben el punto de venta y la plataforma de comercio electrónico. El
   copiloto solo los lee: no hay una segunda copia que mantener al día.
2. **Separación de datos de contacto.** Las herramientas de pedidos omiten nombre, correo,
   teléfono y dirección. El texto libre de la consulta se guarda en la conversación y puede
   enviarse al modelo. Evita introducir esos datos en el chat.
3. **MongoDB guarda lo que es propio del copiloto:** el conocimiento que se busca por
   significado y la memoria. Ahí están las cinco capacidades que pide la demo.

Es un supuesto del diseño. Llevar los pedidos a MongoDB como capa de datos operativa es
posible y no cambia el flujo: cambia la herramienta del paso 5.

## 🧰 Stack tecnológico

| | Componente | Versión | Para qué se usa |
|:-:|---|---|---|
| ☕ | Java | 25 | Lenguaje de la aplicación |
| 🍃 | Spring Boot | 4.2.1 | Backend web, con Tomcat 11.0.30 embebido |
| 🍃 | Spring Boot Actuator | 4.2.1 | `spring-boot-starter-parent` gestiona la versión de `spring-boot-starter-actuator`. El objetivo `build-info` de `spring-boot-maven-plugin` genera los metadatos de `/actuator/info`. |
| 🤖 | Spring AI | 2.1.1 | Orquestación del agente, herramientas y memoria. [Por qué no LangGraph](operacion-y-decisiones.md#d6--spring-ai-en-lugar-de-langgraph) |
| 🖼 | Thymeleaf | 3.1.7 | Pantallas del operador |
| 📦 | Apache Maven | 3.10.3 | Compilación, fijado con Maven Wrapper |
| 🥬 | MongoDB Atlas | M10 | Base operativa `wellmart`, Search y Vector Search. [Por qué Atlas](operacion-y-decisiones.md#d7--mongodb-atlas-para-la-memoria-y-el-conocimiento) |
| 🥬 | MongoDB Community Server | 9.0.8 | Laboratorio local |
| 🔎 | MongoDB Search (mongot) | 1.79.1 | `$search` y `$vectorSearch` en el laboratorio local |
| 🐘 | PostgreSQL | 18.7 | Pedidos de tienda y de e-commerce |
| ✨ | Claude Opus 5.5 | `claude-opus-5-5` | Modelo de lenguaje |
| 🧭 | Voyage AI | `voyage-4` y `voyage-4-nano` | El primero para `autoEmbed` en Atlas (conocimiento, títulos y memorias), el segundo para los vectores locales del laboratorio |
| 🦙 | llama.cpp | `server-b13151` | Ejecuta `voyage-4-nano` en Docker, sin llave de API |
| 🐳 | Docker Compose | — | Entorno local |

El `HEALTHCHECK` del [Dockerfile](../Dockerfile) ejecuta `GET http://127.0.0.1:8081/actuator/health/liveness` dentro del contenedor de la aplicación.

## 🗂 Estructura del repositorio

```text
.
├── 🐳 docker-compose.yml      MongoDB, mongot, Compass Web, PostgreSQL, fechas, embeddings y app
├── 🐳 Dockerfile · docker/    imagen Java 25 (jlink sobre Alpine), entrypoint del servicio app, mongod.conf y mongot.conf
├── 🔑 Plantilla de entorno    configuración de ejemplo para la copia privada
├── 📦 pom.xml · mvnw          proyecto Maven con wrapper
├── 📜 scripts/                arranque de Atlas, inicio de mongod, verificación y borrado en Community y Atlas aislados
├── 📘 docs/                   requerimientos, reglas, arquitectura e histórico (`historico/`)
├── 🎬 guided-demo/            guion de demostración, vistas de Compass Web, ficha, guías textuales y capturas
├── 🗄 data-models/            modelos de datos de PostgreSQL y de MongoDB
├── 📦 data-backup/            snapshots verificados (PostgreSQL y MongoDB) y guía de migración a Atlas
├── 📚 knowledge-base/         hechos, textos fuente y generador del corpus
├── 🧪 frontend-mockups/       maquetas estáticas de la dirección visual vigente (`v2/`)
├── 🧪 e2e-agent/              suite E2E portable del frontend v2 (M1–M9)
├── ☁ migration/              plan, herramientas, pruebas y resultados de la migración a Atlas
├── 🎨 branding/               guía de imagen corporativa
├── ☕ src/                    aplicación rag-mongodb-atlas-11labs
└── 💾 data/                   datos locales: mongo/, mongot/, postgres/ y embeddings/ (no se versionan)
```

| Carpeta | Contenido principal |
|---|---|
| 📘 [`docs/`](./) | [Documento base](wellmart-mongodb-rag-v1.docx) con los requerimientos RF-01 a RF-68, [reglas de las FAQs](reglas-faqs.md), [reglas de las políticas](reglas-politicas.md), el diagrama de arquitectura y la [matriz de trazabilidad](matriz-trazabilidad.md) |
| 🎬 [`guided-demo/`](../guided-demo/README.md) | [Demostraciones](../guided-demo/demos.md), [guion de la demostración](../guided-demo/guion-demo.md), [guías textuales](../guided-demo/guia-textual-ejecutiva.md) ([técnica](../guided-demo/guia-textual-tecnica.md)), [vistas de Compass Web](../guided-demo/compass-7d.md) y capturas |
| 🐘 [`data-models/postgresql-model/`](../data-models/postgresql-model/) | Esquema `retail`, datos sintéticos, rol de solo lectura, consultas del copiloto, verificación y actualización automática de fechas; todo explicado en [MODELO-DATOS-POSTGRESQL.md](../data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.md) |
| 🥬 [`data-models/mongodb-model/`](../data-models/mongodb-model/) | Colecciones, validadores, índices, consultas y pruebas de la [base de conocimiento](../data-models/mongodb-model/MODELO-DATOS-MONGODB.md), de la [memoria](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md) y de los [operadores](../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.md) |
| 📦 [`data-backup/`](../data-backup/README.md) | Snapshots verificados de PostgreSQL 18 y MongoDB Community, guías de restauración y [guía para migrar a Atlas](../data-backup/ATLAS-MIGRATION-GUIDE.md) |
| 🧪 [`frontend-mockups/`](../frontend-mockups/README.md) | Catálogo estático (`v2/`, incluye el concepto de voz). La aplicación usa el frontend v2 integrado en `src/main/resources/` |
| 🧪 [`e2e-agent/`](../e2e-agent/README.md) | Suite E2E portable con navegador real (`M1`–`M9`). El [preparador](../e2e-agent/scripts/preparar-corrida.mjs) expande 257 casos en `--sin-llm` o 278 en `--completo`. La [skill](../.agents/skills/wellmart-e2e-browser/SKILL.md) se ejecuta desde Antigravity, Codex, Claude Code, Kimi Code, Grok Build o Visual Studio |
| 📚 [`knowledge-base/`](../knowledge-base/README.md) | [Hoja de hechos](../knowledge-base/hechos-wellmart.md), fichas de producto, textos fuente y los scripts que generan y verifican los PDF |
| 🎨 [`branding/`](../branding/) | [BRANDING.md](../branding/BRANDING.md): colores, tipografía, componentes y variables CSS |
| ☕ [`src/main/resources/`](../src/main/resources/) | Configuración común y perfiles `atlas` y `local`, 55 PDF en `policies/` y 5 PDF en `faqs/` |
| ☕ [`src/main/java/`](../src/main/java/cloud/bigfito/rag/) | Paquete `cloud.bigfito.rag`, organizado por capas: `config`, `controller`, `service`, `repository` y `model` |

Consulta la [guía de operación y decisiones](operacion-y-decisiones.md) para
identificar el entorno, diagnosticar un fallo y detener el laboratorio. La
[auditoría documental de v1.1.0](historico/auditoria-documental/v1.1.0/DOCUMENTATION_AUDIT_REPORT.md)
distingue las pruebas repetidas de los resultados históricos. La
[auditoría de v1.2.0](historico/auditoria-documental/v1.2.0/DOCUMENTATION_AUDIT_REPORT.md)
revisa la documentación posterior a la Subfase B.

## 🚀 Puesta en marcha

La configuración ordinaria y el ensayo aislado sin LLM tienen condiciones distintas. Los ejemplos de laboratorio describen la configuración que espera cada herramienta. No reutilices accesos reales en el laboratorio ni guardes credenciales en el repositorio.

Para un ensayo nuevo sin LLM, sigue [Atlas M10 desde cero](#atlas-m10-desde-cero).

Si el M10 ya contiene los datos de Wellmart, ve a [Arranque con Atlas](#mongodb-atlas--entorno-operativo).
Si necesitas preparar PostgreSQL en un equipo nuevo, configura primero el archivo de entorno, levanta
`postgres` y sigue la [instalación de pedidos](#-datos-de-pedidos-en-postgresql) en una base vacía.

Los pasos siguientes preparan una **instalación nueva del laboratorio local** en Windows desde la raíz del
repositorio. Necesitas Docker Desktop con Compose, Java 25 (JDK), Python 3.13 para cargar el
corpus y PowerShell. El wrapper descarga Maven. Usa Node.js para las pruebas de JavaScript.
El primer uso requiere conexión para las descargas.

> [!WARNING]
> Si ya tienes datos, conserva tu archivo de entorno y tus carpetas de datos. Para reanudar una
> instalación preparada ve a [Cómo arrancar la aplicación](#-cómo-arrancar-la-aplicación).
> Compose fija el proyecto `rag-mongodb-atlas-11labs`. Antes de cargar o verificar, comprueba el
> proyecto, los puertos y las carpetas montadas. La carga sincroniza el corpus y elimina
> las FAQ y políticas ausentes del origen. Las pruebas de humo eliminan y vuelven a
> crear `wellmart_prueba`. Reserva esa base para pruebas desechables y evita ejecuciones
> simultáneas.

Compose requiere `MONGO_ROOT_USERNAME`, `MONGO_ROOT_PASSWORD`, `MONGOT_PASSWORD`, `POSTGRES_USER` y `POSTGRES_PASSWORD` para resolver la configuración.

1. **Prepara las variables.** En la raíz, el archivo privado de entorno lleva un punto seguido de `env`. Su plantilla añade el sufijo `.example`. Conserva toda configuración existente. Para crear solo una copia nueva usa PowerShell.

   ```powershell
   $destino = '.' + 'env'
   if (-not (Test-Path -LiteralPath $destino)) { Copy-Item -LiteralPath "${destino}.example" -Destination $destino }
   ```

   Reemplaza los valores de ejemplo en privado. Configura credenciales separadas para
   administración, aplicación (`MONGODB_URI` y `POSTGRES_COPILOT_PASSWORD`) y alta de
   operadores (`MONGODB_ALTA_URI`). RF-47 comprueba también `ANTHROPIC_API_KEY`. Mantén
   el archivo en privado. Los turnos con el modelo externo pueden generar cargos.

> [!TIP]
> **Arranque local más rápido:** restaura los snapshots precargados de PostgreSQL 18 y MongoDB Community siguiendo [data-backup/README.md](../data-backup/README.md) en lugar de ejecutar todos los scripts de esquema y carga de PDF desde cero.

2. **Levanta primero las bases y el servicio de embeddings.** **No** inicies `fechas` ni `app` todavía mientras PostgreSQL siga vacío (`app` usa el perfil `atlas` por omisión y `fechas` espera el esquema `retail`).

   ```powershell
   docker compose up -d --wait mongod mongot postgres embeddings compass
   ```

3. **Prepara PostgreSQL.** Sigue [Datos de pedidos](#-datos-de-pedidos-en-postgresql)
   para crear el esquema, cargar ambos conjuntos de datos y configurar el rol de lectura.
   Después inicia `fechas` para mantener al día las fechas de los pedidos recientes:

   ```powershell
   docker compose up -d --wait fechas
   ```

4. **Prepara MongoDB.** Sigue [Crear las colecciones](#-crear-las-colecciones-y-probarlas)
   hasta el final. Incluye los índices, las pruebas desechables, los usuarios y la carga
   de los PDF con sus vectores. Comprueba que los índices estén listos.
5. **Prepara el acceso.** Ejecuta el alta de operadores con los perfiles `local,seed` según
   [Acceso](#-acceso). Después ejecuta [Comprobar el entorno](#-comprobar-el-entorno)
   y corrige cualquier fallo antes de continuar.
6. **Verifica y arranca.** Ejecuta la app dockerizada en modo `local` o lánzala directo con Maven.
   Abre `http://127.0.0.1:8081/login` con un operador creado en el paso anterior.

   ```powershell
   .\mvnw.cmd verify
   # Opción A — Dockerizada (imagen delgada Java 25 con jlink)
   $env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait app
   # Opción B — Arranque directo con Maven en el equipo
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
   ```

> [!TIP]
> El primer arranque tarda cerca de minuto y medio, porque los datos viven en carpetas de
> Windows y no en volúmenes de Docker.

El primer arranque inicia el replica set `rs0` y crea el usuario root y `mongotUser` (rol
`searchCoordinator`). Si defines `MONGO_ADMIN_USERNAME` y `MONGO_ADMIN_PASSWORD`, también
crea ese administrador con `root` y `searchCoordinator`. Solo lo crea si no existe: cambiar
su contraseña en el archivo de entorno no la actualiza en la base. La verificación de estado de `mongod` ejecuta
[scripts/mongod-init.js](../scripts/mongod-init.js) una vez por contenedor. Después, solo
comprueba que el nodo siga siendo primario.

> [!IMPORTANT]
> Para cambiar la contraseña del usuario root, cámbiala primero en la base
> (`db.changeUserPassword`) y después en el archivo de entorno. Si solo cambia en el archivo de entorno, `mongod` queda
> en estado no saludable y la verificación de estado indica la causa.
>
> Para cambiar `MONGOT_PASSWORD`, cámbiala en el archivo de entorno, ejecuta `docker compose up -d` y después
> `docker compose restart mongot`. Sin el reinicio, `mongot` sigue usando la anterior y la
> búsqueda deja de actualizarse.

### Atlas M10 desde cero

Este recorrido de 32 pasos describe cómo preparar la instalación de prueba sin LLM (E03) a partir de los procedimientos del repositorio. Para una instalación ya preparada, usa el [arranque de Atlas](#mongodb-atlas--entorno-operativo). Limita cada sesión al destino de ensayo que te hayan autorizado. Ejecuta los comandos desde la raíz, uno por uno. Si ocurre un error, anota en qué paso te detuviste y comprueba el estado antes de reanudar.

#### Preparación y aislamiento

1. Reserva un M10 vacío y desechable para esta instalación sin LLM. Distingue aprovisionamiento (esquema y carga), alta (operadores) y aplicación (sesión). El script 07 corresponde a Community.
2. En cada consola del ensayo comprueba PowerShell 7.6.9 (`pwsh.exe`), modo de paso de argumentos `Windows` o `Standard` y Node local. Contrasta el eco de un argumento con espacios antes de usar los lanzadores.
3. Verifica JDK 25, Python 3.13, Node, mongosh, Docker con Compose autorizado, acceso a Atlas, los 60 PDF y las [dependencias de carga](../knowledge-base/README.md). Usa una copia inventariada.
4. Documenta responsable y alcance de los nueve controles antes de escribir. Registra revisión y copia, proyecto y región, compatibilidad vectorial, autorización de modelo y almacenamiento, tratamiento de texto sintético, IP temporal, destino SQL, segunda lectura con evidencia privada y exclusión de RF-33. Excluye del ensayo el borrado de RF-33, la actividad operativa y las llamadas al modelo. Usa datos ficticios.
5. Habilita autoescalado de almacenamiento, una IP concreta con caducidad, DNS SRV y TLS estricto sin conexión directa. Comprueba que la base `wellmart` del M10 reservado está vacía.
6. Configura [privilegios mínimos](../migration/MIGRATION-TO-ATLAS.md#34-seguridad-roles-de-privilegios-mínimos-y-usuarios-en-atlas-07-usuarios-y-rolesjs) para `wellmart_app`, `wellmart_alta` y una cuenta temporal distinta de aprovisionamiento. Excluye administradores y mantén `wellmart_pruebas` fuera de la base.
7. En la configuración privada de la copia fija `WELLMART_ATLAS_HOST` y la base. Deja vacías la contraseña de aplicación y la URI de alta. Inyecta secretos únicamente al proceso que los necesita. Exclúyelos de argumentos, capturas e informes.

#### Datos de pedidos

8. Aísla proyecto Compose, puertos y almacenamiento local vacío. Comprueba cero contenedores previos. Ejecuta `docker compose up -d --wait postgres` y valida el montaje y una sola fila para el destino SQL esperado. Exige también que `SELECT to_regnamespace('retail') IS NULL` devuelva verdadero.
9. Sigue [Datos de pedidos](#-datos-de-pedidos-en-postgresql) sin recreación. Aplica en orden `01-esquema.sql`, `02-datos-sinteticos.sql` y `02b-datos-volumen.sql`. Detente al primer error y exige código 0 en cada proceso.
10. Crea `wellmart_copilot` con `03-rol-solo-lectura.sql` para las 6 vistas SQL. Ejecuta `05-verificar-datos.sql`. Exige código 0 en ambos y 56 filas válidas de 56 (50 de pedidos y 6 de cobertura bilingüe), sin duplicados, inválidas, faltantes, imprevistas ni infracciones. Solo entonces ejecuta `docker compose up -d --wait --no-deps fechas` y comprueba su salud.

#### Colecciones, índices y corpus

11. Prueba sin conectar que una discordancia simulada del host esperado bloquea la conexión. El control del ensayo devolvió 11 antes de operar. Los códigos de estos controles pertenecen al ensayo.
12. Restaura el host. Exige destino confirmado, identidad autenticada igual a la de la URI y la cuenta autorizada, inventario vacío y salida 0. Un fallo de lectura no prueba que la base esté vacía.
13. Con la identidad temporal y mongosh por TLS fija `WELLMART_DB=wellmart`, `WELLMART_VECTOR_MODE=atlas_autoembed` y modelo `voyage-4`. Aplica [01](../data-models/mongodb-model/01-colecciones-e-indices.js) a `faq` y `policy`. Exige salida 0 antes de cada avance.
14. Aplica [04](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) a `session`, `session_event` y `customer_memory`. Excluye Search en eventos. No repitas cambios de validadores a ciegas.
15. Aplica [08](../data-models/mongodb-model/08-operadores-coleccion-e-indices.js) y comprueba `usuario` sin operadores.
16. Ejecuta `python knowledge-base\verificar_corpus.py`. Exige código 0. El rango de secciones por política no prueba el total cargado.
17. Confirma las seis colecciones vacías y contrasta host, base, identidad y modo de carga. Configura `CARGA_MONGODB_URI` en el proceso y `CARGA_EMBEDDINGS=atlas_autoembed` independientemente de Spring. Ejecuta una sola vez `python knowledge-base\carga\cargar_base_conocimiento.py`. Detente si la salida externa no es 0.
18. Renueva las comprobaciones de destino e identidad, ahora con 174 FAQ y 454 secciones (87 FAQ y 227 secciones por idioma). Ejecuta `python knowledge-base\carga\verificar_mongodb.py --skip-repeat`. Exige salida completa en 0, retirada de temporales, y en cada idioma 85 FAQ activas y 2 no vigentes, 215 secciones activas y 12 no vigentes de 55 políticas.
19. Cierra el inventario con seis colecciones y validadores, 15 índices regulares (incluidos los tres TTL) y siete Search o Vector Search en estado `READY` y `queryable`. Verifica origen y modelo, texto y vector en FAQ, políticas y títulos, vector en memoria y ninguno de búsqueda en eventos ni en `usuario`. Retira el acceso de preparación del proceso.

#### Alta, sesión y retirada

20. Prepara el JSON de [operadores sintéticos](#-acceso) fuera del árbol en almacenamiento privado temporal en memoria. Valida formato y longitudes.
21. Compila desde la raíz con `.\mvnw.cmd -DskipTests package`. Exige código 0 y un único JAR de aplicación en `target`. Asigna su ruta a `$jar` y la del JSON a `$archivoAlta`.
22. En una consola propia selecciona `SPRING_PROFILES_ACTIVE=atlas,seed` y `SPRING_CONFIG_LOCATION=classpath:/`. Proporciona al proceso las URI de aplicación y de alta por separado en `MONGODB_ATLAS_URI` y `MONGODB_ATLAS_ALTA_URI`. Define `WELLMART_ALTA_ARCHIVO` con la ruta de `$archivoAlta` y ejecuta `java.exe -jar $jar`. Comprueba salida, cuentas sin exponer hashes y cierre automático sin servidor web. Retira JSON y variables incluso tras fallo.
23. Inicia con [perfil ordinario](#mongodb-atlas--entorno-operativo), PostgreSQL de lectura, alta vacía y servidor limitado a `127.0.0.1`. Distingue `atlas-auto-embed` en Spring de `atlas_autoembed` en los scripts. Bloquea llamadas al proveedor y usa arranque directo sin credenciales reales del modelo. Abre `http://127.0.0.1:8081/login`, valida inicio, página principal y cierre de sesión. Detén la aplicación y verifica el puerto libre.
24. Comprueba la separación de alta, el rechazo de destino o TLS incorrectos y la degradación simulada RF-49. El ensayo de sesión excluye la conversación 23a–23e.
25. Verifica siete permisos con [identidades separadas](../migration/MIGRATION-TO-ATLAS.md) y filtros imposibles. Aplicación puede leer FAQ, pero debe rechazar borrar FAQ u operadores y listar índices Search de FAQ. Alta puede leer operadores y debe rechazar leer FAQ o borrar operadores. En el control de ensayo, intercambiar cuentas dio 14 antes de operar. Solo 21 prueba privilegio indebido. Un fallo de conexión es inconcluso.
26. Revisa por separado montaje, ejecución SQL, identidad de destino, inventario final, lecturas permitidas y acciones denegadas. Exige las seis evidencias.
27. Diagnostica cualquier salida externa 1. Si la transacción no está confirmada o falta salida, suspende escrituras y comprueba el inventario.
28. Concilia los recuentos de las seis colecciones. Corrige y prueba fuera de línea antes de autorizar la reanudación. Evita repetir esquema o carga.
29. Detén solo lo que iniciaste con `docker compose stop fechas postgres` y comprueba `docker compose ps` y el puerto 8081. Retira variables, JSON, cuentas temporales y regla IP. Conserva volúmenes, clientes, datos y clúster para su responsable.
30. Solicita una segunda lectura de las cuatro listas de aceptación. Distingue esa revisión de una segunda instalación efectiva.
31. Consulta la [matriz de trazabilidad](matriz-trazabilidad.md) para ubicar requisitos y pruebas. Acredita la ejecución con resultados observados.
32. Registra las siete dependencias de cierre (destino, permisos de uso, segunda lectura, alta y sesión, exclusiones, retirada y controles SQL e identidades) y comunica los recursos restantes al responsable. La instalación acreditada cubre solo el ensayo sin LLM y la retirada de accesos.

**Recuperación.** Ante un host o índice inesperado, detén la carga y compara el destino efectivo, la definición y el estado del índice. Si falla SQL, identifica la última operación aplicada antes de continuar. Ante un fallo de alta revisa perfil, identidad, permisos y cuentas ya existentes. Si falla el inicio comprueba la URI de alta vacía, el host, TLS y las variables por proceso. No recrees el esquema ni repitas una sincronización para diagnosticar. Para revertir tras nuevas escrituras, sigue la [conciliación previa](../migration/MIGRATION-TO-ATLAS.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios). La recuperación simulada y las 51 pruebas aisladas son controles separados del ensayo real.

### ✅ Comprobar el entorno

RF-47 verifica los servicios locales de Compose. No comprueba el clúster de Atlas. Antes de ejecutarlo, confirma que las pruebas 03, 06 y 09 pueden borrar la base
desechable `wellmart_prueba` al inicio y al final. Si has configurado `WELLMART_PRUEBA_DB`
en el contenedor, comprueba que identifique exclusivamente una base desechable. Detente
ante cualquier duda. Ejecuta el verificador desde la raíz y sin otra prueba de integración
en curso.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1
```

El script lee el archivo de entorno sin imprimir secretos y revisa, en este orden: variables obligatorias,
los cinco servicios sanos, colecciones y conteos (174 FAQs y 454 secciones, 87 y 227 por idioma), validadores,
índices normales y de búsqueda `READY`, usuarios y roles, pruebas de humo 03/06/09 en
`wellmart_prueba`, esquema y vistas de PostgreSQL, privilegios de `wellmart_copilot`, las 50
reglas de pedidos que el script aún exige, fechas al día y embeddings con 2048 dimensiones.
`05-verificar-datos.sql` emite 56 reglas; las 6 adicionales cubren las columnas `_en`. Las pruebas de humo y las reglas usan
copias temporales de los archivos actuales del repositorio, eliminadas al terminar incluso si
una etapa falla. El script termina con código 0 solo si todo pasa; si algo falla, indica etapa
y corrección y termina con código distinto de cero.

Puedes simular fallos sin apagar servicios. Las etapas previas al fallo simulado se
ejecutan normalmente, incluidas las pruebas de humo si el proceso llega a ellas.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -VariableVacia MONGOT_PASSWORD
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -VariableVacia ANTHROPIC_API_KEY
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -ServicioInexistente servicio_que_no_existe
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -IndiceExtra indice_que_no_existe
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -PuertoVectores 1
```

Las pruebas complementarias de seguridad y coherencia son `SeguridadRf09IT`,
`CatalogoRf35IT` y `ReglasPedidosRf45IT`. Revisa los requerimientos y los efectos de cada perfil en
[Cómo ejecutar las suites de pruebas](#-cómo-ejecutar-las-suites-de-pruebas).

### 🗑 Eliminar los datos de un cliente

**Procedimiento de borrado RF-33.** Comprueba primero la [guía de borrado](rf-33-borrado.md) y el [índice de evidencia](historico/evidencia-cierre/rf33/README.md). Clientes y pedidos están en PostgreSQL (solo lectura mediante 6 vistas SQL); las cuentas de operadores están en la colección `usuario` de MongoDB y quedan fuera del alcance del borrado.

Elige explícitamente `-Perfil local` o `-Perfil atlas`. El perfil de Spring no selecciona el destino del script. Revisa host, base, cliente y permisos antes de confirmar. En local, comprueba la instalación de Docker Desktop y su ejecutable en `%LOCALAPPDATA%\Programs\DockerDesktop\resources\bin`. El identificador del cliente debe ser un entero positivo. Verifica el recuento antes de cualquier cambio. En una copia que incorpore el procedimiento revisado, consulta los parámetros desde la raíz con `Get-Help .\scripts\eliminar-datos-cliente.ps1 -Full`. Si falta el perfil o la identidad, detente.

Para eliminar datos, el procedimiento exige siempre
`-Identidad` con una cuenta restringida: el comando anterior sin identidad termina con código 1
sin tocar nada. El conteo informa del estado sin confirmar una eliminación.

Ejemplo de conteo en un laboratorio desechable que ya incorpore la revisión. No continúes si la ayuda del script no muestra los parámetros indicados.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\eliminar-datos-cliente.ps1 -Perfil local -ClienteId 930001 -Identidad wellmart_app
```

El borrado es transaccional. Para una eliminación autorizada, `-Confirmar` debe coincidir exactamente con el cliente y la identidad debe seguir restringida. No presupongas que la confirmación pide otra intervención. El borrado de los documentos y la comprobación posterior del índice son etapas distintas. Conversaciones anónimas, eventos huérfanos, copias, registros y textos enviados al proveedor quedan fuera del alcance.

Distingue conteo, confirmación y solo verificación. El modo de
solo verificación, `-SoloVerificar`, no borra nada: comprueba índices y recuentos y **registra su
resultado en el comprobante** de la operación anterior. `-LiberarBloqueo` libera un cerrojo
retenido una vez verificado.

El alcance son las tres colecciones de memoria (`session`, `session_event` y `customer_memory`),
con los límites de titularidad documentados. La colección `usuario`, con las cuentas de
operadores, queda excluida, y PostgreSQL tampoco se toca: el copiloto solo tiene acceso de
lectura sobre 6 vistas SQL de datos comerciales. El borrado toma un cerrojo por cliente en `session_event` y
excluye a los escritores de la aplicación mientras dure; el resultado se anota en un comprobante.
El recuento de documentos eliminados puede ser **cero** aunque el protocolo haya escrito su
cerrojo.

Los cinco códigos de salida describen el **resultado**, no el estado del cerrojo por sí solos:
**0** conteo, eliminación verificada con el cerrojo liberado, verificación correcta o liberación
correcta —el conteo solo **informa** del estado del cerrojo, no lo cambia—; **1** petición,
destino, identidad o comprobante rechazados, sin escribir nada; **2** no confirmado
—`no_confirmado`, `concurrencia`, `propiedad_ajena`, `propiedad_incierta`, `bloqueado_por_otra`
o `colision_coordinacion`—, sin borrar nada y con el cerrojo propio liberado; **3** borrado
confirmado con la verificación o la liberación pendientes; y **4** resultado incierto, respuesta
ausente, ajena o contradictoria tras empezar a borrar.

El estado del cerrojo depende del **modo de operación** y del **contexto**, y hay que
comprobarlo, no deducirlo del código. Como regla ordinaria, en **3** y en **4** el cerrojo queda
**retenido** y el acceso a los datos del cliente permanece bloqueado hasta que se resuelva el problema. La **excepción documentada es el
paso 12**: con `memory_autoembed_index` retirado, `-SoloVerificar` dio código **3** con el
comprobante en `verificacion_pendiente` y el **cerrojo liberado**. En ese paso, un código distinto
de 3, o un código 3 sin verificación nueva de este intento, o con otra causa además del índice de
memoria, o **con el cerrojo no liberado**, es condición de **parada**.

En 3 y 4 **no se repite el borrado**: primero `-SoloVerificar`. `-LiberarBloqueo` solo procede
cuando la verificación requerida queda satisfactoria **y el cerrojo sigue efectivamente retenido**.
Si el cerrojo ya está liberado, como en el paso 12, no se ordena ninguna liberación. Si el cerrojo sigue
retenido por la operación anterior, un nuevo
`-Confirmar` termina en `bloqueado_por_otra`, código 2, antes de capturar.

El archivo `05-consultas-memoria.js` reúne funciones de coordinación y borrado para ambos perfiles.
Las consultas vectoriales locales de ese archivo dependen de los índices del laboratorio.

Existen perfiles `local` y `atlas`. Se comprobó Community en un laboratorio aislado. El ensayo del 16 de diciembre de 2026 usó un M10 con base desechable e identidad temporal.
**Ningún ensayo acredita ni autoriza un borrado en la base operativa.** En el [recuento de 8H](../migration/8H-VERIFICACION.md#controles-de-servicio-y-aislamiento) en Atlas solo
se contaron documentos. La eliminación se ensayó en una copia desechable.

**Ensayo del M10.** El borrado de A devolvió código 0 y preservó los registros de B.
Los índices quedaron en `ok`. La repetición eliminó cero documentos adicionales.
La verificación por separado devolvió código 0. En el paso 12 se observó el código 3 con
`verificacion_pendiente` y cerrojo liberado. La conciliación final indicó `limpio`.

**Revisión posterior.** La comparación de los agregados con el inventario del índice retirado se hizo después del ensayo. Una búsqueda vacía por sí sola no acredita la retirada.

**Comprobado solo con dobles.** La espera de 10 segundos para el comando de solo verificación, las comprobaciones `Confirm-Rf33Paso12*` y el formato
`confirmacion-paso12.json` se probaron con dobles. En el M10 el comando usó 120 segundos de espera.

### 🧪 Evaluación

El conjunto de RF-41 se define en [`preguntas.json`](../src/test/resources/evaluacion/preguntas.json).
Los [resultados de pruebas](#-resultados-de-pruebas) separan la recuperación de fuentes,
la simulación y la evaluación con Claude.

`fuentesEsperadas` contiene grupos: basta citar una fuente de cada grupo, y cuando hay datos o reglas
de distinto tipo se exige una fuente de cada grupo correspondiente. Una integración comprueba que
cada grupo documental tenga al menos una fuente enviada al modelo. Recall@3 es la proporción de
preguntas donde cada grupo tiene alguna fuente entre las tres primeras. MRR es el promedio, por
pregunta y grupo, de `1 / mejor_posición_del_grupo`; un grupo ausente pone la pregunta a cero.
Las preguntas sin fuente documental quedan fuera de esos promedios y se marcan «No aplica».

La [lista de preguntas en español de México](preguntas-de-prueba.md) y su [versión en inglés](preguntas-de-prueba.en.md) comparten los identificadores, las citas, las herramientas y los criterios de evaluación de `preguntas.json`. Actualiza el texto en inglés por identificador en `src/test/resources/evaluacion/preguntas.en.json`. Las pruebas comparan cada documento completo con el texto generado. Para regenerar ambos archivos, ejecuta el siguiente comando.

```powershell
.\mvnw.cmd test-compile exec:java "-Dexec.mainClass=cloud.bigfito.rag.evaluacion.DocumentoPreguntas" "-Dexec.classpathScope=test"
```

El perfil `evaluacion` ofrece cuatro modos. Ejecuta solo el que necesites.

- `recuperacion` mide Recall@3 y MRR sin llamar a Claude. Es el modo predeterminado.
- `simulado` recorre el flujo del copiloto, las herramientas y el juez con respuestas simuladas.
- `real` requiere identificar los casos o confirmar la corrida completa. Antes de empezar,
  muestra las solicitudes previstas y el costo estimado.
- `rejuzgar` pide al juez que evalúe de nuevo las respuestas guardadas de la última corrida real.

Para repetir la evaluación local sin llamadas a Claude, usa una copia de laboratorio aislada.
Comprueba que no haya un perfil de Atlas ni una URI remota en el entorno del proceso.
Los casos de memoria pueden escribir datos de prueba. Ejecuta los dos modos por separado.

```powershell
.\mvnw.cmd -Pevaluacion verify
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=simulado" verify
```

**Evaluación aislada en Atlas.** Usa una copia sin el archivo de entorno de la aplicación y un proceso
separado. El [evaluador](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionSpringConfig.java)
selecciona exclusivamente `wellmart_rf41` con el perfil `atlas`. Antes de preparar los datos
comprueba que la base esté vacía y que la cuenta temporal del mismo nombre tenga permisos
solo en ella. Prepara el corpus sintético, los índices de búsqueda, las colecciones de memoria
y el acceso de lectura a los pedidos de laboratorio. El perfil normal de la aplicación
conserva su destino `wellmart`.

Para RF-41 selecciona explícitamente `SPRING_PROFILES_ACTIVE=atlas` y proporciona
`RF41_ATLAS_HOST` al proceso. Inyecta en memoria `MONGODB_ATLAS_URI` con la cuenta de prueba,
sin nombre de base en la ruta y con las opciones `/?authSource=admin&tls=true`.
Mantén fuera de ese proceso `WELLMART_ATLAS_HOST` y las credenciales operativas de MongoDB.
Los casos Q20 y Q21 preparan una preferencia y un resumen con identificadores sintéticos fijos.
En Atlas se guarda el texto para que lo vectorice el índice. El umbral de memoria es 0,68.
En el laboratorio local se mantiene la generación de vectores en la aplicación.
Comprueba primero ambos casos en modo simulado y revisa sus aciertos y citas.
La selección parcial queda como `incompleto` en el resultado global. Al terminar,
retira exclusivamente los recursos temporales de la evaluación.

```powershell
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=simulado" "-Devaluacion.ids=Q20,Q21" verify
```

> [!WARNING]
> Los modos `real` y `rejuzgar` generan cargos. El límite se aplica al costo estimado.
> Cada ejemplo es independiente. Ejecuta solo el que corresponda al presupuesto autorizado.

```powershell
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=real" "-Devaluacion.ids=Q01" "-Devaluacion.limiteCosto=0.50" verify
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=real" "-Devaluacion.completa=true" "-Devaluacion.limiteCosto=6.50" verify
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=rejuzgar" "-Devaluacion.completa=true" "-Devaluacion.limiteCosto=2.70" verify
```

El modo `real` guarda las entradas del juez en `target/evaluacion/real-entradas-juez.json`.
El modo `rejuzgar` las reutiliza sin llamar al copiloto ni operar MongoDB. También acepta
`-Devaluacion.ids=…` y exige el límite de costo. Solo los hallazgos graves hacen fallar una
pregunta. El criterio estricto descuenta también los aciertos con observaciones leves.
Una corrida completa requiere **al menos 27 aciertos de 30** y ningún fallo en los grupos
de escalamiento, sin respuesta en las fuentes, documentos no vigentes y acciones no permitidas.

Los informes quedan en `target/evaluacion/`, en JSON y Markdown, con citas, herramientas, posición,
duración, tokens, costo y cinco veredictos para revisión manual. Ambos formatos incluyen el total de
frases juzgadas, el porcentaje respaldado y el desglose por cada veredicto. Las dependencias omitibles se leen
de `configuracion.json`, actualmente sin omisiones. Q22 y Q23 también comprueban los motivos
`cargo_desconocido` y `reaccion_salud`; en las demás preguntas, un escalamiento inesperado queda anotado
sin cambiar el acierto. Q20 y Q21 cargan memorias para los clientes de prueba 930041 y 930042, esperan su recuperación y las
borran por identificador al terminar. Cualquier omisión o salida ilegible del juez deja el resultado
**incompleto**, no aprobado.
El permiso para acceder al clúster no autoriza llamadas al proveedor.
El juez usa Claude Opus 5.5 con esfuerzo bajo;
modelo, precios y fecha de consulta están en `src/test/resources/evaluacion/configuracion.json`.

## 🔌 Servicios y conexiones

El [lanzador de Atlas](../scripts/iniciar-atlas.ps1) inicia únicamente `postgres` y `fechas` en Compose.
El laboratorio local añade `embeddings`, `mongod`, `mongot` y la inicialización `mongo-secrets`.
Compass Web es opcional y consulta el MongoDB del laboratorio.

| | Servicio | Imagen | Acceso desde el host |
|:-:|---|---|---|
| 🥬 | `mongod` | `mongodb/mongodb-community-server:9.0.8-ubi9` | `127.0.0.1:27017` |
| 🔎 | `mongot` | `mongodb/mongodb-community-search:1.79.1` | métricas en `127.0.0.1:9946` |
| 🧭 | `compass` | `haohanyang/compass-web:0.5.2` (no oficial) | `http://127.0.0.1:8080` |
| 🐘 | `postgres` | `postgres:18.7` | `127.0.0.1:5432` |
| 🧮 | `embeddings` | `ghcr.io/ggml-org/llama.cpp:server-b13151` | `http://127.0.0.1:8082` |
| 🔐 | `mongo-secrets` | igual que `mongod`; se ejecuta una vez | — |
| 📅 | `fechas` | igual que `postgres`; revisa cada hora | — |

**MongoDB Community.** Ejemplo de conexión administrativa con mongosh en el laboratorio.

```text
mongosh --host 127.0.0.1 --port 27017 --authenticationDatabase admin --username admin --password
```

La aplicación entra con su propio usuario, `wellmart_app`:

```text
Base wellmart · usuario wellmart_app · host 127.0.0.1 · puerto 27017 · authSource=admin · directConnection=true
```

Usa `directConnection=true`: el miembro del replica set se anuncia como `mongod:27017`, un
nombre que solo existe dentro de la red de Docker.

**PostgreSQL:**

```text
psql -h 127.0.0.1 -p 5432 -U wellmart -d wellmart -W
```

La base, el usuario y la contraseña salen de `POSTGRES_DB`, `POSTGRES_USER` y
`POSTGRES_PASSWORD` en el archivo de entorno. Solo se usan la primera vez que arranca con la carpeta
`data/postgres` vacía: cambiarlos después no modifica la base existente.

### 🧮 Embeddings en local

El servicio `embeddings` calcula vectores con **`voyage-4-nano`** en tu equipo sin llave de API.
En el laboratorio vectoriza FAQ, políticas, títulos de conversación y memorias del cliente.
En el perfil `atlas`, Atlas genera todos esos vectores con **`voyage-4`** mediante `autoEmbed`,
tanto para los documentos como para las consultas. La aplicación prescinde del servicio local.

1. Levanta el servicio. La primera vez descarga el modelo, de 374 MB, a `./data/embeddings`:

   ```powershell
   docker compose up -d --wait embeddings
   ```

2. Pide un vector:

   ```powershell
   $consulta = @{ model = 'voyage-4-nano'; input = @('Represent the query for retrieving supporting documents: plazo de devolucion') }
   $respuesta = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8082/v1/embeddings' -ContentType 'application/json' -Body ($consulta | ConvertTo-Json -Compress)
   $respuesta.data[0].embedding.Count
   ```

Tres cosas que la aplicación debe hacer al usarlo:

1. ✂ **Recortar a 1024.** El servidor entrega 2048 dimensiones. Se toman las primeras 1024 y
   se vuelve a normalizar el vector, como indica la ficha del modelo.
2. 🏷 **Agregar el prefijo.** Una pregunta empieza con
   `Represent the query for retrieving supporting documents: ` y un documento, con
   `Represent the document for retrieval: `.
3. 🔤 **Normalizar el texto a Unicode NFC** antes de enviarlo.

> [!NOTE]
> El [verificador de MongoDB](../knowledge-base/carga/verificar_mongodb.py) usa un conjunto
> propio de búsquedas sobre las FAQ y las secciones vigentes. Consulta sus
> [resultados y los de RF-41](#-resultados-de-pruebas) por separado.

## 🛒 Datos de pedidos en PostgreSQL

<p align="center">
  <img src="img/modelo-postgresql.png" alt="Diagrama del modelo relacional de pedidos" width="85%">
</p>

El esquema `retail` tiene 12 tablas. Once son de negocio: países, tiendas, categorías,
productos, precios por país, clientes, direcciones, pedidos, líneas, pagos y devoluciones. La
otra, `control_fechas`, es auxiliar y el diagrama no la dibuja. Los datos son sintéticos:

- 🎯 **35 pedidos curados** (`WM-0001` a `WM-0035`), que son los casos de demostración.
- 📈 **Un volumen determinista** hasta llegar a 200 clientes y 1,000 pedidos en 7 países.
- 🔒 **Un rol de solo lectura**, `wellmart_copilot`, que solo puede leer vistas.

Para una instalación nueva, usa los nombres de la base de datos y del usuario de la plantilla de entorno. Los ejemplos
de alta muestran marcadores. Mantén las contraseñas fuera del historial de comandos,
las capturas y los registros. Antes de ejecutar cada paso confirma el destino.

1. Copia los scripts al contenedor:

   ```powershell
   docker compose cp data-models/postgresql-model postgres:/tmp/modelo
   ```

2. Crea el esquema:

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/01-esquema.sql
   ```

3. Carga los catálogos y los pedidos curados:

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/02-datos-sinteticos.sql
   ```

4. Genera el volumen:

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/02b-datos-volumen.sql
   ```

5. Crea el rol de solo lectura, con una contraseña tuya. Es la misma que va en
   `POSTGRES_COPILOT_PASSWORD` del archivo de entorno. Este bloque usa entrada estándar sin mostrar la contraseña ni pasarla como argumento.

   ```powershell
   $rolSeguro = Read-Host 'Contraseña privada de wellmart_copilot' -AsSecureString
   $rolCredencial = [PSCredential]::new('wellmart_copilot', $rolSeguro)
   $procesoSql = $null
   try {
     $rolTexto = $rolCredencial.GetNetworkCredential().Password
     if ([string]::IsNullOrEmpty($rolTexto) -or $rolTexto -match '[\r\n]') { throw 'Usa un valor privado de una línea.' }
     $rolEscapado = $rolTexto.Replace('\','\\').Replace("'", "''")
     $inicioSql = [Diagnostics.ProcessStartInfo]::new()
     $inicioSql.FileName = (Get-Command docker.exe -CommandType Application).Source
     $inicioSql.Arguments = 'compose exec -T postgres psql -U wellmart -d wellmart -v ON_ERROR_STOP=1'
     $inicioSql.UseShellExecute = $false
     $inicioSql.RedirectStandardInput = $true
     $procesoSql = [Diagnostics.Process]::Start($inicioSql)
     $procesoSql.StandardInput.WriteLine("\set copilot_password '$rolEscapado'")
     $procesoSql.StandardInput.WriteLine('\ir /tmp/modelo/03-rol-solo-lectura.sql')
     $procesoSql.StandardInput.Close()
     $procesoSql.WaitForExit()
     if ($procesoSql.ExitCode -ne 0) { throw 'No se pudo crear el rol wellmart_copilot.' }
   }
   finally {
     if ($null -ne $procesoSql) { $procesoSql.Dispose() }
     $inicioSql = $null
     $rolEscapado = $null
     $rolTexto = $null
     $rolCredencial = $null
     $rolSeguro.Dispose()
   }
   ```

6. Verifica los datos. Las 56 reglas deben dar `0`:

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/05-verificar-datos.sql
   ```

> [!CAUTION]
> `01-esquema.sql` borra el esquema `retail` y lo vuelve a crear. Si ya hay pedidos cargados,
> se detiene; para borrarlos y empezar de nuevo, agrega `-v recrear_esquema=si`. Después de
> ejecutarlo hay que repetir los pasos 3 a 5.

> [!NOTE]
> Las fechas de los pedidos recientes se actualizan solas. El servicio `fechas` corre
> [`06-actualizar-fechas.sql`](../data-models/postgresql-model/06-actualizar-fechas.sql) al
> levantar el stack y después cada hora: adelanta al día actual, en la zona de la Ciudad de
> México, los pedidos de los últimos 60 días. No toca los anteriores ni pasa del
> `2027-05-31`. Si la base todavía está vacía, espera sin error.

## 🥬 Modelo de datos en MongoDB

La base `wellmart` tiene seis colecciones. Dos guardan la **base de conocimiento**; tres, la
**memoria** del copiloto, y una, los **operadores** que inician sesión.

| | Colección | Un documento es | Para qué |
|:-:|---|---|---|
| ❓ | `faq` | Una pregunta frecuente | Responder dudas habituales |
| 📜 | `policy` | Una sección de una política | Respaldar cada respuesta con su regla |
| 💬 | `session` | Una conversación | Recordar la conversación en curso |
| 🧾 | `session_event` | Un mensaje, respuesta o resultado de herramienta | La bitácora de la conversación |
| 🧠 | `customer_memory` | Algo que se recuerda de un cliente | Conservar datos útiles entre conversaciones |
| 🔐 | `usuario` | Un operador | Iniciar sesión |

### 📚 Base de conocimiento

<p align="center">
  <img src="img/modelo-mongodb.png" alt="Diagrama de las colecciones faq y policy" width="75%">
</p>

Cada documento guarda el texto en `content` y sus metadatos en `metadata`. En Atlas,
`autoEmbed` indexa `content` con `voyage-4` y recibe el texto de la consulta en `query.text`.
En Community, la carga guarda un vector de 1024 dimensiones generado con `voyage-4-nano`
y la aplicación envía el vector de la consulta en `queryVector`.

Los catálogos ofrecen tres tipos de búsqueda.

1. 🔤 **Texto**, con `$search` en `faq_search_index` y `policy_search_index`: `lucene.spanish` por defecto y `multi.en` con `lucene.english`. Toda consulta filtra `metadata.locale`.
2. 🧭 **Semántica**, con `$vectorSearch`: encuentra por significado, aunque cambien las palabras.
3. 🔀 **Híbrida**, con `$rankFusion`: combina las dos. Es la opción predeterminada.

Las tres dejan fuera los documentos no vigentes. El detalle está en
[MODELO-DATOS-MONGODB.md](../data-models/mongodb-model/MODELO-DATOS-MONGODB.md).

### 🧠 Memoria

<p align="center">
  <img src="img/modelo-memoria.png" alt="Diagrama de las colecciones de memoria y de operadores" width="75%">
</p>

1. 💬 **Conversación en curso.** `session_event` es una bitácora a la que solo se agregan
   eventos: el contenido de un evento nunca cambia. Caduca sola 30 días después del último
   mensaje. Cada respuesta guarda su rastro: pasos, fuentes consultadas y citadas.
2. 🧠 **Memoria del cliente.** El copiloto propone qué recordar y **el operador lo aprueba**.
   Se recupera por significado, filtrando siempre por el cliente, y caduca a los 12 meses sin
   uso.
3. 🔒 **Privacidad.** El filtro de memoria del cliente revisa los textos propuestos antes de
   guardarlos y el operador confirma la decisión. Las herramientas omiten datos de contacto.
   El hilo conserva lo escrito por el operador. No introduzcas datos personales, de salud o
   de pago en la consulta.

El detalle está en
[MODELO-MEMORIA-MONGODB.md](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md).

### 🔐 Operadores

La colección `usuario` guarda el nombre de usuario de cada operador, el hash BCrypt de su
contraseña y el nombre que se muestra en pantalla. La contraseña nunca se guarda, y la
aplicación solo puede leer esta colección.

Su relación con la memoria aparece en el diagrama de arriba. El detalle está en
[MODELO-OPERADORES-MONGODB.md](../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.md).

### ▶ Crear las colecciones y probarlas

Estos pasos corresponden al **laboratorio local**. Para Atlas, consulta el [plan de migración](../migration/MIGRATION-TO-ATLAS.md).
Con `mongod` y `mongot` levantados, reserva `wellmart_prueba` para los pasos 5 a 7.
Cada script informa su propio total. Continúa solo si termina con el mensaje
`Todas las comprobaciones pasaron`.

1. Copia los scripts al contenedor:

   ```powershell
   docker compose cp data-models/mongodb-model mongod:/tmp/modelo-mongo
   ```

2. Crea las colecciones y los índices de la base de conocimiento:

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 01-colecciones-e-indices.js'
   ```

3. Crea las de la memoria:

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 04-memoria-colecciones-e-indices.js'
   ```

4. Crea la colección de los operadores:

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 08-operadores-coleccion-e-indices.js'
   ```

5. Prueba los índices y las búsquedas de la base de conocimiento.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 03-prueba-indices.js'
   ```

6. Prueba la memoria de conversación y del cliente.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 06-prueba-memoria.js'
   ```

7. Prueba la colección de operadores.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 09-prueba-operadores.js'
   ```

8. Crea los usuarios locales de MongoDB con contraseñas distintas. Usa la de `wellmart_app`
   en `MONGODB_URI` y la de `wellmart_alta` en `MONGODB_ALTA_URI`. Los marcadores del
   comando representan valores privados. Evita escribirlos en el historial de la terminal.

   ```powershell
   docker compose exec -e WELLMART_APP_PASSWORD="<contraseña>" -e WELLMART_PRUEBAS_PASSWORD="<otra contraseña>" -e WELLMART_ALTA_PASSWORD="<otra más>" mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 07-usuarios-y-roles.js'
   ```

9. Confirma el destino antes de cargar. El [ejecutor de mongosh](../knowledge-base/carga/mongosh_runner.py)
   elige la conexión independientemente del perfil de Spring. Para este recorrido, comprueba
   que el proceso no tenga definidas `CARGA_MONGODB_URI`, `WELLMART_DB`,
   `CARGA_EMBEDDINGS` ni `WELLMART_VECTOR_MODE`. El destino predeterminado es `wellmart`
   en el contenedor `mongod`. La carga reemplaza FAQ y políticas y elimina documentos ausentes
   del corpus. Para verificar una carga existente sin repetirla, consulta la
   [guía del verificador](../knowledge-base/README.md) y utiliza `--skip-repeat`.

   Carga la base de conocimiento: 174 FAQs y 454 secciones de políticas, con sus vectores
   (87 FAQs y 227 secciones por idioma). Necesita el servicio `embeddings` levantado:

   ```powershell
   python knowledge-base\carga\cargar_base_conocimiento.py
   ```

> [!TIP]
> Las tres pruebas trabajan en una base desechable, `wellmart_prueba`, y la borran al terminar.
> No tocan la base `wellmart`. Pueden ejecutarse con el usuario `wellmart_pruebas`, que solo
> tiene permisos sobre esa base.

El detalle de la carga está en [knowledge-base/README.md](../knowledge-base/README.md).

## 📚 Corpus de políticas y FAQs

Todo el contenido es sintético y propio de Wellmart. Sale de una sola
[hoja de hechos](../knowledge-base/hechos-wellmart.md), que también respetan los datos de
PostgreSQL: tarifas de envío, umbrales, plazos y promociones coinciden en los dos lados.

| | Documentos | Cantidad | Ubicación |
|:-:|---|---|---|
| 📜 | Políticas | 55 PDF: 52 vigentes y 3 de prueba (sustituida, en revisión y vencida) | [`src/main/resources/policies/`](../src/main/resources/policies/) |
| ❓ | Preguntas frecuentes | 5 PDF con 87 preguntas | [`src/main/resources/faqs/`](../src/main/resources/faqs/) |
| 🧾 | Textos fuente en español | 60 archivos de texto editables | [`knowledge-base/fuentes/`](../knowledge-base/fuentes/) |
| 🌐 | Textos fuente en inglés | 60 archivos homólogos: 87 FAQs y 55 políticas / 227 secciones | [`knowledge-base/fuentes-en/`](../knowledge-base/fuentes-en/) |

Cada política lleva un encabezado con 23 metadatos y secciones numeradas; cada FAQ es un
bloque con una sola intención y la política que la respalda. La carga guarda cada sección y
cada FAQ como un documento independiente en MongoDB.

Para cambiar el corpus se edita el texto fuente, nunca el PDF. Con Java 25 y Python 3.13:

1. Edita el archivo en `knowledge-base/fuentes/` y su homólogo en `knowledge-base/fuentes-en/`. Comprueba la paridad con `python knowledge-base\verificar_paridad_en.py`.
2. Regenera los PDF:

   ```powershell
   python knowledge-base\generar_pdfs.py
   ```

3. Verifica el corpus completo:

   ```powershell
   python knowledge-base\verificar_corpus.py
   ```

4. Comprueba el [destino de la carga](#-crear-las-colecciones-y-probarlas) antes de sincronizar MongoDB. Se reemplazan las FAQ y las políticas y se eliminan los documentos que falten en el corpus.

   ```powershell
   python knowledge-base\carga\cargar_base_conocimiento.py
   ```

La primera ejecución descarga Apache PDFBox 3.0.4 de Maven Central a
`knowledge-base/.tools/`, que no se versiona.

## 🎨 Imagen de marca

<p align="center">
  <img src="img/paleta.svg" alt="Paleta de Wellmart ROC: verde hoja, salvia, terracota y neutros cálidos" width="100%">
</p>

La interfaz sigue [BRANDING.md](../branding/BRANDING.md) versión 1.3: una identidad cálida y botánica, solo
en modo claro, con CSS propio, 175 variables en `wellmart.css` y 6 ampliaciones en `base.css`. En escritorio la navegación es un carril verde de 80 px.

1. 🟢 **Verde hoja** para la identidad y la acción principal de cada pantalla.
2. 🫒 **Salvia** para organizar la información y las fuentes citadas.
3. 🟤 **Terracota** como acento, en dosis pequeñas.
4. 🏷 Cada estado de pedido, pago o devolución se muestra con **color, icono y texto**.
5. ♿ Todas las combinaciones de color cumplen **WCAG 2.2 AA**.

## ☕ Aplicación rag-mongodb-atlas-11labs

Proyecto Maven en la raíz: `cloud.bigfito:rag-mongodb-atlas-11labs`, paquete base `cloud.bigfito.rag`.

### 🎯 El turno sobre la base de conocimiento

En `/home`, identifica al cliente y pulsa **Conectar agente** antes de escribir. La selección habilita el botón sin iniciar la conversación. El servidor confirma al cliente antes del saludo, de cada turno y del inicio de ElevenAgents. Los hilos históricos sin cliente quedan en solo lectura. Puedes visitar otras
pantallas y volver al chat sin perder la conexión. Al arrancar, la aplicación lee
[`identidad-agente.md`](../src/main/resources/prompts/identidad-agente.md) y
[`instrucciones-sistema.txt`](../src/main/resources/prompts/instrucciones-sistema.txt).
La identidad y las reglas comunes encabezan el mensaje de sistema desde el saludo y se
envían de nuevo en las consultas al modelo y en la despedida. Prevalecen las instrucciones
del sistema. El bloque que comienza en `=== REGLAS PARA CONSULTAS ===` se reserva para
las consultas. El saludo y la despedida se piden en texto plano. Para aplicar cambios en
estos archivos hay que reiniciar la aplicación con los recursos actualizados.

- 🖥 **Chat en `/home`**. Enter envía la pregunta y Mayús+Enter inserta una línea.
  El chat usa búsqueda híbrida y ofrece reintentar por texto si fallan los vectores.
  Con JavaScript se mantiene la posición de lectura y aparece «Nueva respuesta» cuando
  el operador está leyendo más arriba. Sin JavaScript, el formulario recarga la página.
  El operador puede copiar la respuesta y consultar el fragmento oficial de cada cita.
  Las tipografías e iconos se sirven desde `src/main/resources/static/`.
- **Actividad del agente (RF-63, opcional activado en la ola 6).** Con JavaScript, haz clic en
  **Ver actividades** para seguir los pasos del turno. La respuesta se muestra completa
  tras la verificación. **Cancelar turno** conserva la pregunta marcada. Si se corta el canal,
  el servidor sigue trabajando y **Reintentar recuperación** permite consultar la misma
  ejecución. El [contrato SSE](rf-63-actividad-agente.md#eventos-del-servidor) detalla
  los eventos, la retención y la recuperación.
- 🧮 **Vectores según el destino.** En Atlas, la aplicación envía texto y Atlas genera los vectores
  con `autoEmbed`: los de conocimiento con `wellmart.busqueda.modo-vector` y los de títulos y
  memorias con `wellmart.memoria.modo-vector`, los dos en `atlas-auto-embed`. Community usa
  `VoyageLocalEmbeddingsService` para todos los vectores. El [servicio local](#-embeddings-en-local) aplica NFC, prefijos de
  consulta o documento, recorte a 1024 dimensiones y normalización L2.
- 🔎 **Tres tipos de búsqueda** (`MongoConocimientoBusquedaRepository` y
  `BusquedaConocimientoService`) sobre `faq` y `policy` por separado: **Texto** (`$search`,
  sin calcular vectores), **Semántica** (`$vectorSearch`) e **Híbrida** (`$rankFusion`).
  Filtran siempre por estado vigente (`activo` / `active`) y comprueban la vigencia por fechas
  (`effective_date` y `expiration_date`) en `America/Mexico_City`.
- 🤖 **Orquestación y verificación de citas** (`CopilotoService`): envía a `claude-opus-5-5`
  la identidad, las instrucciones de consulta y hasta
  50 fuentes de cada lista (`wellmart.copiloto.fuentes-por-lista`). Conectar requiere
  que el modelo pueda generar el saludo. Sin clave o si falla el saludo, el agente sigue
  desconectado. Los catálogos funcionan por separado. Durante una conversación activa,
  si el modelo falla, rechaza la consulta o agota el límite de tokens, la pantalla puede
  mostrar las fuentes recuperadas junto con el aviso de fallo.
- 🛡 **Comprobaciones de RF-08, en código y sin otra llamada al modelo**
  (`VerificadorRespuesta`):
  - **Umbral de relevancia.** En consultas documentales, el servidor evalúa la pregunta
    y, si procede, el contexto. Una memoria útil o una petición de recordar con historial
    pueden justificar la llamada. Sin fuentes, también cuenta la disponibilidad de herramientas.
    Para conocimiento, la semántica y la híbrida usan el puntaje semántico con un umbral de
    **0,667 en [Atlas](../src/main/resources/application-atlas.yml)** y **0,66 en el
    [laboratorio](../src/main/resources/application.yml#L106-L115)**. La híbrida combina las posiciones
    para ordenar los resultados. La búsqueda por texto usa otra escala y carece de este umbral.
  - **Cita textual por frase.** Claude entrega la respuesta frase por frase. Cada frase de
    política o de FAQ trae su fuente y una frase copiada de ella, de al menos tres palabras;
    si la frase copiada no está en la fuente, la frase se quita. Las frases de enlace no
    pueden llevar cifras. Al abrir una cita, el panel muestra la frase copiada.
  - **Cifras.** Cada número de la respuesta debe estar en la pregunta o en una fuente citada;
    si uno no está, la respuesta no se muestra.
- ⚙ **Ajustes de Claude Opus 5.5:** `spring.ai.anthropic.chat.max-tokens: 16000`, porque el
  razonamiento cuenta dentro de ese límite, y `wellmart.copiloto.esfuerzo: medium`. No se
  envían `temperature`, `top_p` ni `top_k`.
- 🧩 **Lo demás tiene su propia sección más abajo:** acceso de operadores, clientes y pedidos,
  memoria de la conversación, memoria del cliente, historial, rastro, escalamiento y fallos
  de servicios.

### Navegación y consulta de fuentes

El menú da acceso a **Conversación**, **Pedidos**, **FAQs**, **Políticas** e **Historial**.
En pantallas de menos de 1024 px, el botón **Menú** abre la navegación y Escape la cierra
y devuelve el foco al botón. Los enlaces siguen disponibles sin JavaScript.

Las búsquedas independientes se realizan en `/faqs` y `/politicas` (RF-23, RF-31 y RF-58).
La antigua ruta `GET /fuentes` redirige a `/faqs` sin ejecutar la consulta.
Consultar los catálogos no invoca al modelo conversacional.

El rastro (RF-10) está en `templates/fragments/trail.html` y en los records de
`model/conversacion/rastro`. Va plegado. Los pasos se ven con su nombre en español
(`knowledge_search` → «Búsqueda de conocimiento»); un nombre desconocido se muestra tal
cual, en estilo neutro. La hora usa `wellmart.zona-horaria`. Si hubo memorias, se listan.
Ofusca los folios (`WM-••16`). Su contenido se describe en «Rastro de la respuesta».

### Catálogo de FAQs

Abre `/faqs` con la sesión iniciada. El listado incluye todas las preguntas frecuentes, incluso
las que ya no están vigentes. Puedes ordenarlo y elegir páginas de 25, 50 o 100 filas.
La búsqueda por texto, semántica o híbrida devuelve hasta 50 FAQs vigentes. Si el servicio
de vectores falla, puedes repetir la consulta por texto.

Cada pregunta abre `/faqs/{id}`. Al volver se conservan la consulta, el orden y la página.
Las referencias de la ficha enlazan con la sección correspondiente de la política.

### Catálogo de políticas

En `/politicas`, las secciones se agrupan por política antes de ordenar y paginar.
El listado incluye los documentos no vigentes y ofrece páginas de 25, 50 o 100 filas.
Las búsquedas por texto, semántica e híbrida muestran hasta 50 políticas vigentes,
con la sección más relevante de cada una. Si fallan los vectores se puede buscar por texto.

En `/politicas/{id}` se puede consultar el índice y leer las secciones completas en orden
numérico. Los enlaces con `#seccion-{n}` permiten ir directamente a la sección citada.
Al volver al catálogo se conservan la consulta, el orden y la página.

### Historial

La página `GET /historial` (RF-30 y RF-44) obtiene el identificador del cliente de la sesión
e ignora cualquier número de cliente incluido en la URL. Sin cliente identificado, la página lo dice y enlaza a `/home`,
sin consultar MongoDB. La lista muestra título, fecha en la zona de la aplicación y
operador. Sin título se lee «Conversación sin título». De forma predeterminada, las conversaciones
se ordenan de la más reciente a la más antigua. Las páginas pueden tener 50, 75 o 100 filas.
Si el valor no es válido, se usa el predeterminado. Si se solicita una página fuera del rango,
se muestra la última.

La búsqueda por título usa Texto, Semántica o Híbrida. En el perfil `local`,
la semántica y la parte semántica de la híbrida exigen el puntaje mínimo de
`wellmart.historial.puntaje-minimo` (0.69, medido el 11 dic 2026). Con ese valor, 2 de
las 20 frases del mismo sentido y 2 de las 15 cercanas al comercio quedan del lado equivocado.
En el perfil `atlas`, la aplicación envía la pregunta como texto a `session_autoembed_index`
y Atlas la vectoriza con `voyage-4`. Ahí el umbral es 0.70 (medido el 15 dic 2026): pasan
las 20 frases del mismo sentido, ninguna ajena y 2 de las 15 cercanas al comercio. Con títulos
que mezclan dos temas pasan 29 de 30 búsquedas válidas
([Subfase B](../migration/SUBFASE-B-PLAN.md#registro)).
Si los vectores fallan, la página lo dice y ofrece texto, sin cambiar el tipo. «Este cliente no tiene
conversaciones» y «La búsqueda no encontró ninguna conversación» son mensajes distintos.

En `/home`, el panel lateral `.lateral` pide `GET /historial/panel` después de cargar. Desde 1024 px queda
a la derecha del hilo, con un máximo de 432 px; por debajo se abre sobre la conversación. Tiene las pestañas Evidencia, Historial y Memoria. Evidencia muestra el pasaje de la frase seleccionada; las fuentes de RF-66 siguen en ese panel. Memoria
muestra las memorias vigentes del cliente (ver «Memoria del cliente»). Sin JavaScript se ven el
enlace a `/historial` y las memorias. Si la sesión venció, el panel lleva a `/login`.

`GET /historial/{id}` lee los turnos y el rastro de cada respuesta, plegado. Si la
conversación es de otro cliente, general, vencida o inexistente, responde 404 con el mismo
mensaje. `ConstructorRastro` arma el rastro desde los eventos y no lo asigna si la cantidad
de turnos no coincide con los `turn_id`. Es de solo lectura: una propuesta de memoria sin decisión
se muestra sin los botones para aprobarla o descartarla.

### Rastro de la respuesta

En `/home`, debajo de cada turno, y en `GET /historial/{id}` (RF-10). Va plegado, bajo
«Cómo se obtuvo la respuesta». Si no hay rastro, dice que no está disponible y que las
fuentes citadas siguen visibles. Muestra la duración, las fuentes consultadas, las citadas
y, si el turno escaló, el motivo y el destino.

Siempre van Memoria de corto plazo, Búsqueda de conocimiento y Respuesta. Con cliente
puede ir Memoria de largo plazo. Con herramientas, Consulta de pedido. Con fuentes,
Comprobación de vigencia. Un nombre desconocido se deja tal cual, en estilo neutro. El
estado se lee Correcto, Sin resultados o Error. La hora usa `wellmart.zona-horaria`.

La memoria de largo plazo cuenta las que pasaron el puntaje mínimo y se entregaron al
modelo. Si falla, dice que el turno siguió sin ella. Si ninguna pasa el mínimo, o no hay
vigentes, lo dice. Si hubo memorias usadas, se ve «1 memoria aprobada del cliente» o el
número. No se ve el texto de cada una.

Si se descartaron frases, Respuesta dice cuántas y hasta tres motivos, sin el texto de la
frase. Ese detalle se corta a 300 caracteres.

Un folio `WM-` con dígitos queda como `WM-••` y sus dos últimos dígitos. Un teléfono no se
muestra. Un correo se conserva solo si termina en `@wellmart.example`.

Cada turno deja una línea INFO. No lleva la consulta, la respuesta, el cliente ni el folio.
Los campos son `turn_id`, `estado`, `duracion_ms`, `busqueda`, `herramientas`, `citas`,
`descartes`, `escalado` y `motivo_fallo`.

### Escalamiento

El modelo devuelve un código de esta lista (RF-21). El destino solo se muestra si su
sección está vigente y el texto contiene el equipo y el correo. Si no, el aviso dice
«Canal de escalamiento no disponible en las fuentes consultadas». El canal es el equipo y,
entre paréntesis, el correo.

| Motivo | Equipo |
|---|---|
| posible fraude | Seguridad y Prevención de Fraude (seguridad@wellmart.example) |
| un cargo que el cliente no reconoce | Seguridad y Prevención de Fraude (seguridad@wellmart.example) |
| un incidente de seguridad de la cuenta | Seguridad y Prevención de Fraude (seguridad@wellmart.example) |
| una reacción de salud por el uso de un producto | Calidad y Seguridad de Producto (calidad@wellmart.example) |
| una falla grave de seguridad del producto | Calidad y Seguridad de Producto (calidad@wellmart.example) |
| una discrepancia de puntos o Bonos Aura | Soporte de Fidelidad Círculo Aura (aura@wellmart.example) |
| un pedido que no se localiza | Supervisión de Operaciones y Reembolsos (supervision@wellmart.example) |
| una discrepancia en el reembolso | Supervisión de Operaciones y Reembolsos (supervision@wellmart.example) |
| una solicitud de excepción a una política | Supervisión de Operaciones y Reembolsos (supervision@wellmart.example) |
| un conflicto entre políticas | Ninguno |

Sin código, una cita con `requires_human_escalation` también escala. El motivo es «una
política citada pide revisión humana». `POL-SEGU-` y `POL-PAGO-003` usan el equipo de
fraude. `POL-USO-` y `POL-INGR-` usan el de calidad. Otra cita no trae destino.

El aviso se titula «Este caso debe escalarse». Pide copiar el resumen y enviarlo al equipo,
y no confirmar al cliente una excepción, plazo o importe que no conste en las fuentes. El
resumen puede llevar Consulta, Pedido relacionado, Datos comprobados, Motivo, Destino,
Fuentes y Datos que faltan. La consulta sale sin teléfono ni correo ajeno. El botón dice
«Copiar resumen para escalar».

### Fallos de servicios

En `/home`, el aviso de `errorSistema` se titula «No pudimos completar la acción» (RF-49).
Estos fallos dejan al operador en la misma pantalla. No muestran la excepción ni la
dirección del servicio.

| Servicio | Qué ve el operador | Qué se conserva |
|---|---|---|
| Claude | «No pudimos generar la respuesta» y el texto «No pudimos generar la respuesta del copiloto en este momento. Tu consulta se conservó y puedes revisar las fuentes vigentes encontradas o intentarlo de nuevo.» | La consulta en la caja y las fuentes vigentes de ese turno. |
| MongoDB | Al abrir la conversación: «No pudimos consultar la conversación en este momento. Inténtalo de nuevo.» Al buscar: «No pudimos consultar la base de conocimiento en este momento. Tu consulta se conservó; inténtalo de nuevo.» Al terminar o guardar el resumen: «No pudimos terminar la conversación en este momento. Inténtalo de nuevo.» | El cliente y la conversación en la sesión. La consulta, si la búsqueda falló. Al terminar, los turnos se leen una vez; si esa lectura falla, la lista queda vacía. |
| PostgreSQL | Con cliente elegido: «No pudimos consultar los datos del cliente en este momento. La selección se conserva.» Al identificar, solo si no hay cliente en pantalla: «No pudimos consultar los clientes en este momento. Inténtalo de nuevo.» Al confirmar otro cliente: «No pudimos confirmar ese cliente. Vuelve a identificarlo.» | La selección no se quita ni se cambia por la que falló. |
| Embeddings | «No pude usar la búsqueda de vectores. La búsqueda de texto sigue disponible. No cambié el tipo que elegiste.» y el botón «Buscar en texto». | La consulta, el tipo elegido y, si los turnos se leen, esos turnos con su rastro. |

En MongoDB, `TiemposMongo` aplica límites distintos según el perfil.

| Perfil | Selección de servidor | Conexión | Lectura |
|---|---:|---:|---:|
| [`atlas`](../src/main/resources/application-atlas.yml) | 10 s | 5 s | 20 s |
| [`local`](../src/main/resources/application.yml#L62-L66) | 3 s | 3 s | 15 s |

Claude dispone de 180 s por llamada (`wellmart.copiloto.tiempo-maximo`). PostgreSQL espera hasta 3 s para
obtener una conexión del pool. El servicio de vectores local permite 15 s de conexión y
de lectura (`wellmart.embeddings.tiempo-maximo`).

Un fallo no previsto usa `templates/error.html`. El título es «No pudimos completar la
acción» y el texto es «Ocurrió un problema inesperado. Vuelve a la conversación e inténtalo
de nuevo.» Hay un enlace a `/home`. La página no incluye la excepción, el mensaje técnico,
la traza ni los errores de validación.

### 👥 Clientes y pedidos

La fase 2B/3 añade identificación y consulta transaccional de solo lectura:

- **Identificación en `/home` (RF-57 y RF-65).** Los criterios de «Buscar por» comparten
  una fila cuando hay espacio. En pantallas estrechas pasan a la línea siguiente sin separar
  el botón de su etiqueta. El operador elige Nombre, Correo,
  Número de cliente, Teléfono o Folio de pedido. El sistema valida el formato antes de consultar
  y busca solo por ese campo. Al cambiar de opción conserva lo escrito y retira los resultados
  anteriores. La identificación también funciona sin JavaScript. Para teléfonos sin `+`, una sola
  consulta `= ANY` prueba los prefijos de los siete países. Con `+` conserva el número indicado.
  Las coincidencias múltiples exigen una selección
  explícita y cada botón incluye nombre completo y número de cliente. La
  sesión conserva únicamente `wellmart.clienteId` como `Long`; cada selección y cada lectura se
  revalidan en PostgreSQL. Cambiar o quitar cliente desconecta al agente. Todos los
  formularios usan POST y recarga completa, sin `fetch`.
- **Pedidos en `/pedidos` y `/pedidos/{folio}`:** lista descendente, líneas, totales con
  impuestos incluidos, pagos, envío, devoluciones y dirección dentro de un `<details>` cerrado.
  Cada consulta de detalle filtra por folio **y** cliente; un folio ajeno se presenta igual que
  uno inexistente. Los instantes se convierten a la zona configurada (`America/Mexico_City` de forma predeterminada) y las fechas sin hora no se
  convierten. Los importes usan coma de miles, punto decimal y dos decimales, incluido CLP;
  los descuentos llevan U+2212. `PresentadorEstados` centraliza texto, clase e icono de todos
  los estados, canales, entregas, pagos y devoluciones. Las fechas usan día sin cero inicial y
  los botones «Copiar folio» y «Copiar guía» anuncian el resultado con `aria-live`.
- **Separación de datos:** `PantallaClienteRepository` y `PantallaPedidoRepository` sirven a la
  interfaz. Las herramientas del modelo usan exclusivamente `CopilotoPedidoRepository` y no
  reciben nombre, correo, teléfono ni dirección. El `clienteId` se inyecta desde el servidor
  mediante `ToolContext`, nunca como argumento del modelo. La lista incluye todos los pedidos
  de ese cliente, del más reciente al más antiguo. La búsqueda por nombre devuelve todas
  las coincidencias ordenadas por apellido, nombre e identificador.
- **Herramientas Spring AI:** detalle de pedido, pedidos del cliente, precio por SKU/país y
  catálogo por país. Todos los turnos del chat exigen un cliente identificado. `wellmart.copiloto.maximo-herramientas` vale `0` por defecto. Con cero o un valor
  negativo, el contador registra todas las llamadas y Spring AI usa `Integer.MAX_VALUE`.
  Un entero positivo fija el tope compartido del turno en ambos controles. Si se supera,
  `DefaultToolCallingManager` detiene el ciclo con `THROW`. El aviso no contiene detalles
  técnicos y el log INFO resume nombres y cantidad usados sin folios ni parámetros. Un fallo de
  PostgreSQL deja continuar las respuestas documentales.
- **Frases `DATO` (RF-08):** solo se aceptan referencias `pedido:WM-número` o `producto:SKU`
  obtenidas por una herramienta del mismo turno. Cada cifra de la frase debe aparecer en ese
  resultado concreto. Los pedidos citados enlazan a su detalle; las fuentes documentales y las
  respuestas exclusivamente transaccionales usan el mismo esquema estructurado. Los resultados
  entregan las fechas ya formateadas y las pruebas por reflexión y JSON comprueban que no haya
  componentes personales ni anidados.

En los datos de demostración, «Camila» devuelve varias coincidencias y «Camila Benítez»
devuelve dos. La [prueba de integración de clientes y pedidos](../src/test/java/cloud/bigfito/rag/ClientesPedidosIntegracionIT.java)
contrasta los pedidos de Bruno con la vista de PostgreSQL. Las pruebas unitarias cubren
también el caso de un cliente sin pedidos.

### ▶ Cómo arrancar la aplicación

**Atlas es el perfil predeterminado.** Al arrancar desde la raíz, Spring Boot lee el archivo de entorno. El perfil opcional `local` usa las conexiones de Community. La aplicación rechaza la combinación de ambos perfiles y exige indicar el destino si se usa `dev` o `seed`.

#### MongoDB Atlas · entorno operativo

Desde la raíz, prepara el archivo privado de entorno según la [configuración inicial](#-puesta-en-marcha), sin sobrescribir uno existente.
Necesitas un clúster con [las seis colecciones, los índices y los permisos de RF-64](../migration/MIGRATION-TO-ATLAS.md),
un operador, acceso al M10 desde tu equipo y un JDK 25 en el `PATH`. La aplicación también requiere PostgreSQL 18
con el esquema de pedidos y el rol de lectura `wellmart_copilot`. Configura
`POSTGRES_COPILOT_PASSWORD` y `ANTHROPIC_API_KEY`. El lanzador y el IDE usan los datos
ya cargados. El arranque no migra los documentos ni crea operadores.

En IntelliJ, usa la raíz del proyecto como **Working directory**, deja **Active profiles**
vacío o escribe `atlas` y añade `--server.address=127.0.0.1` en **Program arguments**.
Antes de ejecutar `WellmartRagApplication`, levanta las dependencias locales.

```powershell
docker compose up -d --wait postgres fechas
```

En el perfil `atlas`, la combinación comprobada usa `atlas-auto-embed` en `wellmart.busqueda.modo-vector` y
`wellmart.memoria.modo-vector`. Desde la [Subfase B](../migration/SUBFASE-B-PLAN.md#registro),
Atlas genera los vectores de las FAQ, las políticas, los títulos y las memorias. Que arranque con memoria local no garantiza soporte para esa combinación tras la retirada de los índices locales. Los campos de vector del validador se conservan por compatibilidad.

Comprueba las variables del [perfil de Atlas](../src/main/resources/application-atlas.yml) en tu archivo de entorno.

| Variable de Atlas | Valor esperado |
|---|---|
| `WELLMART_ATLAS_HOST` | DNS del clúster, sin esquema ni puerto. Si falta, la aplicación omite las comprobaciones del corte: TLS, modo vectorial de búsqueda, usuario y URI de alta |
| `MONGODB_ATLAS_USERNAME` | `wellmart_app` |
| `MONGODB_ATLAS_PASSWORD` | Contraseña codificada para la URI. Puede quedar vacía con el lanzador interactivo |
| `MONGODB_ATLAS_URI` | Plantilla de conexión SRV que combina las tres variables anteriores con la base `wellmart`, autenticación en `admin` y TLS |
| `MONGODB_ATLAS_ALTA_URI` | Vacía en operación normal. Solo para el proceso independiente `atlas,seed` |

Al iniciar directamente desde IntelliJ, la contraseña debe estar disponible en el archivo de entorno o en el entorno del proceso. Codifica los caracteres reservados una sola vez, por ejemplo `@` como `%40` y `%` como `%25`. Evita comillas alrededor de los valores. Si falta la contraseña, la aplicación detiene el arranque. Las variables locales `MONGODB_URI` y `MONGODB_ALTA_URI` pueden permanecer en el mismo archivo. Mantén el archivo de entorno fuera de Git.

Para el arranque directo con dependencias preparadas y configuración privada ya disponible en el proceso, puedes usar el wrapper desde la raíz.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=atlas" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

El lanzador ordinario valida la configuración de la aplicación, incluida la clave del proveedor. Mantén el ensayo sin LLM separado de este recorrido. Para evitar guardar la contraseña de Atlas, deja `MONGODB_ATLAS_PASSWORD` vacía y ejecuta el [lanzador](../scripts/iniciar-atlas.ps1) desde la raíz con Docker Desktop activo.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\iniciar-atlas.ps1
```

El lanzador compila la aplicación y levanta `postgres` y `fechas`. Solo pide la contraseña si `MONGODB_ATLAS_PASSWORD` está vacía y `MONGODB_ATLAS_URI` contiene literalmente `${MONGODB_ATLAS_PASSWORD}`. La entrada permanece oculta. En ese diálogo escríbela sin codificar. El lanzador la codifica para el proceso Java sin modificar el archivo. Abre `http://127.0.0.1:8081/home`. Usa **Ctrl+C** para detener la aplicación. Si levantaste `postgres` y `fechas` solo para esta sesión, detenlos con `docker compose stop fechas postgres`.

#### MongoDB Community · laboratorio local

Para seleccionar Community en IntelliJ, escribe `local` en **Active profiles**. Este entorno usa sus propios datos. Para volver a operar con Community después de escribir en Atlas, primero [concilia los cambios](../migration/MIGRATION-TO-ATLAS.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios).

Para reanudar una instalación ya preparada, levanta los cinco servicios y arranca la
aplicación en la interfaz local. Para usar Compass Web, incluye también `compass` en
el primer comando.

```powershell
docker compose up -d --wait mongod mongot postgres fechas embeddings
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

Abre `http://127.0.0.1:8081/home`. Para detener la aplicación en esa terminal usa
**Ctrl+C**. Al terminar, comprueba el proyecto con `docker compose ps` y bájalo con
`docker compose down` si nadie más lo está usando. Conserva los volúmenes y las carpetas
de datos.

- 🔢 Usa el puerto **8081** porque Compass Web ocupa el 8080.
- 🔑 Lee las variables del archivo de entorno de esta carpeta: `MONGODB_URI`, `MONGODB_DATABASE`,
  `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_COPILOT_USER`, `POSTGRES_COPILOT_PASSWORD` y
  `ANTHROPIC_API_KEY`.
- 🔒 Se conecta a PostgreSQL con el rol de solo lectura `wellmart_copilot` y a MongoDB con
  el usuario `wellmart_app`. Nunca con los administradores. Si falta una contraseña, lo
  avisa al arrancar y esa conexión falla.
- 🗄 La propiedad `spring.mongodb.database` toma `MONGODB_DATABASE` o, en su ausencia,
  `wellmart`. Las instrucciones de carga y verificación del laboratorio usan `wellmart`.
- 🕒 La zona horaria predeterminada es `America/Mexico_City`, definida en una sola propiedad:
  `wellmart.zona-horaria`.
- 🧭 El almacén de vectores autoconfigurado de Spring AI está desactivado
  (`spring.ai.vectorstore.type: none`): maneja una sola colección y aquí hay cuatro con vectores. Las
  búsquedas son agregaciones propias.
- 📝 Escribe el log en consola y en `target/logs/rag-mongodb-atlas-11labs.log`, con rotación a los 10 MB
  y 7 archivos de historial. `mvnw clean` borra ese archivo.
- 🔬 De forma predeterminada, la aplicación usa el nivel INFO y omite el contenido de las consultas en los registros. El perfil
  `dev` pone en DEBUG el paquete `cloud.bigfito.rag`, el SQL que va a PostgreSQL, las
  consultas de MongoTemplate y las peticiones al modelo. Úsalo solo con datos sintéticos:

  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,dev" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
  ```

### 🔐 Acceso

Las pantallas de negocio y `/actuator/info` exigen una sesión activa de operador. Son públicos `/login`, `POST /idioma` con CSRF y los recursos estáticos (`/css/**`, `/js/**` y `/assets/**`). Las solicitudes `GET` y `HEAD` a `/actuator/health` y `/actuator/health/**` también son públicas, sin sesión HTTP ni detalles internos. Los demás métodos en esas rutas reciben `403`.

- 👤 **Autenticación sobre `usuario`.** La pantalla `/login` valida credenciales con Spring
  Security (formulario y BCrypt con costo 12). El usuario `wellmart_app` tiene permiso
  de lectura sobre la colección `usuario`. El servidor quita espacios al inicio y al final
  del nombre y lo convierte a minúsculas. El carril de escritorio, o la barra de 56 px por debajo
  de 1024 px, muestra el `displayName` del operador, la navegación de las cinco áreas y el cierre
  de sesión (`POST /logout` con CSRF). El selector `ES | EN` aparece en `.home-topbar` de `/login`,
  en `.app-topbar` por debajo de `64rem` y en el carril `.carril` desde `64rem`, sin tapar
  `.app-nav` ni `.cuenta`. `POST /idioma` guarda la cookie `wellmart_lang`.
- 🍪 **Sesión y bloqueo temporal.** Al iniciar sesión rota el identificador `JSESSIONID`
  (`HttpOnly`, `SameSite=Lax`, y `Secure` con `wellmart.acceso.cookie-segura=true`) con
  vencimiento tras **8 horas** de inactividad (`server.servlet.session.timeout: 8h`). El control
  de intentos fallidos (`wellmart.acceso.intentos.*`) opera en dos niveles: **5** fallos seguidos
  de la pareja `usuario normalizado + IP` bloquean esa pareja durante **15 minutos** (un acceso
  correcto reinicia esa pareja y los usuarios inexistentes se cuentan igual), y **20** fallos
  desde una misma IP en una ventana de **15 minutos** bloquean toda la IP durante **15 minutos**
  (`/login?locked`, sin reiniciarse por un acceso correcto).
- 🌱 **Alta de operadores.** Combina `seed` con un perfil de MongoDB. El proceso se ejecuta
  por separado sin levantar el servidor web. Lee un JSON **fuera del repositorio** y usa
  `wellmart_alta` con `MONGODB_ALTA_URI` en `local,seed` o con `MONGODB_ATLAS_ALTA_URI`
  en `atlas,seed`. Esta última URI se reserva al proceso de alta. El servidor valida cada
  contraseña (mínimo 12 caracteres y máximo 72 bytes en UTF-8), guarda `passwordHash` con
  BCrypt de costo 12 sin `_class`, inserta o actualiza sin duplicar y termina.

Para dar de alta o actualizar operadores de ejemplo en el **laboratorio local**, sigue estos pasos.

1. Crea el archivo JSON fuera del repositorio, por ejemplo en
   `$env:TEMP\operadores-wellmart.json`, con contraseñas propias de al menos 12 caracteres:

   ```json
   [
     { "username": "maria.lopez",    "displayName": "María López",    "password": "<contraseña-de-al-menos-12-caracteres>" },
     { "username": "teresa.aguilar", "displayName": "Teresa Aguilar", "password": "<contraseña-de-al-menos-12-caracteres>" },
     { "username": "raul.ceballos",  "displayName": "Raúl Ceballos",  "password": "<contraseña-de-al-menos-12-caracteres>" },
     { "username": "ines.molinari",  "displayName": "Inés Molinari",  "password": "<contraseña-de-al-menos-12-caracteres>" }
   ]
   ```

2. Selecciona `local,seed` e indica la ruta del archivo.

   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,seed" "-Dspring-boot.run.arguments=--wellmart.acceso.alta.archivo=$env:TEMP\operadores-wellmart.json"
   ```

3. Borra el archivo temporal de contraseñas al terminar:

   ```powershell
   Remove-Item "$env:TEMP\operadores-wellmart.json"
   ```

> [!NOTE]
> El perfil completo de integración crea operadores propios en `usuario` y comprueba
> que se conserven las credenciales de los operadores de demostración. Los registros
> de prueba permanecen en la base porque `wellmart_alta` carece de permisos de borrado.

### 🧠 Memoria

Cada conversación de `/home` se guarda en MongoDB sobre las colecciones `session` y
`session_event`, de modo que el copiloto comprende preguntas de seguimiento y la conversación
sobrevive a reinicios de la aplicación:

- 🗄 **Almacén nativo sobre MongoDB (`MongoSessionRepository`).** Implementa `SessionRepository`
  de Spring AI 2.1.1 cumpliendo los validadores cerrados del modelo: documentos BSON sin `_class`,
  `metadata.customer_id` siempre en 64 bits (`Long`), numeración `seq` consecutiva por
  conversación dentro de una transacción condicionada a `event_version`, búsqueda sobre
  `message_content` (`searchEvents`) y caducidad deslizante a **30 días** (`expires_at`) que se
  renueva en la sesión y en todos sus eventos. Los registros vencidos nunca se leen ni admiten
  nuevos eventos aunque el hilo TTL de MongoDB todavía no los haya borrado físicamente.
- 🔗 **Conversación activa y titularidad (RF-03 y RF-44).** La sesión HTTP identifica la
  conversación activa con `wellmart.conversacionId`. MongoDB guarda su contenido, el operador
  (`metadata.principal_name`) y, cuando corresponde, el cliente (`metadata.customer_id`).
  Al cambiar o quitar al cliente se pierde la conexión con el agente. Para empezar otra
  conversación, haz clic en **Conectar agente**. Con `GET /home?conversacionId=<id>` solo puedes
  reanudar una conversación propia, vigente y abierta. Las cerradas solo se pueden leer.
- 🔎 **Búsqueda combinada y umbral en conversación (`RF-02`, `RF-03` y `RF-08`).** En el primer
  turno o ante un código documental exacto se ejecuta una sola búsqueda. En los turnos siguientes
  se busca con la pregunta sola y con la pregunta contextualizada, combinando sin repetir por
  lista primero hasta **3** fuentes de la pregunta sola y después de la contextualizada hasta
  **50** (`wellmart.copiloto.fuentes-por-lista`). La evidencia documental basta si la pregunta sola alcanza el umbral o si
  lo alcanza la contextualizada y se detecta seguimiento. Para las excepciones por
  memoria y herramientas, consulta los [contratos del turno](contratos-aplicacion.md).
- 🏷 **Título de la conversación.** La primera pregunta determina `metadata.title`
  (hasta `wellmart.memoria.longitud-maxima-titulo: 120` caracteres). En el perfil `atlas`
  se guarda solo el título y Atlas calcula su vector en `session_autoembed_index`.
  En el perfil `local`, `EmbeddingsService` calcula un vector de 1024 dimensiones
  para `title_embedding` (`RF-34`). Si el servicio falla, la conversación continúa y guarda
  el título sin vector.
- 💬 **Registro verificado por turno, contexto limpio y privacidad (`RF-08`, `RF-20` y `RF-28`).**
  `SessionMemoryAdvisor` inyecta la vista activa —quitando al leer el razonamiento firmado de
  turnos anteriores sin alterar la bitácora y conservándolo dentro de las rondas de herramientas
  del mismo turno—, guarda la pregunta antes de invocar al modelo y registra las llamadas y
  respuestas de herramientas (`detalle_pedido`, `pedidos_cliente`, `precio_producto`,
  `catalogo_productos`) sin incluir nombre, correo, teléfono ni dirección postal del cliente. Al
  terminar, `VerificadorRespuesta` descarta citas inválidas y frases `ENLACE` con cifras o con
  correcciones sin cita a respuestas previas, y persiste únicamente la respuesta verificada junto
  con `turn_id`, `search_type`, `sources`, `retrieved`, `steps` (con folios ofuscados) y una
  proyección `ui_turn` compacta (sin repetir la consulta, guardando solo las fuentes citadas o,
  en turnos sin información suficiente, las consultadas sin su fragmento, manteniendo lectura
  compatible con el formato anterior). Los turnos que no invocan al modelo también se guardan; si
  el modelo falla, queda la pregunta seguida de `TURN_FAILED` (`model_error`, `refusal`,
  `truncated` o `timeout`), que nunca se envía al modelo en turnos posteriores.
- 🚦 **Un turno a la vez y compactación de ventana.** Si llega otra consulta a la misma
  conversación mientras un turno está en curso, se rechaza con **HTTP 409** sin escribir en
  MongoDB ni borrar el texto del formulario. Cuando la vista activa supera **20 turnos**
  (`wellmart.memoria.compactar-desde-turnos`), `TurnCountTrigger` y `WindowCompactionStrategy`
  conservan los **10 turnos** más recientes (`wellmart.memoria.conservar-turnos`) y generan
  un resumen local acotado de lo anterior. El filtro de privacidad omite los datos personales
  detectados. Si falla el resumen, el chat continúa con los mensajes recientes. Los eventos
  originales permanecen en `session_event`.
- **Recuerdos de la conversación** (RF-55 y RF-56). El verificador contrasta cada recuerdo
  con los eventos originales del hilo activo, incluidos autor, orden, negación y cifras.
  La interfaz lo marca «De esta conversación». Las memorias aprobadas de interacciones
  anteriores llevan la marca «Memoria del cliente». Para consultar el estado actual de
  un pedido con cliente identificado y sin folio, el agente pide el folio.
- 🧹 **Pruebas sin conversaciones residuales.** Las suites de integración que ejercitan `/home` o
  `session` usan operadores de prueba (`prueba.it.*`), eliminan al finalizar por su identificador
  las conversaciones creadas y comprueban que el conteo en `session` queda idéntico al inicial.

### 🗂 Memoria del cliente

Con un cliente identificado, el copiloto recuerda datos y preferencias aprobados en
`customer_memory` y los usa en otras conversaciones del mismo cliente (`RF-04`, `RF-28` y `RF-44`).
Los hilos antiguos sin cliente no acceden a esa colección.

- 🔍 **Recuperar.** Cada turno con cliente busca hasta 50 memorias vigentes
  (`wellmart.memoria-cliente.maximo-resultados`). Ambos perfiles filtran por `customer_id`
  y `expires_at` dentro de `$vectorSearch` y otra vez con `$match`. En el perfil `atlas`,
  `memory_autoembed_index` recibe la pregunta como texto y Atlas la vectoriza con `voyage-4`.
  La búsqueda es aproximada, con al menos 100 candidatos y un umbral de 0.68. El perfil
  `local` usa búsqueda exacta (`exact: true`) y un [umbral de 0.66](../src/main/resources/application.yml#L143-L150).
  Si la búsqueda falla, el turno sigue sin memorias.
  El paso `long_term_memory` queda en `metadata.steps` con su estado (`ok`, `empty` o
  `error`) y su cuenta.
- 🧾 **Usar.** Las memorias van al modelo como datos, nunca como instrucciones, con referencias
  cortas `[M1]`, `[M2]`… y sin su identificador real. Una frase de tipo `MEMORIA`
  (`fuenteId: memoria:M1`) pasa el verificador solo si la referencia se entregó en el turno, si sus
  palabras con significado están en la memoria citada (salvo conectores breves como «El cliente
  prefiere…» o «En una conversación anterior se le indicó…»), si no agrega negaciones ni cifras
  ajenas, si conserva la negación de la oración de la memoria que respalda la frase y si no afirma
  reglas, permisos, obligaciones, costos, plazos ni derechos —tampoco con verbos como «acepta»,
  «cubre», «reembolsa» o «necesita»— aunque figuren en un resumen anterior, porque la política
  pudo cambiar y eso se responde con `FUENTE`. En
  pantalla se distingue con «Memoria del cliente». `metadata.memory_ids` guarda las memorias citadas
  por frases verificadas y solo esas se renuevan a 12 meses: recuperar una memoria no la renueva.
  Una memoria que pasa su puntaje permite llamar al modelo aunque las fuentes no lleguen al umbral
  de `RF-08`. La prueba [`MemoriaClienteMedicionIT`](../src/test/java/cloud/bigfito/rag/MemoriaClienteMedicionIT.java)
  exige que las 10 consultas relacionadas recuperen su memoria y que ninguna de las 10 ajenas
  supere el umbral. En otra serie de 100 preguntas ajenas, admite como máximo 10 llamadas
  al modelo y ninguna motivada solo por la memoria.
- 💡 **Proponer.** Cuando el cliente expresa una preferencia duradera, el modelo solo devuelve la
  `clave` y la `opcion` cerrada (`propuestaMemoria`), nunca texto libre. La aplicación la acepta
  únicamente con cliente identificado, si la opción pertenece a esa clave y su política salió
  vigente en el turno, escribiendo ella misma la frase fija:

  | Clave | Opción | Frase fija escrita por la aplicación | Política que permite elegirla |
  |---|---|---|---|
  | `return_preference` | `tienda` | «Prefiere devolver sus compras en la tienda física de su país.» | `POL-DEVO-002`, sección 4 |
  | `return_preference` | `paqueteria` | «Prefiere devolver sus compras por paquetería.» | `POL-DEVO-002`, sección 4 |
  | `delivery_preference` | `domicilio` | «Prefiere recibir sus compras en línea en su domicilio.» | `POL-ENVI-005`, sección 1 |
  | `delivery_preference` | `recogida` | «Prefiere recoger sus compras en línea en la tienda.» | `POL-ENVI-005`, sección 1 |

  El medio de reembolso no se elige (H-034) y no tiene clave. La propuesta queda en el evento de la
  respuesta como `metadata.memory_proposal` (`key` y `content`, con la frase fija) y ese evento no
  cambia después.
- ✅ **Aprobar o descartar.** El navegador envía solo `turnId` y `decision` por `POST
  /memoria-cliente/decision` con CSRF. El contenido se lee de MongoDB, se comprueba que coincida con
  una de las frases fijas de esa clave y el identificador del cliente se obtiene de la sesión del servidor. Solo decide el
  operador dueño de la conversación vigente. La decisión es un evento `MEMORY_REVIEWED` sin mensaje,
  con el mismo `turn_id` y `payload.decision` (`approved` o `discarded`), que nunca se envía al
  modelo. Repetir la petición no duplica nada. Un dato con una clave existente reemplaza al anterior
  en un solo `findOneAndUpdate`, y ante el error 11000 se reintenta una vez. Si el servicio de
  vectores falla, no se guarda nada y la propuesta sigue pendiente. En el perfil `atlas`, la
  memoria se guarda sin `memory_embedding`, se borra el vector local del dato reemplazado y la
  memoria no aparece en la búsqueda hasta que Atlas la indexa.
- 🏁 **Desconectar agente (RF-53).** Al hacer clic en el botón, `POST /home/desconectar` registra
  la despedida y deja los mensajes a la vista. Si el modelo falla, se usa una despedida fija.
  Si hay un turno en curso, la petición recibe **HTTP 409**. Si falla el registro de la
  despedida, la pantalla avisa y permite reintentar el cierre.
  Con cliente y consultas verificadas, el chat puede ofrecer un resumen de hasta 400
  caracteres después de aplicar el filtro de privacidad. La propuesta se conserva en el
  servidor y solo admite una decisión para esa conversación y versión. **Guardar resumen**
  envía la aprobación a `/home/desconectar/guardar` y **No guardar** descarta la propuesta
  en `/home/desconectar/sin-guardar`.
  Las rutas de `/home/terminar` siguen disponibles por compatibilidad.
- 🛡 **Filtro de privacidad y revisión humana.** `FiltroPrivacidadMemoria` revisa en código cada
  texto antes de proponerlo o guardarlo. Busca el dato, no el tema: nombrar una entrega, una
  tarjeta, una dirección, un teléfono o una contraseña se permite; solo se rechaza el valor (por
  ejemplo, cuatro dígitos seguidos junto a `tarjeta`/`Visa`/`Mastercard`/`Amex`, una clave con `es`,
  `:` o alfanumérica tras `contraseña` una vez ocultos los folios, o una calle con número tras
  `domicilio`/`dirección` + `es`/`está en`/`:` o `entregar en`/`entrega en`). La salud es la
  excepción: basta con hablar del estado de una persona (incluyendo una parte del cuerpo junto a un
  síntoma activo no precedido por `sin`, distinguiendo ponerse/quedar/estar `rojo` de un producto y
  descontando partes del cuerpo dentro del nombre del producto solo para `manch-` y `pic-`). Antes
  de mirar dígitos oculta únicamente folios reales (`WM-`, `WM-CC-`, `WM-FR-`, `WM-HG-`, `CE-`,
  `AE-`, `RG-`) y guías, fechas (sin confundir calles como `5 de mayo 20`), plazos e importes
  aislados (incluidos enteros de hasta 7 dígitos seguidos de moneda). Permite correos terminados
  exactamente en `@wellmart.example`, la línea `+00-800-000-0100` y tiendas Wellmart con su ciudad.
  **Ningún filtro de palabras o expresiones es
  completo: la revisión del operador antes de aprobar o guardar es siempre la última protección.**
- 👀 **Ver.** El fragmento `memorias-cliente` de `src/main/resources/templates/fragments/customer-memory.html` muestra, solo
  para lectura, el tipo, el contenido, la fecha, el operador que aprobó y la vigencia de cada
  memoria. Funciona por sí solo: sus estilos viven en `conversacion.css` y solo necesita
  `memoriasCliente` en el modelo.
- ⬇ **Último turno.** Después de preguntar, la pantalla lleva al operador a la respuesta del
  último turno, con el foco en ella y sin animación si el sistema pide `prefers-reduced-motion`.
- 🧪 **Pruebas.** Las de integración usan los clientes `910001` a `910099`, el operador
  `prueba.it.mem` y sesiones y memorias con el prefijo `mem2-`
  (`wellmart.memoria-cliente.prefijo-identificador`), y las borran al terminar.

### Voz bilingüe

En `feat/elevenlabs-voice` y el commit `5c0d6ae` la aplicación añade dos recorridos de voz. La función 1 es el copiloto híbrido ES/EN de ElevenAgents (`POST /voz/agente-sesion`, herramientas bajo `/api/elevenlabs/tools`, LLM propio `POST /api/elevenlabs/v1/chat/completions` y webhook posterior a la llamada). La función 2 es el pipeline de tres momentos: Escuchar (`POST /voz/scribe-token`), Revisar (edición humana, 0 envíos automáticos) y Leer la respuesta (`POST /voz/sintetizar` con sincronía de evidencia al milisegundo). [`ElevenLabsSeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsSeguridadConfig.java) protege `/api/elevenlabs/**` en `@Order(0)`; `/voz/**` permanece en la cadena web `@Order(3)`. La consulta de pedido toma `clienteId` solo del `sessionToken` opaco (D1, RF-28). El LLM propio sigue ejecutando [`VerificadorRespuesta`](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java) (RF-08). El webhook guarda solo una propuesta pendiente de RF-04. Los nombres de las variables de voz están en [`.env.example`](../.env.example). Las notas más largas están en `docs/elevenlabs-voz.md`. Los contratos están en [contratos de la aplicación](contratos-aplicacion.md).

### Auditoría operativa sin PII

La bitácora es 100 % de servidor. No hay telemetría de clics del navegador ni una colección o tabla nueva.

- [`FiltroContextoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/FiltroContextoAuditoria.java) corre después de Spring Security, con orden `Ordered.LOWEST_PRECEDENCE - 10`. [`AuditoriaWebConfig`](../src/main/java/cloud/bigfito/rag/config/auditoria/AuditoriaWebConfig.java) lo registra en `/*`. El filtro inyecta en el MDC `reqId` (8 hex), `operador`, `sessionHash` (SHA-256 truncado a 12 hex), `clienteId` y `conversacionId`, y restaura el contexto previo en `finally`. Solo lee una sesión existente.
- [`MdcAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/MdcAuditoria.java) nombra esas claves y envuelve tareas asíncronas. [`ServicioEjecucionAgente`](../src/main/java/cloud/bigfito/rag/service/actividad/ServicioEjecucionAgente.java) usa `MdcAuditoria.envolver(...)` para copiar el MDC al hilo del turno y restaurarlo al terminar.
- [`AuditoriaOperativaService`](../src/main/java/cloud/bigfito/rag/service/auditoria/AuditoriaOperativaService.java) escribe una línea `clave=valor` en `wellmart.auditoria`. Un fallo al registrar no interrumpe el flujo de negocio.
- [`SanitizadorAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/SanitizadorAuditoria.java) rechaza claves sensibles, redacta correos, secretos y números largos, conserva una IP sintácticamente válida y neutraliza saltos de línea y caracteres de control.
- [`logback-spring.xml`](../src/main/resources/logback-spring.xml) deja `wellmart.auditoria` en `INFO` con `additivity="false"`. El logger escribe en `CONSOLE` y en `AUDITORIA_FILE`. El archivo por omisión es `target/logs/auditoria-operativa.log`. `WELLMART_AUDIT_LOG_FILE` cambia la ruta. [`RutaArchivoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/RutaArchivoAuditoria.java) coloca el archivo junto al log principal si esa variable está vacía.

El catálogo de eventos y el formato `clave=valor` están en los [contratos de la aplicación](contratos-aplicacion.md#auditoría-operativa-sin-pii). La rotación y la retención están en la [guía operativa](operacion-y-decisiones.md#bitácora-de-auditoría-operativa).

## 🔎 Probar MongoDB Search

Solo en un **laboratorio Community desechable**, abre mongosh o el shell de Compass Web
con permisos de escritura en una base `demo` vacía. El ejemplo crea un documento y un índice.
Comprueba que estás conectado al contenedor local antes de ejecutarlo.

```js
use demo
db.movies.insertOne({ title: "Finding Nemo", plot: "A clownfish searches the ocean" })
db.movies.createSearchIndex("default", { mappings: { dynamic: true } })
// espera a que getSearchIndexes() marque queryable: true
db.movies.aggregate([{ $search: { text: { query: "ocean", path: "plot" } } }])
```

## 🧪 Resultados de pruebas

Consulta el [origen del umbral semántico de 0,667](../migration/OLA-8-AVANCE.md#recuperación-y-relevancia). La configuración de un umbral no es una medición nueva.

Las pruebas y evaluaciones con las [propiedades de prueba](../src/test/resources/config/application.properties) usan el laboratorio local de forma predeterminada. Esa configuración queda fuera del JAR de la aplicación.

### Evidencia y límites de la versión propuesta

**Línea base de evaluación y versión vigente (`v1.0.0` · `main`).** Las observaciones siguientes identifican el entorno y la revisión que se probaron. Un cambio de código, suites o datos exige volver a comprobar las mediciones afectadas.

| Evidencia | Qué se comprobó | Límite |
|---|---|---|
| E01 · RF-22 | Conversión de instantes a la zona configurada, `America/Mexico_City` de forma predeterminada. Las fechas sin hora conservan su día. | La prueba de propagación usa otra zona para detectar valores fijos. |
| E03 · instalación | M10 de ensayo, siete índices, sesión de aplicación y PostgreSQL. 32 pasos, 7 permisos y 50 reglas SQL. | Sin LLM. Se retiraron los accesos. Hubo lectura independiente de la guía, sin segunda instalación. |
| E04 · especificación | [v0.61](wellmart-mongodb-rag-v1.docx) con 90 páginas tanto en DOCX como en PDF. | Versión documental independiente del software. |
| E05 · instantánea C del 16 dic 2026 | **1 747 pruebas locales** = 1 177 unitarias Java + 133 de integración + 319 Node + 118 Python. | **133 comprobaciones PowerShell aparte**, con dobles. Las dos de RF-45 ya cuentan en integración. |
| E06 · [validación CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/runs/50956745321) | **6/6** trabajos de CI en `main` (`v1.0.0`). | Ejecución automática en este repositorio oficial (`bigfito/wellmart-rag-elevenlabs`), reflejada por la insignia del encabezado. |
| E07 · RF-33 | [Borrado por cliente](#-eliminar-los-datos-de-un-cliente) en Community y Atlas aislados. Community 58/58 y 17 eliminados (3 + 4 + 10). Atlas 14 (2 + 3 + 9), paso 12 con 58 sondeos en 120,5 s. Operadores en `usuario` de MongoDB. | La cuenta de operador y los pedidos quedan fuera del borrado. |

La instantánea C tiene 977 entradas y SHA-256 `04b4d27f153547a9565e7a8b2407fb92a4b6af7a3b66e41280815f9cb9d56166`. Se excluyen el primer intento de C, la revalidación IT-401 con inventario distinto, la CI remota y las comprobaciones de enlaces. No se atribuye el total a otra revisión.

### Recuperación por perfil

**E08** · 17 dic 2026. El banco amplía Q15 con `POL-DEVO-002#1`. Las 19 preguntas documentales cubren 22 grupos, 36 alternativas y 108 posiciones. Se midió recuperación sin llamadas al LLM. Las pruebas con dobles de Atlas se contabilizan aparte.

| Perfil y modalidad | Aciertos | Recall@3 | MRR |
|---|---:|---:|---:|
| Community · textual | 14/19 | 0,7368 | 0,5132 |
| Community · semántica | 17/19 | 0,8947 | 0,7763 |
| Community · híbrida | 19/19 | 1,0000 | 0,8026 |
| Atlas · textual | 14/19 | 0,7368 | 0,5132 |
| Atlas · semántica | 17/19 | 0,8947 | 0,8333 |
| Atlas · híbrida | 18/19 | 0,9474 | 0,7368 |

Community usó `voyage-4-nano`. Atlas aislado usó `voyage-4` con 7/7 índices listos. Q15 explica la mejora semántica de 2/57 en MRR y Q06 quedó fuera de los tres primeros en la fusión de Atlas. Para reproducir la validación de los agregados con el paquete de medición, pasa directorios a `validar.py` (`--local local/` y `--atlas atlas/`), conserva los posicionales de cada lanzador y evita pasar CSV individuales.

**Filtros de los índices** de [conocimiento](../data-models/mongodb-model/01-colecciones-e-indices.js) y [memoria](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js).

- `faq_vector_index` usa `metadata.status`, `metadata.category` y `metadata.product_name`.
- `policy_vector_index` usa `metadata.status`, `metadata.category`, `metadata.product_category`, `metadata.channel` y `metadata.purchase_origin`.
- `session_autoembed_index` usa `metadata.customer_id` y `expires_at`.
- `memory_autoembed_index` usa `metadata.customer_id`, `metadata.kind` y `metadata.expires_at`. La prueba de consulta comprueba solo cliente y caducidad.

**B-109** usó 12 documentos sintéticos por perfil (8 sesiones y 4 memorias), 20 casos y 42/42 capturas, 21 por perfil en ventanas separadas. Ventana local de 19:31:17,7–19:31:25,1. Se confirmaron sin recalibrar los umbrales de historial, memoria y búsqueda semántica de 0,69/0,66/0,66 de forma local y 0,70/0,68/0,667 en Atlas.

### Evaluación vigente

**E09 · RF-41 y RF-64** · 18 dic 2026. Tras simular Q20 y Q21 y después las 30 preguntas, una corrida real en Atlas aislado produjo 30 respuestas. El juez aprobó 29/29 juzgadas y se detuvo en Q02 al devolver siete veredictos para seis frases. Adolfo Orozco autorizó por excepción un único rejuicio de las mismas respuestas con `-Devaluacion.modo=rejuzgar`, sin nuevas llamadas al copiloto. Q02 obtuvo 6/6 frases respaldadas.

- **30/30 evaluadas y aprobadas**, 0 omitidas, 0 incompletas, umbral de 27 aciertos. **29/30 estrictas** con 128/129 frases respaldadas y una adición leve en Q29.
- **9/9 críticas (Q22–Q30)**, incluida la abstención en Q30 ante `NO_ENCONTRADO`, 0 citas no vigentes y 5/5 revisiones independientes de `muestrasJuez`.
- **23a–23e** en sesión sintética separada, **5/5** fuera del denominador de 30. Se comprobó la cita vigente de devolución, el historial por título con aislamiento, la preferencia entre sesiones (0,839816 ≥ 0,68), el resumen al desconectar y el retiro del cliente sin lecturas de historial.
- **Balance LLM** de 4,151420 USD por la corrida + 1,079908 USD por el rejuicio + 0,826472 USD por la conversación = **6,057800 USD**. La base de evaluación quedó sin colecciones y se retiraron los recursos locales del ensayo.

**E12** · [Demostraciones](../guided-demo/demos.md) en español con rótulos, 0 pistas de audio, cuatro miniaturas y ocho capturas. Consulta las guías [ejecutiva de 117 s](../guided-demo/guia-textual-ejecutiva.md) y [técnica de 592 s](../guided-demo/guia-textual-tecnica.md), las huellas de ambos MP4 en la ficha y el [caso de estudio](case-study.md).

### Cómo leer las series históricas

Los siguientes apartados conservan resultados anteriores para reproducir su contexto. Ninguno sustituye la [evaluación vigente](#evaluación-vigente).

| Corte | Evidencia propia |
|---|---|
| 7C · `99deaa4` | 29 de 30 y 118 de 123 frases. Los ensayos dirigidos `4f2491a` y `aec8770` obtuvieron 3 de 4 y 3 de 3. Véase la [auditoría del copiloto](auditoria-copiloto-final.md). |
| 8H | 1 101 Java y 97 Python de migración. Evaluación anterior a la Subfase B. |
| Regresión de v1.2.0 | 1 128 unitarias y 132 de integración en esa referencia. El SHA exacto de B5 permanece sin demostrar. |
| 15 dic 2026 | 1 153 unitarias y web en 96 clases. El reintento de Q30 se registra por separado. |

### Verificación de RF-41 posterior a v1.2.0

En la [evaluación con memoria vectorizada por Atlas](../migration/RF41-SUBFASE-B.md),
Q20 y Q21 recuperaron y citaron las memorias correctas. La corrida histórica terminó
con **28/30 y 8/9 críticos**. Q15 omitió una referencia exigida y Q30 pasó en un reintento separado.
El reintento se registró solo como diagnóstico histórico. La aprobación vigente se documenta en [E09](#evaluación-vigente).
La revisión posterior identificó la causa de ambos casos. En Q15 el banco acepta ahora
la política específica de compras en línea. En Q30 el proveedor del modelo rechazó la consulta.

El 15 de diciembre de 2026 pasaron **1153/1153** pruebas Java unitarias y web en 96 clases
con `mvnw test`. Esta ejecución incluye las pruebas del aislamiento del evaluador, de la
preparación de memorias en Atlas y de la evidencia que el informe conserva cuando
el modelo falla. Las cifras de integración, Node y Python
de la versión estable se conservan en la tabla siguiente.

### Versión estable v1.2.0

El 15 de diciembre de 2026 se repitió la regresión de la [Subfase B](../migration/SUBFASE-B-PLAN.md#registro)
en una copia aislada de `9015e5f`.
Las pruebas de integración usaron el laboratorio local con MongoDB Community, PostgreSQL y vectores locales.

| Suite | Pruebas aprobadas | Alcance |
|---|---:|---|
| Java unitarias y web | **1128/1128** | 94 clases en Surefire |
| Java de integración | **132/132** | 18 clases en Failsafe con el [protocolo del laboratorio](historico/estabilizacion-v1.0.2/README.md#repetición-en-una-copia-desechable) |
| JavaScript con Node | **67/67** | 29 de actividad, 13 de chat, 8 de conocimiento, 9 de memoria y 8 de carga |
| Python | **118/118** | 107 de migración y 11 de carga |

Los dos recuentos de Java proceden de la misma ejecución de Maven con el perfil `integracion`.
La [medición anterior de B5](../migration/SUBFASE-B-PLAN.md#registro) registró **133/133**
de integración en 18 clases y **66/66** de Node. En B6 se añadió
[un caso de memoria](../data-models/mongodb-model/tests/memoria.test.cjs) que comprueba que los
valores predeterminados de Atlas no provoquen una actualización innecesaria del índice.
PDFBox verificó los 60 PDF del corpus. Las evaluaciones con Claude que siguen son históricas.

### Versión estable v1.1.0

La [regresión de v1.1.0](historico/auditoria-documental/v1.1.0/DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación)
se ejecutó en una copia aislada de `16b89d3` sin archivo de entorno. Pasaron **1101/1101** pruebas Java
en 93 clases, **58/58** JavaScript, **11/11** de carga y **97/97** de migración en Python.
PDFBox verificó los **60 PDF** del corpus sin errores. Los resultados con Atlas y Claude
que siguen corresponden a los ensayos de la ola 8.

### Ola 8 · 14 de diciembre de 2026

| Entorno | Pruebas aprobadas | Evidencia |
|---|---|---|
| Regresión de 8H | **1101/1101** Java en 93 clases y **97/97** Python de migración | [Cierre de RF-64](../migration/8H-VERIFICACION.md#configuración-y-cierre) |
| Laboratorio de 8G | **58/58** JavaScript y **11/11** Python de carga | [Regresión de 8G](../migration/8G-PREPARACION.md#reproducción) |
| MongoDB Atlas M10 | **92/92** casos Java seleccionados y **122/122** comprobaciones de MongoDB | [Permisos, historial y memoria en 8D](../migration/OLA-8-AVANCE.md#8d-roles-y-datos-operativos) |

La [verificación posterior al corte](../migration/8H-VERIFICACION.md#resultado-del-corte) concilió 366 documentos en las seis colecciones. Pasaron **61/61** pruebas de integración y fallos en una copia aislada. RF-41 con Claude Opus 5.5 aprobó **30/30** preguntas con recuperación en Atlas, incluidas las nueve críticas, sin citas no vigentes.

Los recuentos de distintos entornos se superponen. La [evaluación anterior de RF-41 en Atlas con Claude](../migration/8E-EVALUACION.md) aprobó 28/30 preguntas, incluidas las nueve críticas, sin citas no vigentes. Tras corregir Q13 y Q19, la simulación pasó 30/30 de forma local y en Atlas. La [prueba dirigida con Claude](../migration/8E-EVALUACION.md#prueba-dirigida-con-claude-opus-55) pasó 3/3 (Q06, Q13 y Q19).

### Referencia local v1.0.2

La [estabilización local de **v1.0.2**](historico/estabilizacion-v1.0.2/README.md) del **14 de diciembre de 2026**
es la referencia para la migración a MongoDB Atlas. Cada fila indica cuántas pruebas o controles
pasaron de los ejecutados en ese entorno.

| Pruebas | Resultado | Alcance |
|---|---:|---|
| Java · unitarias y de capa web | **1037/1037** | 86 clases en Surefire |
| Java · integración local | **131/131** | 17 clases en Failsafe con MongoDB, PostgreSQL y el servicio de vectores |
| JavaScript | **42/42** | [Chat y actividad del agente](../src/test/js/) con Node.js |
| [Interfaz en Chromium](historico/estabilizacion-v1.0.2/interfaz.md) | **84/84** | 21 casos a 320 y 1440 px, con y sin JavaScript. Sin desbordamiento horizontal |
| [Corpus](historico/estabilizacion-v1.0.2/datos.md) | **60/60 PDF** | 55 políticas y 5 documentos de preguntas frecuentes |
| [Reglas de PostgreSQL](historico/estabilizacion-v1.0.2/datos.md) | **50/50** | Cero infracciones en los datos de referencia |

El verificador de entorno (RF-47) conservó los datos, índices y permisos de la aplicación.
Al repetir la carga se obtuvieron las mismas 87 FAQ y 227 secciones de políticas.
La [referencia de rendimiento](historico/estabilizacion-v1.0.2/README.md#rendimiento-local) reúne
[270 mediciones HTTP](historico/estabilizacion-v1.0.2/tiempos.csv) y [15 planes SQL](historico/estabilizacion-v1.0.2/planes.json).

### Calidad de la búsqueda y de las respuestas

**Serie histórica.** El banco de estas mediciones es anterior a la ampliación de Q15. No atribuyas las cifras a la medición vigente.

La [evaluación de 8H](../migration/8H-VERIFICACION.md#rf-41-después-del-corte) recuperó
FAQ y políticas del M10 y aisló las escrituras de prueba en una réplica local.
**RF-41 en v1.0.2** completó **30/30 preguntas en simulación** con recuperación real
de fuentes y sin llamadas a Claude. En ambas evaluaciones, 19 preguntas tienen referencias
documentales. Recall@3 exige una fuente de cada grupo esperado entre los tres primeros
resultados. MRR da más peso a las fuentes que aparecen primero.

| Modalidad | [Recall@3 local](historico/estabilizacion-v1.0.2/README.md#calidad-y-recuperación) | MRR local | [Recall@3 Atlas](../migration/8H-VERIFICACION.md#rf-41-después-del-corte) | MRR Atlas |
|---|---:|---:|---:|---:|
| Texto | 14/19 | 0,5132 | 14/19 | 0,5132 |
| Semántica | 17/19 | 0,7412 | 17/19 | 0,7982 |
| Híbrida | 19/19 | 0,8026 | 18/19 | 0,7368 |

Estas cifras se midieron con el banco anterior al 15 de diciembre de 2026. Desde entonces Q15
acepta también `POL-DEVO-002#1` y los valores pueden cambiar al repetir la medición.

El [verificador de MongoDB](../knowledge-base/carga/verificar_mongodb.py) usa otras diez
preguntas y acepta identificadores con los prefijos esperados. En texto, semántica e híbrida,
respectivamente, obtuvo **8/10, 10/10 y 9/10** en el laboratorio de v1.0.2 y **8/10, 9/10 y
9/10** en [Atlas durante 8H](../migration/8H-VERIFICACION.md#controles-de-servicio-y-aislamiento).
Las dos últimas modalidades exigen al menos nueve aciertos. Texto se informa sin umbral.

**Evaluación anterior con Claude.** El [cierre de RF-41](cierre-rf41.md) sobre
`b9b36be` consolidó **30/30 aciertos** tras completar dos dictámenes sobre las respuestas
originales. Hubo **28/30 aciertos estrictos** y [dos casos con observaciones leves](resultados-rf41-final.csv),
Q06 y Q22.

### 🧪 Cómo ejecutar las suites de pruebas

Estos comandos conservan las suites de referencia del laboratorio. Para la selección automatizada de CI en `main`, consulta el [flujo de CI](../.github/workflows/ci.yml). No deduzcas de una selección parcial el total de C. Mantén la consola y los informes en privado y comprueba que no contengan credenciales de prueba antes de compartir resultados.

1. **Java.** Las pruebas unitarias y de capa web se ejecutan sin Docker ni llamadas a Claude.

   ```powershell
   .\mvnw.cmd verify
   ```

2. **JavaScript y Python.** Desde la raíz, ejecuta los controles del chat, la actividad del agente, los índices y la carga del corpus.

   ```powershell
   node --test src/test/js/chat.test.js src/test/js/actividad-agente.test.js
   node --test data-models/mongodb-model/tests/conocimiento.test.cjs data-models/mongodb-model/tests/memoria.test.cjs knowledge-base/carga/tests/carga.test.js
   python -B -m unittest discover -s knowledge-base/carga/tests
   ```

3. **Migración en Python.** Las pruebas de [traslado y reversión](../migration/8G-PREPARACION.md#reproducción)
   se ejecutan sin iniciar el traslado. Con Python 3.13 y `uv`, prepara el entorno una sola vez
   y después ejecuta la suite.

   ```powershell
   uv venv --python 3.13 target/venv8f
   uv pip install --python target/venv8f/Scripts/python.exe -r migration/requirements.txt
   target/venv8f/Scripts/python.exe -B -m unittest discover -s migration/tests
   ```

4. **Integración local.** Usa una copia aislada con las dos bases de datos, el corpus, los roles,
   los operadores y las fechas al día. Confirma que el perfil de Spring y las conexiones no
   apunten al M10 operativo. Ejecuta una sola integración a la vez. El perfil Maven
   `integracion` también ejecuta las pruebas de Java del punto 1. Al actualizar la tabla,
   usa los totales de pruebas ejecutadas que informan Surefire y Failsafe en la misma
   corrida. Conserva la fecha, la versión y el enlace a sus evidencias.

   Para reproducir la selección de pruebas de integración de la tabla, sigue el [protocolo de v1.0.2](historico/estabilizacion-v1.0.2/README.md#repetición-en-una-copia-desechable).
   Para ejecutar el perfil completo en un entorno desechable, usa estos comandos.

   ```powershell
   docker compose up -d --wait mongod mongot postgres fechas embeddings
   .\mvnw.cmd verify -Pintegracion
   ```

5. **E2E del frontend v2.** La suite portable de [`e2e-agent/`](../e2e-agent/README.md) cubre los módulos `M1`–`M9` con un navegador real. Node.js 24 extrae el dataset, prepara el plan y consolida la evidencia. El agente ejecuta las acciones de interfaz. El preparador expande **257** casos en `--sin-llm` o **278** en `--completo`. M9 usa [`elevenlabs-local.mjs`](../e2e-agent/scripts/elevenlabs-local.mjs) y [`conexion-local.mjs`](../e2e-agent/scripts/conexion-local.mjs) y puede cerrar con 0 créditos del proveedor. La [skill portátil](../.agents/skills/wellmart-e2e-browser/SKILL.md) puede dirigir la misma corrida desde Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build o Visual Studio. El detalle de arranque, cobertura y conexión local sin LLM está en esa guía.

## 📋 Estado del proyecto

La [matriz de trazabilidad](matriz-trazabilidad.md) registra **68 requerimientos**
con 64 cerrados (incluidos RF-41 y RF-64), 2 unidos (RF-26 a RF-31 y RF-50 a RF-55) y 2 aprobados opcionales. Hay 311 aristas directas y 311 inversas. Las 413 rutas del inventario inverso incluyen 200 directas, 207 derivadas y 6 de soporte. RF-38 tiene 6 rutas. Entre los 19 términos técnicos figura MongoDB (9). La [ola 8](../migration/OLA-8-AVANCE.md)
cerró con el traslado a MongoDB Atlas. PostgreSQL 18 se sigue ejecutando localmente.

RF-40 (acceso remoto) y [RF-68](matriz-trazabilidad.md#rf-68-migración-opcional-a-cloud-sql)
(Cloud SQL) son opcionales y quedan fuera del plan de trabajo.

| | Entregable | Estado |
|:-:|---|---|
| · | Entorno local con Docker Compose | Disponible |
| · | [Documento base](wellmart-mongodb-rag-v1.docx) y requerimientos RF-01 a RF-68 | v0.61 · 90 páginas |
| · | Diagrama de arquitectura | Disponible |
| · | Modelo relacional y datos de PostgreSQL | Disponible |
| · | Modelo de datos de MongoDB: base de conocimiento, memoria y operadores | Disponible |
| · | Corpus de políticas y FAQs | Disponible |
| · | Guía de imagen corporativa | Disponible |
| · | Aplicación rag-mongodb-atlas-11labs: acceso, clientes, pedidos, fuentes, conversación e historial | Disponible |
| · | Carga del corpus en MongoDB y consultas de los tres tipos de búsqueda | Disponible |
| · | Los tres tipos de búsqueda dentro de la aplicación | Disponible |
| · | Reglas del agente, memoria de la conversación y memoria del cliente | Disponible |
| · | Interfaz del operador, con rastro, escalamiento y avisos de fallos | Disponible |
| · | Conversación, conexión, cierre, identidad, memoria e identificación del cliente (RF-51 a RF-57). [Verificación de 7A](historico/pruebas-7a/progreso/INDICE.md) | Disponible |
| · | Menú, catálogos y enlaces entre fichas (RF-58 a RF-62). [Matriz de trazabilidad](matriz-trazabilidad.md) | Disponible |
| · | RF-41 con Claude en [Atlas](../migration/8H-VERIFICACION.md#rf-41-después-del-corte) y en el [laboratorio](cierre-rf41.md) | Series históricas. [Cierre de RF-41](#evaluación-vigente) |
| · | [Guion de la demostración](../guided-demo/guion-demo.md) y [matriz de trazabilidad](matriz-trazabilidad.md) | Disponible |
| · | [Ensayo funcional de 7D](informe-7cd.md) y [ocho consultas de Compass Web](../guided-demo/compass-7d.md) | Disponible |
| · | Ola 6 · [Actividad del agente (RF-63)](rf-63-actividad-agente.md) y [criterios de identificación (RF-65)](rf-65-criterios-horizontales.md) | Disponible |
| · | Ola 7 · [Fuentes de la consulta (RF-66)](rf-66-fuentes-consulta.md) y [cliente identificado (RF-67)](rf-67-cliente-identificado.md) | Disponible |
| · | Ola 8 · [Migración a MongoDB Atlas (RF-64)](rf-64-mongodb-atlas.md) | Traslado verificado en la ola 8. [RF-64 cerrado con evaluación y balance](#evaluación-vigente) |

## ⚠ Notas y limitaciones

> [!WARNING]
> Limita cualquier limpieza a recursos desechables propios. Confirma la autorización y la recuperación antes de retirar datos.
> Las notas de Docker y Compass Web corresponden al laboratorio local. No hay TLS entre `mongod` y `mongot`. Los
> puertos de Compose se publican en `127.0.0.1`. El gRPC de mongot (27028) no se publica.
> La aplicación Java se ejecuta fuera de Compose. Usa `--server.address=127.0.0.1`
> como en el arranque indicado para limitar la escucha al equipo local.

1. **Versiones del laboratorio.** La combinación probada de forma local fue MongoDB Community
   Server 9.0.8 con `mongot` 1.79.1. El clúster M10 usa los servicios de búsqueda de Atlas.
2. **Compass Web no es oficial.** Es un port comunitario de Compass que funciona en el
   navegador. Permite explorar datos, hacer agregaciones y usar el shell. La sección "Search
   and Vector Search" de la pestaña Indexes no funciona con MongoDB Community:
   gestiona los índices de búsqueda desde el shell (botón *Open MongoDB shell*). Compass
   Desktop oficial se conecta con los parámetros anteriores y sí incluye esa interfaz.
3. **Contraseñas en la URI.** Las contraseñas se insertan tal cual en la URI de Compass Web.
   Evita los caracteres `@ : / ? # %`. Compass Web entra como administrador y su shell
   puede ejecutar cualquier comando; solo se publica en `127.0.0.1`. Para que el navegador
   pida usuario y contraseña, define `COMPASS_USERNAME` y `COMPASS_PASSWORD` en el archivo de entorno. Para
   quitar el shell, define `COMPASS_ENABLE_SHELL=false`.
4. **Datos de MongoDB en carpetas del proyecto.** `./data/mongo` guarda la base y
   `./data/mongot`, los índices de Search. Para borrar los datos, detén los servicios y
   vacía las dos carpetas. Si vacías solo `data/mongo`, los índices de `data/mongot`
   apuntarían a colecciones que ya no existen.
5. **Datos de PostgreSQL en `./data/postgres`.** Desde la versión 18 la imagen usa
   `/var/lib/postgresql/<versión>/docker`, así que Compose monta `/var/lib/postgresql` y
   no `/var/lib/postgresql/data`.
6. **Secretos de MongoDB en un volumen.** El keyfile y la contraseña de mongot viven en el
   volumen `mongo-secrets`, porque necesitan permisos 400 que una carpeta de Windows no
   conserva. `docker compose down -v` lo borra, y el siguiente `up` genera un keyfile nuevo
   sin afectar los datos.

### Diagnóstico del arranque de Atlas

Comprueba el [lanzador](../scripts/iniciar-atlas.ps1) desde la raíz, solo en una instalación autorizada.

| Señal | Comprobación y recuperación |
|---|---|
| Puerto 8081 ocupado | Identifica la instancia local que escucha antes de iniciar otra. Detén únicamente tu proceso. |
| Falta un valor o el destino no coincide | Revisa las claves obligatorias de la plantilla. Usa solo el nombre DNS de servicio en `WELLMART_ATLAS_HOST` y coteja `HostAtlas`. Ante discrepancias interrumpe el arranque. |
| Se rechaza el usuario o el rol | Comprueba `wellmart_app` y el rol de lectura `wellmart_copilot`. Mantén los permisos mínimos. |
| Error al compilar o varios JAR | Verifica Java 25 y repite la construcción en una copia limpia con un único artefacto. |
| Fallo de servicios | Comprueba Docker y el estado de `postgres` y `fechas`. Conserva los volúmenes. |
| Entrada vacía o salida con error | Usa el diálogo protegido solo si se cumplen las dos condiciones de arranque. Revisa el código de salida y el destino antes de reintentar. |

Consulta la [auditoría v1.3.0](historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md).

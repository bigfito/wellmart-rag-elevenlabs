# Wellmart ROC · Pruebas E2E del frontend v2

**Español (México)** · [English (US)](README.en.md)

La misma corrida puede dirigirla Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build o Visual Studio con una herramienta capaz de controlar un navegador real. Node.js 24 prepara datos y matrices y consolida la evidencia. El agente ejecuta las acciones de interfaz. No hay dependencias npm, controlador de navegador obligatorio ni cambios en la aplicación.

## Arranque

Trabajar desde la raíz del repositorio. Usar una instancia de pruebas con la [semilla SQL](../data-models/postgresql-model/02-datos-sinteticos.sql), catálogos e índices cargados, títulos de historial con citas y acceso seguro de operador. Consultar el [arranque del proyecto](../README.md). La URL habitual es `http://127.0.0.1:8081/login`. Indicar al agente el origen autorizado si es distinto. No reinicializar datos compartidos.

1. Dar al agente la [skill portátil](../.agents/skills/wellmart-e2e-browser/SKILL.md) y el [contrato](AGENTS.md). Si su entorno no descubre skills automáticamente, pedirle que lea ambos archivos por ruta desde la raíz. Elegir una corrida nueva, modo y módulos.
2. Ejecutar estos comandos una sola vez para la corrida. Omitir los códigos de módulo para incluir los nueve.

```sh
node e2e-agent/scripts/extraer-datos.mjs
node e2e-agent/scripts/preparar-corrida.mjs revision-v2 --sin-llm M1 M2 M3
```

3. Ejemplo de instrucción común para los seis agentes, con la corrida anterior preparada.

> Lee `.agents/skills/wellmart-e2e-browser/SKILL.md` y `e2e-agent/AGENTS.md`. Ejecuta los casos pendientes del plan revision-v2 en el entorno local de pruebas mediante el navegador activo. Respeta el modo del plan, registra evidencia por ID y consolida al terminar.

4. El agente genera los dos informes con el comando siguiente. Abrir `target/e2e-agent/revision-v2/INFORME.md` y revisar los conteos frente al plan.

```sh
node e2e-agent/scripts/consolidar-reporte.mjs revision-v2
```

El nombre de corrida admite letras ASCII, números, guiones y guiones bajos. Debe comenzar con letra o número y tener hasta 64 caracteres. El preparador rechaza reutilizar una carpeta. Para reanudar, usar su plan existente y ejecutar solo IDs pendientes. Para una repetición independiente, preparar otro nombre.

## Cobertura

| Módulo | Casos | Datos y comprobaciones |
|---|---:|---|
| [M1 · Acceso](suites/M1-acceso-sesion.md) | 7 | Login, sesión, navegación y errores |
| [M2 · Identificación](suites/M2-clientes-identificacion.md) | 10 | Cinco criterios, ambigüedad, validación y cambio |
| [M3 · Pedidos](suites/M3-pedidos.md) | 5 | Propiedad, importes y aviso unificado |
| [M4 · FAQs](suites/M4-faqs.md) | 63 | Tres tipos, siete órdenes, dos direcciones, tamaños y vigencia |
| [M5 · Políticas](suites/M5-politicas.md) | 96 | Tres tipos, doce órdenes, vigencia y anclas |
| [M6 · Historial](suites/M6-historial-fuentes.md) | 39 | Dos superficies, 36 combinaciones, lectura y evidencia |
| [M7 · Conversación](suites/M7-conversacion-ia.md) | 8 o 23 | Dos viewports y, en completo, 14 envíos y cierre |
| [M8 · Internacionalización](suites/M8-internacionalizacion.md) | 21 o 26 | Detección, selector, persistencia, catálogos, pedidos y conversación ES ↔ EN |
| [M9 · Voz ElevenLabs](suites/M9-voz-elevenlabs.md) | 8 o 9 | Agente híbrido ES/EN, Escuchar/Revisar, Leer la respuesta con sincronía al milisegundo y seguridad de la integración. La corrida sin proveedor usa 0 créditos. |

El [preparador](scripts/preparar-corrida.mjs) expande 257 casos en `--sin-llm` o 278 en `--completo`. El segundo modo requiere autorización explícita para usar Claude y persistir decisiones en el laboratorio. Usar una instancia con el proveedor real configurado de forma segura. Los turnos, los saludos y las despedidas pueden generar cargos. Para limitar la corrida de pago al módulo conversacional, usar `node e2e-agent/scripts/preparar-corrida.mjs conversacion-v2 --completo M7`.

## Internacionalización

La guía `suites/M8-internacionalizacion.md` detalla los 21 casos comunes y los cinco exclusivos de `--completo`. Para ejecutar solo M8 sin consumo, generar el dataset y preparar `node e2e-agent/scripts/preparar-corrida.mjs idiomas-01 --sin-llm M8`. Usar perfiles nuevos para las tres pruebas de detección y el servicio aislado para los cambios de idioma con el agente conectado.

## Voz sin créditos del proveedor

La guía `suites/M9-voz-elevenlabs.md` detalla los ocho casos comunes y el noveno exclusivo de `--completo`. Mantener los ocho primeros en local en ambos modos. Arrancar [`conexion-local.mjs`](scripts/conexion-local.mjs) y [`elevenlabs-local.mjs`](scripts/elevenlabs-local.mjs) en loopback. Ese par cubre el saludo, la despedida y los sustitutos HTTP y WebSocket locales de ElevenLabs. La corrida M9 sin proveedor gasta 0 créditos de ElevenLabs y 0 de Anthropic. Para preparar solo M9, generar el dataset y ejecutar `node e2e-agent/scripts/preparar-corrida.mjs voz-m9-01 --sin-llm M9`. Las notas más largas están en `docs/elevenlabs-voz.md`.

## Conexión local sin LLM

Para `--sin-llm` usar servicios e índices locales sin facturación. M7 y los casos de conversación de M8 requieren aislar el proveedor porque la aplicación solicita un saludo y una despedida incluso con cero consultas. El [servicio de conexión](scripts/conexion-local.mjs) escucha solo en loopback, acepta esas dos operaciones y rechaza otros mensajes. No prueba respuestas de Claude. No dirigir tráfico de instancias compartidas a este servicio.

Con las dependencias locales del proyecto ya disponibles, iniciar el servicio en una terminal.

```sh
node e2e-agent/scripts/conexion-local.mjs
```

En otra terminal, iniciar una **instancia dedicada** de la aplicación desde el host con estos argumentos. El valor `local` es un marcador inerte para que la validación de configuración permita conectar. No usar credenciales del proveedor. Mantener la dirección del servicio y el marcador juntos en esta ejecución. Si el puerto está ocupado, no reutilizar una instancia de configuración desconocida.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.ai.anthropic.base-url=http://127.0.0.1:18081 --spring.ai.anthropic.api-key=local"
```

En otros sistemas usar `./mvnw` con los mismos argumentos. Detener solo los procesos propios con Ctrl+C al finalizar. Sin aislamiento verificable seguir los bloqueos de M7 y M8. Las suites de lectura pueden ejecutarse por separado.

## Datos, evidencia y CI

El [extractor](scripts/extraer-datos.mjs) lee los [TXT de FAQs](../knowledge-base/fuentes/faqs), [TXT de políticas](../knowledge-base/fuentes/policies), los [catálogos ingleses](../knowledge-base/fuentes-en/), la semilla y las [preguntas de evaluación](../src/test/resources/evaluacion/preguntas.json). En `target/e2e-agent/dataset.json`, buscar por ID o número, no por posición. Para M8 usar `faqsEn`, `politicasEn`, `productosEn` y `paisesEn` con las mismas claves de negocio que sus pares en español.

- `faqs` contiene 87 registros con preguntas, alternativas, palabras clave y estado. `politicas` contiene 55 documentos con 227 anclas. `vigente` refleja estado editorial en la instantánea de referencia. Verificar las fechas del entorno por separado.
- `clientes` asocia 10 números por orden de inserción tras `RESTART IDENTITY` con folios propios y ajenos. `pedidos` incluye titular, líneas, envío y total calculado para los 35 folios. `productos` contiene 15 SKU y precios por código de `paises` con moneda.
- `preguntas` conserva 30 casos completos, incluidas abstenciones y fuentes prohibidas. Las entradas adversas adicionales de las suites citan los casos originales del repositorio.

Las salidas quedan bajo `target/e2e-agent/<corrida>/`, ignorado por Git. El [consolidador](scripts/consolidar-reporte.mjs) valida los [JSON individuales](plantillas/caso-resultado.schema.json), las capturas y la cobertura del plan. Los códigos de salida son `0` si todo pasa, `1` si hay fallas o bloqueos con informe y `2` por datos inválidos o incompletos. Sin plan acepta una colección manual y declara cobertura sin verificar. El informe JSON incluye todos los casos y conteos. Las fallas mixtas se muestran en ambas secciones de mejora y se cuentan una vez.

Para comprobar la infraestructura sin navegador ni proveedor, ejecutar las autopruebas. El verificador de enlaces utiliza el inventario de Git. Incluir los archivos nuevos con `git add -N -- e2e-agent .agents/skills/wellmart-e2e-browser` si aún no figuran en él.

```sh
node e2e-agent/scripts/extraer-datos.mjs
node --test e2e-agent/scripts/*.test.mjs
node scripts/ci/verificar-enlaces.mjs
```

# Contrato de ejecución de Wellmart ROC

Se aplica a Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build y Visual Studio. Seguir la [skill de navegador](../.agents/skills/wellmart-e2e-browser/SKILL.md) y el [índice de suites](README.es.md#cobertura). El usuario define origen, alcance y modo. En ausencia de autorización de consumo usar `--sin-llm`. Nunca cambiar de modo durante una corrida. La cobertura vigente es M1–M9 (257 casos en `--sin-llm` y 278 en `--completo`). M9 usa [`elevenlabs-local.mjs`](scripts/elevenlabs-local.mjs) y [`conexion-local.mjs`](scripts/conexion-local.mjs); en `--sin-llm` los ocho casos comunes gastan 0 créditos. El noveno caso de `--completo` exige autorización independiente. Las notas de voz están en `docs/elevenlabs-voz.es.md`.

## Antes de ejecutar

- Generar el dataset y el plan según la [guía](README.es.md#arranque) si aún no existen. Leer `plan.json` del directorio de corrida. Los nombres de caso y viewports son literales. Las letras variables de las suites representan ejes del plan.
- Detectar las capacidades de la herramienta activa y verificar el control real con navegación y una lectura visible. Registrar el agente y la combinación real de herramienta y navegador. Si falta control, ejecutar `node e2e-agent/scripts/preparar-corrida.mjs CORRIDA --sin-navegador "AGENTE"` sustituyendo ambos nombres. Solo bloquea pendientes. Consolidar y detenerse. No sustituir la interfaz con curl, peticiones directas, HTML estático o resultados de autopruebas.
- Usar una sesión aislada. Pedir intervención segura para el acceso si procede. Nunca leer o guardar secretos, cookies, cabeceras, cuerpos privados, archivos de entorno ni datos personales reales. No modificar fuentes, índices, base de datos ni configuración para forzar resultados. Las únicas escrituras de negocio son las previstas mediante la interfaz de pruebas autorizada.
- Comparar la semilla con la sesión. Si los números difieren, verificar al titular por correo antes de continuar. Bloquear los cruces de identidad ambiguos. No confundir falta de datos con un resultado esperado.

## Por cada ID

Seguir el orden del plan y las precondiciones del módulo. Mantener la sesión cuando el caso dependa del anterior. Esperar estados perceptibles y renovar las referencias tras recargas. Limitar cada espera a 30 segundos para UI y 180 segundos para respuestas del modelo, salvo un límite explícito del entorno. Al agotarse, inspeccionar mensajes, actividad, consola y red antes de decidir. No reenviar turnos o decisiones automáticamente.

Guardar enseguida `casos/<ID>.json` en UTF-8 con LF según el [esquema](plantillas/caso-resultado.schema.json). La captura debe existir en `capturas/`, con nombre portable, idealmente el ID. Recortar o enmascarar antes de persistir. No guardar originales sensibles ni rutas absolutas. Revisar manualmente que el contenido sea seguro. La validación de rutas no analiza los píxeles.

| Estado | Evidencia mínima |
|---|---|
| `PASA` | Todos los criterios comprobados en el navegador, resultado concreto y captura saneada. |
| `FALLA` | Desviación reproducible u observada con evidencia suficiente. Adjuntar captura y diagnóstico completo. |
| `BLOQUEADA` | Indicar la causa y lo que quedó sin observar. Si no hay captura segura, usar `null`. Sin navegador indicar `ninguna` y el viewport previsto. |

Registrar en `datosUsados` referencias del dataset y parámetros, nunca credenciales. Usar listas de errores de consola y red por caso, sin cabeceras ni valores privados. Si no hay acceso a una señal, consignarlo en `observado` y bloquear la comprobación que dependa de ella. Un arreglo vacío por sí solo no prueba ausencia de errores. Un ID que agrupa varios pasos exige evidencia de todos. Dar prioridad a una falla comprobada sobre un bloqueo posterior.

Ejemplo de formato para una prueba impedida, sin afirmar una ejecución.

```json
{
  "id": "M1-01",
  "modulo": "M1",
  "agente": "Codex",
  "herramientaNavegador": "ninguna",
  "modo": "--sin-llm",
  "estado": "BLOQUEADA",
  "viewport": "1440x900",
  "datosUsados": [],
  "esperado": "Validación visible y foco en el primer campo vacío",
  "observado": "Sin navegador controlable. Viewport previsto, red y consola sin observar.",
  "erroresConsola": [],
  "erroresRed": [],
  "captura": null
}
```

Para `FALLA` añadir `capaDefecto`, `severidad` (`critica`, `alta`, `media` o `baja`), `causaRaiz`, `mejoraPropuesta` y `archivoSospechoso` relativo al repositorio. Diferenciar evidencia e hipótesis. Fundamentar la causa en observaciones, declarar incertidumbres y proponer una corrección verificable. No inventar archivos. Si no se identifica uno, usar `pendiente` y explicar el límite.

- `frontend` si el estado o respuesta correcta se representa mal o se envía una acción incorrecta.
- `backend` si la solicitud observada es correcta y el servicio incumple el contrato.
- `datos_entorno` si se demuestra un defecto de semilla, índice o configuración.
- `mixto` si existen evidencias de problemas en ambas capas.

## Cierre

Consolidar con `node e2e-agent/scripts/consolidar-reporte.mjs CORRIDA`. Corregir errores de formato sin alterar observaciones. No borrar IDs ni modificar el plan para conseguir un informe verde. Comunicar alcance, herramienta, modo, conteos, turnos enviados, bloqueos y rutas relativas a `INFORME.md` y `resultados.json`. No publicar evidencias ni versionar salidas.

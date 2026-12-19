# Ejecución de pruebas de Wellmart ROC · 7A

[English](README.md) · **Español (México)**

El [cierre técnico de 7A](progreso/INDICE.es.md) reúne los 37 casos aplicables y los resultados acumulados de diciembre de 2026. Los identificadores que aparecen a continuación son ejemplos de esa etapa. Para repetir las pruebas, usa una copia de prueba aislada y un identificador nuevo. La verificación del entorno elimina y recrea la base desechable de las pruebas de humo.

1. Lee [PLAN.md](PLAN.es.md) y [CASOS.md](CASOS.es.md). Si usas el ZIP, extráelo desde la raíz del repositorio de la versión acordada. Los enlaces al corpus y a las fichas requieren el proyecto local.
2. Desde la raíz, reserva un ID nuevo por versión e intento. El script administra el registro. No ejecuta Maven, la aplicación ni pruebas del modelo.

```powershell
$run = '7A-b5e9204-01'
.\docs\pruebas-7a\registro.ps1 -Accion Preparar -Corrida $run
.\docs\pruebas-7a\registro.ps1 -Accion Resumen -Corrida $run
```

3. Completa el encabezado en `target/pruebas-7a/<ID>/informe.md`. Registra por separado la versión de la instancia y sus servicios. Ejecuta P y asigna [los prompts](PROMPTS.es.md) a chats nuevos según la capacidad elegida.
4. Cada bloque tiene una carpeta P, A, B, C o S con su propio `casos.csv` en la corrida. Conserva las columnas, el orden de las filas, la codificación UTF-8 y el delimitador de punto y coma. Cierra el CSV antes de pasar el control a otro ejecutor. Mantén el trabajo fuera de Git. No ejecutes `mvn clean` ni borres `target` durante una corrida. Guarda una copia del informe saneado en una ubicación permanente antes de limpiar la compilación.
5. El responsable de cada caso actualiza el registro y guarda junto a él un archivo de texto o captura con evidencia saneada. Para varias evidencias, usa un índice como `A04.md`. Registra también el motivo y la acción que desbloquearía cada caso bloqueado. Evita datos de acceso, nombres personales reales o cadenas que una hoja de cálculo interprete como fórmulas.
6. Para reanudar, ejecuta solo `Resumen` con el mismo ID. Comprueba que el SHA, las sesiones y los datos siguen siendo los iniciales. Si se perdió el contexto, restablece las condiciones iniciales y registra el ajuste en las notas. Si cambió el SHA, inicia otra corrida. Conserva los resultados previos.
7. Tras el bloque S, vuelve a ejecutar `Resumen`. El script comprueba la integridad del registro y la presencia de archivos. El equipo de coordinación revisa su contenido, valida los resultados reales y firma el dictamen en `informe.md`.

| Campo editable | Contenido |
|---|---|
| Estado | PENDIENTE, PASA, FALLA o BLOQUEADA |
| Ejecutor | Alias del responsable |
| Medio | REAL, AUTOMATICA, AISLADA, MIXTA o SIN_ACCESO. MIXTA debe incluir el recorrido real y separar la evidencia complementaria. SIN_ACCESO solo corresponde a un bloqueo. |
| Observado | Resultado concreto, variaciones y desviación respecto del esperado |
| Evidencia | Nombre de un archivo no vacío en la misma carpeta, por ejemplo `B04.md` |
| Incidencia | ID existente o referencia provisional, por ejemplo `7A-B04-01`, obligatoria si falla |
| Gravedad | CRITICA, ALTA, MEDIA o BAJA cuando falla |

**Entregable de cierre.** Identifica la versión, fecha, ejecutores, modelo y entorno. Separa los resultados por bloque, ejecuciones reales, simulaciones, omisiones y gastos disponibles. Indica la situación de INC-001 a INC-003 y RF-66/67, defectos por gravedad con evidencia, restauración, responsable del siguiente paso y dictamen. La plantilla está en [progreso](progreso/_PLANTILLA.es.md).

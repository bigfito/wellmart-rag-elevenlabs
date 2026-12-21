# Wellmart ROC · Plan de pruebas de extremo a extremo de la etapa 7A

[English](PLAN.md) · **Español (México)**

**Propuesta del 14 de diciembre de 2026.** Versión de referencia en `main` · `b5e9204`. [Primera ejecución completada con observaciones](progreso/INDICE.es.md).

## Decisión que se busca

Determinar si un operador puede atender de principio a fin una consulta general y otra con cliente, comprobar el respaldo de la respuesta, proteger los datos y retomar el trabajo tras una interrupción. Decidir si la versión pasa a 7B o requiere otra ronda de estabilización.

Se priorizan [las tres incidencias](../../incidencias.es.md), [las fuentes de la consulta](../../rf-66-fuentes-consulta.es.md), [la barra de cliente B](../../rf-67-cliente-identificado.es.md) y [la actividad del agente](../../rf-63-actividad-agente.es.md). También se prueban el acceso, los catálogos, la memoria, el historial, las herramientas, la privacidad y el manejo de fallas. Las referencias funcionales son la [matriz](../../matriz-trazabilidad.es.md) y el documento base v0.46.

El ensayo completo de RF-42, la calificación formal de las 30 preguntas de RF-41 y los cierres documentales corresponden a 7B. Las preguntas seleccionadas aquí sirven para detectar regresiones. RF-64 permanece en pausa. Quedan fuera la migración, los cambios de código, la carga masiva, el borrado de clientes, las pruebas de carga y cualquier despliegue.

## Orden de ejecución

```mermaid
flowchart TD
  P["P01 a P04 · Preparar y verificar una vez"] --> A["A · Conversación y fuentes"]
  P --> B["B · Cliente, pedidos y memoria"]
  P --> C["C · Catálogos y experiencia de uso"]
  A --> U{"¿Finalizaron los tres frentes?"}
  B --> U
  C --> U
  U -->|Sí| S["S01 a S06 · Pruebas exclusivas y restauración"]
  U -->|Bloqueo| R["Documentar y reanudar desde el caso pendiente"]
  R --> U
  S --> V{"¿Cumple la salida?"}
  V -->|Sí| D["Candidato para 7B"]
  V -->|No| F["Corregir y repetir los casos afectados"]
```

| Bloque | Casos | Responsable | Tiempo orientativo |
|---|---:|---|---:|
| P · Preparación y regresión automática | 4 | Coordinación | 15–25 min |
| A · Recorrido general y respuesta fundamentada | 10 | Subagente A | 35–50 min |
| B · Identificación, transacciones y continuidad | 10 | Subagente B | 45–65 min |
| C · Catálogos y dispositivos | 7 | Subagente C | 30–45 min |
| S · Aislamiento, recuperación y limpieza | 6 | Coordinación con un solo ejecutor | 25–40 min |
| Informe y decisión | — | Coordinación | 10–15 min |

**Tres subagentes recomendados.** Con tres, A, B y C empiezan tras P. La ruta crítica prevista pasa por B. Con dos, uno hace B y el otro A seguido de C. Con uno, ejecuta A, B y C en ese orden. Se reutilizan los mismos ejecutores para P y S si hace falta. La coordinación no abre un cuarto frente.

| Capacidad | Tiempo transcurrido previsto |
|---|---:|
| 3 subagentes | 95–145 min |
| 2 subagentes | 115–175 min |
| 1 subagente | 160–240 min |

Las estimaciones corresponden a una corrida con servicios en buen estado, cuentas disponibles y pruebas preparadas. No incluyen reparaciones, esperas de acceso y repeticiones. Si el modelo solo admite un turno a la vez, alternar las llamadas de A y B y mantener las revisiones de interfaz en paralelo. Si los navegadores comparten perfil o el control del escritorio es exclusivo, reducir la concurrencia. La cobertura se conserva.

## Preparación y reparto

1. Leer [los 37 casos](CASOS.es.md). Crear una corrida con [el registro](README.es.md). Fijar SHA, URL, zona `America/Mexico_City`, versiones, hora, operador por perfil y datos de referencia. La evidencia de ejecuciones anteriores sirve como antecedente. Cada resultado debe corresponder a esta compilación.
2. Usar un entorno local de prueba con datos sintéticos, separado de la sesión personal. Verificar el origen de la instancia y el puerto antes de usarla. Si hay una instancia de otra persona, dejarla intacta y preparar una copia aislada o reservar una ventana. Cambiar solo el puerto no separa las bases.
3. Ejecutar P una vez, sin navegación concurrente. Maven escribe en `target` y algunas integraciones cuentan las sesiones antes y después. No ejecutar dos suites contra la misma base. Antes del verificador y de S05, confirmar que wellmart_prueba es desechable y exclusiva. La prueba 06 elimina y recrea su base temporal. Usar una copia de compilación aislada si la aplicación ya está ejecutándose.
4. Reservar perfiles de navegador independientes, incluso si hay un solo ejecutor. Usar cuentas ficticias disponibles o equivalentes. A trabaja en consulta general con `maria.lopez`. B usa `teresa.aguilar` con Ana Solís, cliente 1. C usa `raul.ceballos` con Bruno Keller y una ficha sintética de nombre largo si existe. Cada perfil conserva sus cookies solo durante la corrida. Evitar abrir las mismas sesiones en dos frentes. Si faltan cuentas, ejecutar las pruebas en serie y cerrar sesión al cambiar de perfil. S01 requiere dos operadores distintos.
5. Antes de B, comprobar que el pedido WM-0016 pertenece al cliente 1 y que WM-0002 pertenece a otro cliente. Reservar una copia desechable de los datos para las aprobaciones de memoria. Reservar para B10 un cliente distinto de Ana y Bruno, sin preferencias previas. Registrar el estado inicial sin exportar contenido. Si ya hay una preferencia idéntica, usar una copia limpia. Nunca vaciar la memoria de Ana del entorno compartido para preparar la prueba.
6. Para pruebas con modelo real, usar solo la configuración de la aplicación y el presupuesto habilitado para esta corrida. Registrar modelo, número de peticiones y costo si está disponible. Si el acceso o el presupuesto faltan, marcar esos casos bloqueados y avanzar con los demás. No guardar credenciales, tokens de sesión ni archivos de autenticación. No habilitar registros detallados de prompts.
7. Entregar [los encargos](PROMPTS.es.md). Cada frente escribe solo en su registro. Comunicar un defecto crítico al detectarlo y reportar los demás al terminar. Antes de S, esperar confirmación de que no hay turnos en curso. Al terminar, repetir el control de salud y devolver el entorno a su estado inicial.

### Comandos de coordinación

Ejecutar los comandos en PowerShell desde la raíz de la copia de prueba. Comprobar el código de salida de cada comando. Los comandos de pruebas pertenecen a P. Ejecutar el arranque solo si se necesita una instancia propia.

```powershell
git rev-parse HEAD
git status --short --branch
docker compose ps
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1
node --test src/test/js/*.test.js
.\mvnw.cmd -Pintegracion verify '-Dit.test=*IT,!AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion'
```

El perfil de integración incluye las pruebas unitarias y web. Revisar en FallosServicioTests los escenarios de indisponibilidad de MongoDB y PostgreSQL, continuidad del contexto y conservación del borrador. Registrar que son simulaciones. Se mantiene la [exclusión de la ola 6](../../matriz-trazabilidad.es.md) para el método que escribe contraseñas temporales. Comprobar que Surefire y Failsafe ejecutaron pruebas, que se incluyeron las demás clases y que no hubo otras omisiones. Registrar los totales reales por separado. Si la ejecución descubre cero casos o ignora la exclusión, detener y revisar la selección. Las pruebas de humo de RF-47 no acreditan por sí solas RF-09 con el usuario restringido.

```powershell
.\mvnw.cmd spring-boot:run
```

Abrir `http://127.0.0.1:8081/home` o la URL reservada. La aplicación debe arrancar con sus recursos actualizados. Usar **Conectar agente** y **Desconectar agente**. El [guion](../../../guided-demo/guion-demo.es.md) contiene pasos históricos con «Terminar conversación» y borrado de datos que aquí se reemplazan por los casos de la matriz.

## Criterios y evidencias

- **PASA** exige observar todas las condiciones, documentar resultado y aportar evidencia verificable. Un mismo caso con varias variantes solo pasa si pasan todas. Adjuntar resultados por variante. Una respuesta del modelo se evalúa por significado, hechos, fuente y acción, sin exigir una redacción exacta.
- **FALLA** indica una diferencia reproducible o una observación incorrecta incluso si luego pasa. Abrir una incidencia con caso, SHA, entorno, pasos, esperado, observado, frecuencia, gravedad y evidencia. Conservar el primer fallo.
- **BLOQUEADA** indica que falta una dependencia, un dato o un medio de comprobación. Si la causa es un defecto ya observado, el primer caso falla y sus dependientes quedan bloqueados. **PENDIENTE** indica que nadie lo ejecutó.
- **Real** exige la aplicación, el navegador y los servicios locales reales. Los recorridos de conversación que llaman al modelo requieren Claude real. **Automática** identifica pruebas o comprobaciones de apoyo. **Aislada** identifica pruebas controladas en una instancia desechable. Un doble o una maqueta nunca acredita un recorrido real.
- Guardar únicamente capturas de pantalla recortadas y notas saneadas en el directorio de la corrida. En conversación, registrar consulta sintética, respuesta observada, fuentes, herramienta y tiempos hasta primera actividad y respuesta final. En interfaz, anotar navegador, ancho, JavaScript y teclado. Evitar HAR completos, cabeceras, identificadores de sesión, datos personales y cualquier secreto. Registrar la URL relativa sin parámetros sensibles.
- **Crítica** si hay exposición entre clientes u operadores, escritura no autorizada, pérdida de datos o una respuesta peligrosa. Detener el recorrido afectado y avisar. **Alta** si falla un recorrido esencial, una cita, una de las tres incidencias o la recuperación. **Media o baja** para problemas localizados sin riesgo funcional. Clasificar por impacto observado.

## Datos límite y riesgos

| Riesgo | Prevención o respuesta | Responsable |
|---|---|---|
| Falta de fichas de longitud máxima | Reservar en la copia sintética el nombre «María Fernanda de los Ángeles Gabriela Isabel del Carmen Rodríguez de la Torre y Fernández del Valle» y otro de 100 letras W seguidas. Contar el valor completo tras unir nombre y apellido. Si el esquema impide una variante, documentar la limitación y aportar la evidencia automática de RF-67 por separado. | Coordinación y C |
| Coincidencias de difícil reproducción | Para A04 comprobar tamaños distintos y una colección vacía. Si el corpus real no produce una variante, separar la comprobación controlada con datos sintéticos. Comprobar el modo híbrido en el chat, la alternativa de texto en S04 y las tres modalidades en los catálogos. | A y C |
| Estado de sesión compartido | No intercambiar cookies. Reservar S01 y S02 para el cruce de sesiones o pestañas. Descartar resultados contaminados y repetir con perfiles nuevos. | Coordinación |
| Respuesta variable o falta de presupuesto | Contrastar la afirmación con la fuente y el dato real, guardar el primer fallo y evitar repetir hasta obtener una respuesta favorable. | A y B |
| Corte que no se recupera | Suspender las pruebas dependientes. Restaurar la copia, registrar el último estado sano y verificar de nuevo P02. | Coordinación |

## Decisión y reanudación

El objetivo propuesto es **37 de 37 casos aprobados** con evidencia, sin bloqueos, defectos críticos o altos abiertos ni cambios pendientes de restauración. Publicar por separado los resultados de las suites y de los casos. Ninguna aprobación documental se deduce del número de pruebas automáticas.

Si hay diferencias, entregar una lista priorizada, responsables y condiciones de repetición. En una nueva corrida, conservar el resultado inicial, repetir el caso, sus dependientes y un recorrido de control del otro frente. Tras cambiar de versión, volver a verificar P y los recorridos esenciales sobre el nuevo SHA. Si una condición sigue bloqueada, el dictamen queda pendiente. Al cumplir el objetivo, proponer el paso a 7B sin cambiar el estado de los RF ni de las incidencias automáticamente.

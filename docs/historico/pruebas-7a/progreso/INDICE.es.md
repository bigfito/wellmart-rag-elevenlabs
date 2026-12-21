# Cierre técnico de 7A

[English](INDICE.md) · **Español (México)**

**37 de 37 casos aplicables con resultado favorable acumulado.** El 14 de diciembre de 2026 se retiró C08 del alcance por decisión del responsable del proyecto. La tabla combina el [ensayo inicial](informe-7A-b5e9204-01.es.md) con la [repetición dirigida](informe-7A.1-real-01.es.md). Los informes originales conservan la evidencia de cada versión.

| Bloque | Pasan | Fallan | Bloqueados |
|---|---:|---:|---:|
| Preparación | 4 | 0 | 0 |
| Conversación general | 10 | 0 | 0 |
| Cliente, pedidos y memoria | 10 | 0 | 0 |
| Interfaz y catálogos | 7 | 0 | 0 |
| Comprobaciones exclusivas y cierre | 6 | 0 | 0 |
| **Total** | **37** | **0** | **0** |

## Verificación de 7A.1 · 14 de diciembre de 2026

Los mismos subagentes de conversación, clientes e interfaz corrigieron [INC-004, INC-005 e INC-006](../../../incidencias.es.md), respectivamente. El equipo de coordinación revisó el código y comprobó que los once archivos de código y pruebas cambiados coincidieran con la copia ensayada.

| Control | Resultado |
|---|---|
| Surefire | 1 020 de 1 020 |
| Failsafe | 131 de 131 en 17 clases. Misma exclusión de alta de operadores que en 7A |
| Node | 42 de 42 |
| Chromium con plantillas MVC y transporte simulado | 14 de 14 a 320 y 1440 px. Se reprodujo el defecto anterior y se comprobó el rechazo de una respuesta alterada |
| Chromium conectado a Spring Boot con modelo simulado | Inicio de sesión, identificación, escalamiento, capacidades, fallo inducido de vectores, alternativa por texto, recuperación híbrida y recarga sin duplicados |

La primera ejecución de Java reveló dos pruebas dependientes de números de evento fijos y una sesión sin revalidación de cliente. Los dobles ahora generan eventos controlados y la prueba exige rechazo del cliente ausente. Se repuso el documento de preguntas que faltaba en la copia. La preparación del primer intento de integración falló porque faltaban las cuatro cuentas de demostración. Se crearon cuentas sintéticas y se repitió el bloque completo.

Se usaron bases de prueba independientes y el servicio local de embeddings para las consultas normales. El fallo se indujo en la aplicación de prueba. Se retiraron los recursos temporales y se mantuvo el proceso habitual de 8081. Se hicieron **cero llamadas adicionales a Claude**.

## Repetición dirigida con modelo real

En la corrida posterior `7A.1-real-01` se usaron las 10 solicitudes adicionales autorizadas. A05, B07 y S04 pasaron. No quedan casos bloqueados dentro del alcance vigente.

## Dictamen de coordinación · 14 de diciembre de 2026

**Se cierra 7A y se inicia 7B.** La versión de referencia es `cb0fb48`. Las huellas de los once archivos modificados de código y pruebas coinciden con las de la repetición dirigida. En una copia limpia de esa versión pasaron el verificador de entorno RF-47, las 1 020 pruebas de Java y las 42 de Node. Se conserva el resultado de las 131 pruebas de integración sobre el mismo código y la comprobación real de los tres recorridos corregidos.

Los 37 resultados son acumulados. No se repitió la matriz completa en una sola corrida. El cierre cubre la aplicación local y mantiene RF-64 fuera del trabajo activo. La evaluación formal RF-41 y el ensayo RF-42 se registran por separado en 7B.

[Instrucciones y registro](../README.es.md) · [Matriz de casos](../CASOS.es.md) · [Plantilla](_PLANTILLA.es.md)

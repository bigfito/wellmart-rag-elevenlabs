# Integridad y permisos de datos

**Español (México)** · [English (US)](datos.en.md)

Sobre la revisión `d4242f7` se comparó cada archivo de `knowledge-base/fuentes/` con el PDF homónimo de `src/main/resources/` mediante extracción con PDFium, normalización Unicode NFC y eliminación de espacios. Coincidieron los 60 pares en sus 102 páginas. Los cinco documentos de FAQ contienen 87 preguntas en 37 páginas. Las 55 políticas contienen 227 secciones en 65 páginas.

El control de RF-47 toma dos lecturas de una misma instancia desechable. Compara huellas SHA-256 por colección y por tabla, incluidos los campos temporales. En MongoDB usa JSON extendido y orden por identificador. En PostgreSQL ordena las filas como JSONB con la intercalación C, la zona horaria de la Ciudad de México y una transacción de lectura repetible. Descarta cualquier comparación entre instancias distintas. No imprime datos de clientes ni credenciales.

El análisis de permisos contrasta los privilegios declarados y la asignación efectiva. No ensaya escrituras. La ausencia de la base de prueba se verifica en los dos extremos, sin instrumentar el interior de la ejecución de RF-47.

### Comparación de RF-47 del 14 de diciembre de 2026

Las dos capturas, tomadas en los mismos contenedores, son idénticas byte a byte. Las huellas de los datos, índices y validadores comparados se conservaron. La base desechable `wellmart_prueba` estaba ausente antes y después.

| Control | Resultado antes y después |
|---|---|
| MongoDB | Seis colecciones y 318 documentos. 87 FAQ (85 activas), 227 secciones (215 activas), cuatro operadores y cero sesiones, eventos o memorias. |
| Índices MongoDB | 14 índices ordinarios explícitos, seis validadores y siete índices de búsqueda en estado READY y consultables. |
| Roles MongoDB | `wellmart_app`, `wellmart_alta` y `wellmart_pruebas` coinciden con las asignaciones del script 07. |
| PostgreSQL | 5 773 filas en 12 tablas, 30 índices válidos y 50 reglas sin infracciones. La fecha de referencia fue 2026-12-14 en ambas capturas. |
| Permisos PostgreSQL | `wellmart_copilot` con transacciones de solo lectura de forma predeterminada. SELECT sobre seis vistas, sin SELECT directo sobre las 12 tablas ni privilegios INSERT, UPDATE, DELETE o TRUNCATE en estos 18 objetos. |

La huella SHA-256 de ambas capturas de control, que incluye la identidad seudonimizada de la instancia, es `4624d5721fcb1c968302af332a6ec3c67a6939e7a8178523a3eba07bd7641797`. Esta huella sirve para comparar el par de la corrida. No se espera la misma huella global en otros contenedores.

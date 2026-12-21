# Estabilización de la interfaz · v1.0.2

**Español (México)** · [English (US)](interfaz.en.md)

Chromium 159.0.8154.6, aplicación local aislada. Pasaron 84/84 controles funcionales sin desbordamiento horizontal del documento. Se registraron 0 errores de JS, 0 respuestas HTTP de error (excepto el favicon) y 0 solicitudes bloqueadas por el aislamiento.

Se usaron sesiones independientes. Los tiempos incluyen interacción y navegación desde Playwright. Las tablas pueden desplazarse internamente. Se excluyen el modelo de pago, la conexión y la evaluación de respuestas. La prueba usa el cliente sintético de referencia con pedidos y busca «devoluciones» por texto completo en ambos catálogos.

| Ancho (px) | JS | Caso | Resultado | Desbordamiento (px) | Tiempo (ms) |
|---:|---|---|---|---:|---:|
| 1440 | Sí | Acceso protegido | Pasa | 0 | 401 |
| 1440 | Sí | Sesión y cinco filtros | Pasa | 0 | 852 |
| 1440 | Sí | Validación de número y color de error | Pasa | 0 | 109 |
| 1440 | Sí | Identificación y contacto contraído | Pasa | 0 | 325 |
| 1440 | Sí | Despliegue de contacto | Pasa | 0 | 45 |
| 1440 | Sí | Conteo y lista de pedidos | Pasa | 0 | 177 |
| 1440 | Sí | Detalle de pedido | Pasa | 0 | 188 |
| 1440 | Sí | Historial con cliente | Pasa | 0 | 84 |
| 1440 | Sí | FAQ · listado | Pasa | 0 | 130 |
| 1440 | Sí | FAQ · texto completo | Pasa | 0 | 266 |
| 1440 | Sí | FAQ · ficha | Pasa | 0 | 148 |
| 1440 | Sí | FAQ · retorno con criterios | Pasa | 0 | 164 |
| 1440 | Sí | Políticas · listado | Pasa | 0 | 130 |
| 1440 | Sí | Políticas · texto completo | Pasa | 0 | 696 |
| 1440 | Sí | Políticas · ficha | Pasa | 0 | 147 |
| 1440 | Sí | Políticas · retorno con criterios | Pasa | 0 | 179 |
| 1440 | Sí | Conservación de cliente | Pasa | 0 | 174 |
| 1440 | Sí | Retirada de cliente | Pasa | 0 | 169 |
| 1440 | Sí | Pedidos sin cliente | Pasa | 0 | 62 |
| 1440 | Sí | Cierre de sesión | Pasa | 0 | 142 |
| 1440 | Sí | Bloqueo tras salir | Pasa | 0 | 72 |
| 1440 | No | Acceso protegido | Pasa | 0 | 88 |
| 1440 | No | Sesión y cinco filtros | Pasa | 0 | 426 |
| 1440 | No | Validación de número y color de error | Pasa | 0 | 241 |
| 1440 | No | Identificación y contacto contraído | Pasa | 0 | 177 |
| 1440 | No | Despliegue de contacto | Pasa | 0 | 44 |
| 1440 | No | Conteo y lista de pedidos | Pasa | 0 | 175 |
| 1440 | No | Detalle de pedido | Pasa | 0 | 165 |
| 1440 | No | Historial con cliente | Pasa | 0 | 68 |
| 1440 | No | FAQ · listado | Pasa | 0 | 97 |
| 1440 | No | FAQ · texto completo | Pasa | 0 | 240 |
| 1440 | No | FAQ · ficha | Pasa | 0 | 140 |
| 1440 | No | FAQ · retorno con criterios | Pasa | 0 | 128 |
| 1440 | No | Políticas · listado | Pasa | 0 | 94 |
| 1440 | No | Políticas · texto completo | Pasa | 0 | 268 |
| 1440 | No | Políticas · ficha | Pasa | 0 | 138 |
| 1440 | No | Políticas · retorno con criterios | Pasa | 0 | 159 |
| 1440 | No | Conservación de cliente | Pasa | 0 | 123 |
| 1440 | No | Retirada de cliente | Pasa | 0 | 163 |
| 1440 | No | Pedidos sin cliente | Pasa | 0 | 60 |
| 1440 | No | Cierre de sesión | Pasa | 0 | 117 |
| 1440 | No | Bloqueo tras salir | Pasa | 0 | 41 |
| 320 | Sí | Acceso protegido | Pasa | 0 | 112 |
| 320 | Sí | Sesión y cinco filtros | Pasa | 0 | 401 |
| 320 | Sí | Validación de número y color de error | Pasa | 0 | 136 |
| 320 | Sí | Identificación y contacto contraído | Pasa | 0 | 194 |
| 320 | Sí | Despliegue de contacto | Pasa | 0 | 45 |
| 320 | Sí | Conteo y lista de pedidos | Pasa | 0 | 147 |
| 320 | Sí | Detalle de pedido | Pasa | 0 | 151 |
| 320 | Sí | Historial con cliente | Pasa | 0 | 65 |
| 320 | Sí | FAQ · listado | Pasa | 0 | 103 |
| 320 | Sí | FAQ · texto completo | Pasa | 0 | 237 |
| 320 | Sí | FAQ · ficha | Pasa | 0 | 153 |
| 320 | Sí | FAQ · retorno con criterios | Pasa | 0 | 129 |
| 320 | Sí | Políticas · listado | Pasa | 0 | 87 |
| 320 | Sí | Políticas · texto completo | Pasa | 0 | 256 |
| 320 | Sí | Políticas · ficha | Pasa | 0 | 146 |
| 320 | Sí | Políticas · retorno con criterios | Pasa | 0 | 143 |
| 320 | Sí | Conservación de cliente | Pasa | 0 | 146 |
| 320 | Sí | Retirada de cliente | Pasa | 0 | 158 |
| 320 | Sí | Pedidos sin cliente | Pasa | 0 | 61 |
| 320 | Sí | Cierre de sesión | Pasa | 0 | 151 |
| 320 | Sí | Bloqueo tras salir | Pasa | 0 | 61 |
| 320 | No | Acceso protegido | Pasa | 0 | 87 |
| 320 | No | Sesión y cinco filtros | Pasa | 0 | 384 |
| 320 | No | Validación de número y color de error | Pasa | 0 | 211 |
| 320 | No | Identificación y contacto contraído | Pasa | 0 | 166 |
| 320 | No | Despliegue de contacto | Pasa | 0 | 40 |
| 320 | No | Conteo y lista de pedidos | Pasa | 0 | 136 |
| 320 | No | Detalle de pedido | Pasa | 0 | 124 |
| 320 | No | Historial con cliente | Pasa | 0 | 66 |
| 320 | No | FAQ · listado | Pasa | 0 | 94 |
| 320 | No | FAQ · texto completo | Pasa | 0 | 272 |
| 320 | No | FAQ · ficha | Pasa | 0 | 133 |
| 320 | No | FAQ · retorno con criterios | Pasa | 0 | 150 |
| 320 | No | Políticas · listado | Pasa | 0 | 108 |
| 320 | No | Políticas · texto completo | Pasa | 0 | 255 |
| 320 | No | Políticas · ficha | Pasa | 0 | 142 |
| 320 | No | Políticas · retorno con criterios | Pasa | 0 | 164 |
| 320 | No | Conservación de cliente | Pasa | 0 | 125 |
| 320 | No | Retirada de cliente | Pasa | 0 | 145 |
| 320 | No | Pedidos sin cliente | Pasa | 0 | 64 |
| 320 | No | Cierre de sesión | Pasa | 0 | 133 |
| 320 | No | Bloqueo tras salir | Pasa | 0 | 38 |

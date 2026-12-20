# M1 · Acceso y sesión

Empezar en una sesión privada limpia. Reservar el intento fallido para una cuenta de prueba sin riesgo de bloqueo. Si ya existe bloqueo, registrar el impedimento y detener los intentos. Capturar las alertas recortadas para excluir campos y datos del operador.

| ID | Acciones humanas | Criterio de aceptación |
|---|---|---|
| M1-01 | Abrir `/login` y pulsar Entrar con ambos campos vacíos. Escribir solo el usuario, volver a pulsar y alternar el botón de visibilidad con el campo secreto vacío. | La validación marca los campos vacíos, da foco al primero y retira el error corregido. El botón cambia de estado. No hay POST. |
| M1-02 | Introducir una combinación inválida provista para pruebas y pulsar Entrar una sola vez. | `/login?error`, «Credenciales incorrectas», sin identificar el campo incorrecto ni mostrar contenido protegido. |
| M1-03 | Acceder con credenciales válidas por el mecanismo seguro del entorno o mediante intervención del operador. | Llegada a `/home` con Conversación activa, panel de cliente y estado de conexión. Recargar conserva la sesión. |
| M1-04 | Recorrer en `.carril` Conversación, Pedidos, FAQs, Políticas e Historial. Abrir y cerrar `.cuenta` desde su resumen, también con teclado. | Cada enlace llega a su ruta, solo el destino activo lleva `aria-current=page`. La cuenta muestra Sesión activa y Cerrar sesión. Abrirla no desconecta. |
| M1-05 | Con sesión, abrir una ruta inexistente del mismo origen, por ejemplo `/e2e-ruta-ausente`. Pulsar Volver a la conversación. | Vista de error controlado «No pudimos completar la acción», alerta, carril y retorno a `/home`. Sin trazas ni datos internos. Registrar el 404 previsto aparte de anomalías. |
| M1-06 | Abrir la cuenta, pulsar Cerrar sesión, usar Atrás y recargar el destino privado. | POST de cierre, `/login?logout` y aviso. Una nueva petición protegida exige autenticación. |
| M1-07 | En sesión anónima abrir por separado `/home`, `/pedidos`, `/pedidos/WM-0016`, `/faqs`, `/politicas`, `/fuentes` e `/historial`. | Cada ruta redirige al login sin exponer datos. Anotar el resultado por ruta. Una sesión caducada puede añadir `?expired`. |

Volver a entrar para las demás suites y cerrar sesión al terminar. No guardar el estado autenticado del navegador.

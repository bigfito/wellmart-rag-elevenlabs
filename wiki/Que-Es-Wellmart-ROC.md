[English](What-Is-Wellmart-ROC.md) · **Español (México)**

# ¿Qué es Wellmart ROC?

Imagina que un cliente llega al mostrador de soporte y pregunta:

> *«Compré un producto en línea hace **35 días** y me llegó hace **21 días**. ¿Aún puedo devolverlo?»*

Un chatbot básico suele ver el primer número (35), compararlo contra «30 días» y responder erróneamente que **no**.

**La respuesta correcta es sí** —siempre que el artículo cumpla las condiciones de devolución— porque la política vigente de Wellmart cuenta los 30 días naturales a partir de la **fecha de entrega**, no de la compra. Aun así, decir que sí no promete un reembolso automático: siguen aplicando empaque, estado del artículo y exclusiones.

Wellmart ROC nació para ayudar al operador humano a acertar en ese tipo de matices: rápido, consistente y con respaldo verificable.

## Qué SÍ hace Wellmart ROC

- **Encuentra la regla vigente.** Busca en 87 preguntas frecuentes y 227 secciones de 55 políticas de la tienda, ignorando versiones vencidas al responder.
- **Consulta el pedido del cliente correcto.** Revisa pedidos, entregas, pagos, devoluciones y precios, pero solo del cliente que el operador tiene seleccionado en su sesión.
- **Muestra la evidencia.** Coloca el pasaje literal citado junto a cada afirmación para que el operador lo compruebe en segundos.
- **Recuerda con responsabilidad.** Conserva el contexto de la conversación durante 30 días y solo guarda preferencias de largo plazo cuando un operador humano presiona **Aprobar**.
- **Sabe cuándo detenerse.** Rechaza acciones prohibidas (como modificar un pedido o mostrar datos de otro cliente) y señala casos que requieren atención humana (como un cargo no reconocido).

## Qué NO hace Wellmart ROC

- **No** es una tienda pública para clientes finales; es una herramienta interna para agentes de soporte.
- **No** modifica, cancela ni reembolsa pedidos: es estrictamente de solo lectura.
- **No** autoriza devoluciones sin la revisión humana del estado físico del producto.
- **No** opera sobre una tienda real. Wellmart Care Stores es ficticia y todos los datos son sintéticos.

## Tres decisiones de diseño de Adolfo Orozco

Para mantener el asistente confiable, Adolfo tomó tres decisiones claras:

1. **Mantener los pedidos en una base separada de solo lectura (PostgreSQL).** En lugar de duplicarlos, los pedidos siguen en su propia bóveda. La IA puede *pedir* consultar una orden; la aplicación decide *de quién* es y oculta datos de contacto (correo, teléfono y dirección).
2. **Usar un flujo único y predecible (Spring AI en Java).** En lugar de coordinar varios agentes autónomos complejos, cada pregunta sigue una secuencia lineal fácil de auditar.
3. **Reunir políticas y memoria en un solo repositorio buscable (MongoDB Atlas).** Políticas, preguntas frecuentes, conversaciones recientes y memorias aprobadas conviven con búsqueda por palabras clave y búsqueda por significado.

Siguiente: [Cómo funciona →](Como-Funciona.md)

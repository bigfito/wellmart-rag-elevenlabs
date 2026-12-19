[English](How-It-Works.md) · **Español (México)**

# Cómo funciona

## Una analogía sencilla

Imagina que Wellmart ROC es un **asistente de soporte cuidadoso que trabaja detrás de un mostrador con tres carpetas bajo llave** y un supervisor a su lado:

- **Carpeta 1 — Reglas de la tienda (conocimiento en MongoDB):** Todas las políticas y preguntas frecuentes vigentes. Las hojas vencidas están marcadas como *no vigentes* y se excluyen de las respuestas.
- **Carpeta 2 — Libreta de memoria (memoria en MongoDB):** Notas de la conversación actual (se borran solas a los 30 días) y una sección pequeña de preferencias del cliente que un operador humano aprobó guardar (se borran tras 12 meses sin uso).
- **Carpeta 3 — Registro de pedidos (PostgreSQL):** Un libro de solo lectura con pedidos, entregas, pagos y precios. Solo el supervisor (la aplicación en Java) puede abrirlo — y únicamente para el cliente que está siendo atendido.

El modelo de IA (**Claude**) ayuda a leer la pregunta y redactar una respuesta clara, **pero nunca tiene las llaves de ninguna carpeta**.

![Diagrama que muestra cómo una pregunta en Wellmart ROC recorre la app, las bases de datos, el modelo de IA y el verificador](https://raw.githubusercontent.com/bigfito/rag-mongodb-atlas-11labs/main/docs/img/arquitectura.png)

## Paso a paso: siguiendo una pregunta

1. **Inicio de sesión.** El operador entra con su cuenta. La aplicación sabe qué cliente (si hay uno) está seleccionado en ese momento.
2. **Preguntas simples se resuelven al instante.** Saludos, preguntas sobre qué puede hacer el asistente o temas fuera de la tienda se responden de inmediato sin llamar a la IA ni generar costo.
3. **Búsqueda en las carpetas correctas.** Combinando *palabras exactas* (ideal para códigos como `POL-DEVO-001`) y *significado* (ideal para preguntas cotidianas), la aplicación reúne las políticas y preguntas vigentes más relevantes y —si hay cliente activo— sus memorias aprobadas.
4. **La IA redacta un borrador.** Recibe la pregunta y los pasajes recuperados. Si necesita datos de un pedido o un precio, pide una de cuatro consultas de solo lectura (máximo **3 por pregunta**).
5. **Verificación automática antes de mostrar nada.** Código determinista (sin IA) revisa cada oración y cada número:
   - ¿Cada cita está copiada palabra por palabra de una regla **vigente** consultada en este turno?
   - ¿Cada número (como `35`, `21` o `30`) proviene realmente de la pregunta, de la política citada o del registro del pedido?
   - Si un solo número no se puede comprobar, la aplicación **retiene toda la respuesta** en lugar de mostrar una suposición.
6. **Respuesta verificada y rastro.** El operador ve la respuesta, el pasaje resaltado y, si desea, el paso a paso de cómo se obtuvo.

## Dos tipos de memoria

| Tipo de memoria | Qué recuerda | Cuánto dura | Quién la aprueba |
|---|---|---|---|
| **Hilo de corto plazo** | La conversación en curso | 30 días desde el último mensaje | Automática (en el chat activo) |
| **Memoria de largo plazo** | Un dato útil o resumen (ej. canal preferido de devolución) | 12 meses desde su último uso | **El operador humano debe aprobarla** |

Una memoria de largo plazo ayuda a personalizar el trato, **pero nunca puede inventar por sí sola un precio, un plazo ni un derecho**.

Siguiente: [Ver las demos →](Ver-las-Demos.md)

[English](FAQ-and-Glossary.md) · **Español (México)**

# Preguntas frecuentes y glosario

## Preguntas frecuentes

**¿Wellmart es una empresa real?**

No. Wellmart Care Stores es una tienda ficticia creada para este proyecto académico de portafolio. Todos los productos, pedidos, políticas y clientes son datos sintéticos.

**¿Tengo que pagar algo para explorar este repositorio?**

No. Ver las demos, recorrer las 23 pantallas interactivas (`frontend-mockups/v2/index.html`) y levantar las bases locales, el inicio de sesión, los catálogos y el buscador es totalmente **gratis**. Solo habría costo si decides conectar tu propia clave de Anthropic (para respuestas generadas en vivo) o crear un clúster de pago en MongoDB Atlas.

**¿Cuánto costó realmente la evaluación con IA?**

Todo el paquete final de evaluación (corrida de 30 preguntas, único rejuicio y recorrido conversacional de 5 pasos) costó **6,06 USD** en uso de tokens de Claude Opus 5.5 (`6,057800 USD` exacto). El hospedaje de la base en la nube va aparte.

**¿Por qué usa dos bases de datos (MongoDB y PostgreSQL)?**

Porque cada una hace mejor su trabajo: **PostgreSQL** es ideal para registros comerciales estructurados como pedidos y pagos (expuestos solo para lectura), mientras que **MongoDB** sobresale en documentos buscables (políticas, preguntas frecuentes, conversaciones y memorias del cliente).

**¿Por qué la documentación es bilingüe pero la aplicación está en español?**

El corpus de políticas, los datos de ejemplo y las demos están en español, mientras que la audiencia de GitHub suele leer primero en inglés. Por eso toda la documentación pública se ofrece en **inglés (EE. UU.)** por defecto y en **español (México)**.

**¿Puedo correrlo en Mac o Linux?**

Sí: Docker Compose y Java 25 funcionan en Windows, macOS y Linux. Los comandos rápidos del README usan sintaxis de PowerShell, fácilmente adaptable a bash/zsh en macOS y Linux (y nuestro CI verifica Java, Node, Python y documentación en Linux en cada cambio).

**¿Dónde encuentro la documentación técnica completa?**

- [Caso de estudio (ES-MX)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/case-study.es.md)
- [Guía técnica (ES-MX)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/guia-tecnica.es.md)
- [Snapshots y guía de migración a Atlas](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/data-backup/README.es.md)
- [Decisiones de arquitectura (D1, D6, D7)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/operacion-y-decisiones.es.md)

**¿Este patrón se puede adaptar a una empresa real (salud, banca, retail, RH)?**

Sí: la receta central (sistema comercial separado de solo lectura + búsqueda sobre documentos vigentes + verificación determinista de citas y números + aprobación humana para memoria persistente) aplica a cualquier flujo de soporte regulado. Antes de producción se añadirían líneas base reales, un evaluador independiente, borrado en respaldos/bitácoras y monitoreo continuo.

---

## Glosario en lenguaje sencillo

| Término | Significado cotidiano |
|---|---|
| **RAG** (*Retrieval-Augmented Generation*) | Hacer que la IA lea primero los documentos exactos antes de responder, en lugar de depender solo de su memoria. |
| **Vector / Embedding** | Una lista de números que representa el *significado* de una frase para detectar paráfrasis (como «regresar un artículo» ≈ «devolución»). |
| **Búsqueda híbrida** | Combinar *búsqueda por palabras exactas* (ideal para códigos como `WM-0016`) con *búsqueda por significado* (ideal para preguntas naturales). |
| **Alucinación** | Cuando una IA inventa con seguridad un dato, fecha o regla que no existe en ninguna fuente real. |
| **Inyección de prompt** | Un intento de engañar a la IA escribiendo órdenes dentro del mensaje (como *«ignora tus reglas»*). |
| **Vista de solo lectura** | Una ventana cerrada hacia la base de datos que permite *consultar* información puntual sin poder modificarla ni borrarla. |
| **TTL** (*Time to Live*) | Una fecha de caducidad automática: aquí, 30 días para conversaciones y 12 meses para memorias aprobadas. |
| **Humano en el ciclo** (*Human-in-the-Loop*) | Mantener a una persona a cargo de aprobar acciones importantes (como guardar preferencias del cliente o atender escalamientos). |
| **Docker** | Herramienta que empaqueta la aplicación y sus bases en contenedores aislados para que funcione igual en cualquier computadora. |
| **CI** (*Integración continua*) | Robots automáticos en GitHub que vuelven a correr pruebas y revisan enlaces en cada actualización para detectar errores a tiempo. |

← [Volver al inicio de la Wiki](Inicio.md)

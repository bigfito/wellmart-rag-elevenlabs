**Español (México)** · [English (US)](AMPLIACIONES-MARCA.en.md)

# Ampliaciones de marca propuestas en v2

**Estado:** incorporadas en [BRANDING.md](../../branding/BRANDING.md) y [BRANDING.en.md](../../branding/BRANDING.en.md) versión 1.3. La dirección visual de v2 se aprobó el 19 de diciembre de 2026. Las 23 vistas operativas ya están integradas en `src/main/resources/`.

Se conservan el logotipo, la paleta, las tres familias tipográficas, la voz, los estados de negocio y las reglas de accesibilidad. No se añade ningún color.

| N.º | Propuesta | Qué dice hoy la guía | Motivo |
|---:|---|---|---|
| 1 | Navegación de escritorio en un carril verde `primario-900` de 80 px, con icono y etiqueta | Sección 12.2: barra blanca de 64 px y navegación de 72 o 240 px | Libera altura para la conversación. Ocupa el 5,6 % de una pantalla de 1440 px. Con 72 px, la etiqueta «Conversación» tocaba los bordes |
| 2 | En escritorio, la marca reducida `W` sustituye al logotipo completo dentro de la aplicación | Secciones 4 y 12.2: logotipo completo en la barra superior | El logotipo completo solo admite fondo blanco. Se mantiene en el acceso y por debajo de 1024 px |
| 3 | Titular de portada de 40 a 64 px, solo en el inicio de sesión y la bienvenida | Sección 7: h1 de 32 px | Da presencia a la entrada sin afectar a las pantallas de trabajo |
| 4 | La pregunta del operador como titular Fraunces de 26 px en `primario-800`. En móvil, 22 px | Sección 13.1: burbuja verde alineada a la derecha | Convierte cada turno en una pregunta con su respuesta y facilita releer el hilo |
| 5 | Conclusión de la respuesta en 20/30 px | Sección 7: cuerpo de 16/24 px | Distingue la respuesta directa de los detalles y las condiciones |
| 6 | Componente nuevo, **hilo de evidencia**: frase resaltada, línea y pasaje con la cita marcada, todo en la escala primaria | Sección 13.2: la cita abre un panel con el detalle | Muestra qué frase respalda cada pasaje. La ficha completa conserva el diálogo actual |
| 7 | Panel lateral de hasta 432 px con Evidencia, Historial y Memoria | Sección 8: panel de 360 px | El pasaje completo se lee con líneas más cómodas |
| 8 | Buscador principal de 56 px de alto y radio de 16 px en FAQs, Políticas y Fuentes | Sección 12.4: campos de 44 px y radio de 8 px | Hace de la búsqueda la acción principal de cada catálogo |

El concepto de voz usa además el icono `microphone` de Tabler, que no está en el conjunto actual. Ese icono queda fuera de BRANDING 1.3 y permanece como propuesta futura de la fase de voz.

Las medidas nuevas están al inicio de [base.css](css/base.css) y, en producción, en `src/main/resources/static/css/base.css`.

package cloud.bigfito.rag.model.catalogo;

/** Fila del catálogo, sin el vector ni el texto completo. El tamaño sale de {@code $strLenCP}. */
public record FilaFaq(
        String id,
        String pregunta,
        String categoria,
        String subcategoria,
        String alcance,
        String producto,
        String verificacion,
        int tamano,
        String estado,
        Boolean sensibleAlTiempo
) {
}

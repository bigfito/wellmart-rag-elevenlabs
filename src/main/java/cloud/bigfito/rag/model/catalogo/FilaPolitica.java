package cloud.bigfito.rag.model.catalogo;

public record FilaPolitica(
        String id,
        String nombre,
        String categoria,
        String subcategoria,
        String tipo,
        Integer autoridad,
        String canal,
        String desde,
        String hasta,
        String verificacion,
        int secciones,
        int tamano,
        String estado,
        Integer version
) {
}

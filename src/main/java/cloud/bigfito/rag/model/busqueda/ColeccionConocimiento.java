package cloud.bigfito.rag.model.busqueda;

import java.util.List;

/**
 * Metadatos estructurales e índices de cada colección de la base de conocimiento,
 * alineados con {@code data-models/mongodb-model/02-consultas-busqueda.js}.
 */
public enum ColeccionConocimiento {

    FAQ(
            "faq",
            "activo",
            "metadata.faq_id",
            "faq_vector_index",
            "faq_embedding",
            "faq_search_index",
            List.of("content", "metadata.keywords", "metadata.conditions",
                    "metadata.question", "metadata.alt_questions", "metadata.answer")
    ),
    POLICY(
            "policy",
            "active",
            "metadata.policy_id",
            "policy_vector_index",
            "policy_embedding",
            "policy_search_index",
            List.of("content", "metadata.policy_name", "metadata.section_title")
    );

    private final String nombreColeccion;
    private final String estadoVigente;
    private final String campoIdentificador;
    private final String indiceVectorial;
    private final String rutaVector;
    private final String indiceTexto;
    private final List<String> rutasTexto;

    ColeccionConocimiento(
            String nombreColeccion,
            String estadoVigente,
            String campoIdentificador,
            String indiceVectorial,
            String rutaVector,
            String indiceTexto,
            List<String> rutasTexto
    ) {
        this.nombreColeccion = nombreColeccion;
        this.estadoVigente = estadoVigente;
        this.campoIdentificador = campoIdentificador;
        this.indiceVectorial = indiceVectorial;
        this.rutaVector = rutaVector;
        this.indiceTexto = indiceTexto;
        this.rutasTexto = rutasTexto;
    }

    public String nombreColeccion() {
        return nombreColeccion;
    }

    public String estadoVigente() {
        return estadoVigente;
    }

    public String campoIdentificador() {
        return campoIdentificador;
    }

    public String indiceVectorial() {
        return indiceVectorial;
    }

    public String rutaVector() {
        return rutaVector;
    }

    public String indiceTexto() {
        return indiceTexto;
    }

    public List<String> rutasTexto() {
        return rutasTexto;
    }
}

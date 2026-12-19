package cloud.bigfito.rag.service.embeddings;

import java.util.List;

/**
 * Único punto de cálculo de vectores de la aplicación (RF-34).
 * Ningún otro componente llama al servidor de embeddings ni antepone prefijos.
 */
public interface EmbeddingsService {

    /**
     * Calcula el vector normalizado de un documento para almacenamiento o comparación.
     *
     * @param texto contenido del documento
     * @return vector inmutable de doble precisión con norma L2 igual a 1
     */
    List<Double> vectorizarDocumento(String texto);

    /**
     * Calcula el vector normalizado de una consulta para búsqueda semántica o híbrida.
     *
     * @param pregunta texto de la consulta del operador
     * @return vector inmutable de doble precisión con norma L2 igual a 1
     */
    List<Double> vectorizarPregunta(String pregunta);
}

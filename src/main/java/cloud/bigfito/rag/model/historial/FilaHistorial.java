package cloud.bigfito.rag.model.historial;

import java.time.Instant;

/**
 * Una conversación tal como sale de MongoDB, antes de aplicar el puntaje mínimo.
 *
 * @param id                 identificador de la sesión
 * @param titulo             título guardado, o nulo si todavía no tiene
 * @param creada             fecha de creación
 * @param operador           usuario que la llevó
 * @param puntaje            puntaje de la búsqueda, o nulo en la lista por fecha
 * @param coincidioPorTexto  verdadero si la parte de texto la encontró
 * @param puntajeSemantico   similitud de la parte semántica, de 0 a 1
 */
public record FilaHistorial(
        String id,
        String titulo,
        Instant creada,
        String operador,
        Double puntaje,
        boolean coincidioPorTexto,
        double puntajeSemantico
) {
}

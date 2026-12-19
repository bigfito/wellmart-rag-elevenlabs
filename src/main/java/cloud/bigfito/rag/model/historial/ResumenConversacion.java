package cloud.bigfito.rag.model.historial;

import java.time.Instant;

/**
 * Lo que la pantalla muestra de una conversación (RF-30).
 *
 * @param id       identificador para abrirla
 * @param titulo   título o «Conversación sin título»
 * @param creada   instante de creación, en UTC
 * @param operador usuario que la llevó
 */
public record ResumenConversacion(String id, String titulo, Instant creada, String operador) {
}

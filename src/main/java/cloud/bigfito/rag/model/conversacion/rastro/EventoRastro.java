package cloud.bigfito.rag.model.conversacion.rastro;

import java.time.Instant;
import java.util.Map;

/**
 * Datos de un evento que el rastro puede mostrar. No incluye el payload ni el texto del mensaje.
 *
 * @param seq          orden dentro de la conversación
 * @param tipo         tipo de evento, por ejemplo {@code MESSAGE} o {@code TURN_FAILED}
 * @param tipoMensaje  {@code USER} o {@code ASSISTANT}, o nulo
 * @param marca        instante del evento
 * @param motivo       código de fallo, si el evento es un turno fallido
 * @param turnId       identificador del turno
 * @param metadata     metadatos visibles del evento, sin el payload
 */
public record EventoRastro(
        long seq,
        String tipo,
        String tipoMensaje,
        Instant marca,
        String motivo,
        String turnId,
        Map<String, Object> metadata
) {

    public EventoRastro {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}

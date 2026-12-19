package cloud.bigfito.rag.model.memoriacliente;

import org.jspecify.annotations.Nullable;

/**
 * Una propuesta de memoria tal como quedó en la conversación, con la decisión del operador si
 * ya la hubo (RF-04).
 *
 * @param turnId    turno de la respuesta que la propuso
 * @param clave     clave guardada en {@code metadata.memory_proposal.key}
 * @param contenido frase guardada en {@code metadata.memory_proposal.content}
 * @param decision  decisión del evento {@code MEMORY_REVIEWED}, o {@code null} si sigue pendiente
 */
public record PropuestaRegistrada(
        String turnId,
        String clave,
        String contenido,
        @Nullable DecisionMemoria decision
) {

    public boolean pendiente() {
        return decision == null;
    }
}

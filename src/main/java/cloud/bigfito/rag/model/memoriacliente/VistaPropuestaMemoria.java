package cloud.bigfito.rag.model.memoriacliente;

import cloud.bigfito.rag.model.Mensajes;
import org.jspecify.annotations.Nullable;

/**
 * Propuesta de memoria de un turno, tal como se muestra en la conversación (RF-04).
 *
 * @param turnId       turno de la respuesta que la propuso; es lo único que el navegador envía
 * @param clave        clave de la lista cerrada
 * @param claveEtiqueta descripción de la clave para el operador
 * @param contenido    la frase propuesta
 * @param decision     decisión del operador, o {@code null} si sigue pendiente
 */
public record VistaPropuestaMemoria(
        String turnId,
        String clave,
        String claveEtiqueta,
        String contenido,
        @Nullable DecisionMemoria decision
) {

    public static VistaPropuestaMemoria desde(PropuestaRegistrada propuesta) {
        String etiqueta = ClaveMemoria.desdeCodigo(propuesta.clave())
                .map(clave -> Mensajes.texto(clave == ClaveMemoria.PREFERENCIA_DEVOLUCION
                        ? "memoria.devolucion" : "memoria.entrega"))
                .orElse(Mensajes.texto("memoria.tipoPreferencia"));
        return new VistaPropuestaMemoria(
                propuesta.turnId(), propuesta.clave(), etiqueta, propuesta.contenido(), propuesta.decision());
    }

    public boolean esPendiente() {
        return decision == null;
    }

    public boolean esAprobada() {
        return decision == DecisionMemoria.APROBADA;
    }

    public boolean esDescartada() {
        return decision == DecisionMemoria.DESCARTADA;
    }
}

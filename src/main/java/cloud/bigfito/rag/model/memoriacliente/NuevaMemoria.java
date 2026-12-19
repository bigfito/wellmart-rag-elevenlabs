package cloud.bigfito.rag.model.memoriacliente;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Memoria que un operador ya aprobó y que se va a guardar (RF-04).
 *
 * @param id          identificador propuesto; en un dato que reemplaza a otro se conserva el anterior
 * @param clienteId   {@code customer_id} de la sesión del servidor
 * @param tipo        dato o resumen
 * @param clave       clave de la lista cerrada; obligatoria en un dato y nula en un resumen
 * @param contenido   la frase que se recuerda
 * @param vector      vector de {@code contenido}, calculado como documento (RF-34)
 * @param sesionId    conversación en la que se propuso
 * @param aprobadaPor operador que la aprobó
 */
public record NuevaMemoria(
        String id,
        Long clienteId,
        TipoMemoria tipo,
        @Nullable ClaveMemoria clave,
        String contenido,
        List<Double> vector,
        String sesionId,
        String aprobadaPor
) {

    public NuevaMemoria {
        if (tipo == TipoMemoria.DATO && clave == null) {
            throw new IllegalArgumentException("Un dato del cliente siempre lleva clave.");
        }
        if (tipo == TipoMemoria.RESUMEN && clave != null) {
            throw new IllegalArgumentException("Un resumen no lleva clave.");
        }
        vector = vector == null ? List.of() : List.copyOf(vector);
    }
}

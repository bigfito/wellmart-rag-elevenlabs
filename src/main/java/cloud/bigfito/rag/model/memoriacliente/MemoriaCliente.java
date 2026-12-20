package cloud.bigfito.rag.model.memoriacliente;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * Una memoria aprobada de {@code customer_memory}, sin su vector (RF-04).
 *
 * @param id          identificador del documento
 * @param clienteId   {@code customer_id} de PostgreSQL
 * @param tipo        dato o resumen
 * @param clave       clave del dato; {@code null} en un resumen
 * @param contenido   lo que se recuerda, en una frase
 * @param sesionId    conversación en la que se propuso
 * @param aprobadaPor operador que la aprobó
 * @param aprobadaEn  fecha y hora de la aprobación
 * @param ultimoUso   último uso en una respuesta
 * @param caducaEn    fecha en que deja de valer
 * @param puntaje     puntaje de la búsqueda vectorial; 0 cuando la memoria no salió de una búsqueda
 */
public record MemoriaCliente(
        String id,
        Long clienteId,
        TipoMemoria tipo,
        @Nullable String clave,
        String contenido,
        String sesionId,
        String aprobadaPor,
        Instant aprobadaEn,
        Instant ultimoUso,
        Instant caducaEn,
        double puntaje
) {
    public String contenidoParaAgente() {
        return ClaveMemoria.desdeCodigo(clave).map(c -> c.fraseVisible(contenido)).orElse(contenido);
    }

}

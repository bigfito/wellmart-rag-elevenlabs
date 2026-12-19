package cloud.bigfito.rag.repository.memoriacliente;

import java.time.Instant;
import java.util.List;

import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;

/**
 * Acceso a {@code customer_memory} (RF-04 y RF-44). Pasa a Java las funciones de
 * {@code 05-consultas-memoria.js}: {@code guardarMemoria}, {@code memoriasRelevantes},
 * {@code renovarUso} y la lista por el índice {@code memoria_cliente}.
 * <p>
 * Toda operación valida el número de cliente antes de consultar, se limita a ese cliente y
 * trata lo caducado como inexistente, aunque MongoDB todavía no lo haya borrado.
 */
public interface MemoriaClienteRepository {

    /**
     * Guarda una memoria aprobada. Un dato con una clave existente reemplaza al anterior en una
     * sola operación; si dos operadores guardan a la vez, el que choca con el índice único
     * reintenta una vez. Sin vector (modo {@code autoEmbed} de Atlas) no se escribe
     * {@code memory_embedding} y, si se reemplaza un dato, se borra el vector anterior.
     *
     * @return el identificador del documento guardado
     */
    String guardar(NuevaMemoria memoria, Instant ahora);

    /**
     * Las memorias vigentes del cliente más cercanas al vector de la pregunta, con su puntaje.
     * Búsqueda exacta, filtrada por cliente y vigencia dentro de {@code $vectorSearch} y otra vez
     * con {@code $match}. Recuperar una memoria no la renueva.
     */
    List<MemoriaCliente> buscarRelevantes(Long clienteId, List<Double> vectorPregunta, int limite, Instant ahora);

    /**
     * Como {@link #buscarRelevantes}, pero envía el texto de la pregunta al índice {@code autoEmbed}
     * de Atlas, que calcula el vector (RF-64). Búsqueda aproximada con al menos 100 candidatos, con
     * el mismo filtro por cliente y vigencia. Un fallo del proveedor de Atlas lanza
     * {@link cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings}.
     */
    List<MemoriaCliente> buscarRelevantesTexto(Long clienteId, String pregunta, int limite, Instant ahora);

    /**
     * Renueva a 12 meses las memorias vigentes del cliente que se usaron en una respuesta.
     * Ignora identificadores de otros clientes y memorias ya vencidas.
     *
     * @return cuántas memorias se renovaron
     */
    long renovarUso(Long clienteId, List<String> ids, Instant ahora);

    /** Las memorias vigentes del cliente, por tipo y de la más reciente a la más antigua. */
    List<MemoriaCliente> listarVigentes(Long clienteId, Instant ahora);
}

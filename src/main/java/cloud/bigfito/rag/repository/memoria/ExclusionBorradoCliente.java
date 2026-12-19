package cloud.bigfito.rag.repository.memoria;

import java.time.Instant;
import java.util.Date;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;

/**
 * Exclusión por cliente con la eliminación de RF-33 ({@code data-models/mongodb-model/05-consultas-memoria.js},
 * {@code tocarExclusion}).
 *
 * <p>El operador que elimina los datos de un cliente toma un cerrojo: un documento de {@code session_event} con
 * {@code _id} y {@code session_id} {@code rf33-cerrojo-<cliente>}. Cada escritura que crea o mueve datos de un cliente
 * llama a {@link #tocar} dentro de su propia transacción: inserta y retira esa misma clave. Si el cerrojo está
 * confirmado, la inserción choca con la clave y la escritura se rechaza con {@link ClienteEnEliminacionException}; si
 * coincide con la toma del cerrojo, MongoDB detecta el conflicto de escritura y ordena ambas transacciones. Así cada
 * escritura queda confirmada antes del cerrojo o se rechaza, sin dejar documentos.</p>
 *
 * <p>El documento cumple el validador de {@code session_event} y ninguna lectura de la aplicación lo devuelve: todas
 * filtran por un {@code session_id} de conversación real o por eventos {@code MESSAGE} con texto.</p>
 *
 * <p>Separación entre coordinación y datos (R2, P07-D): los borrados de eventos de conversación excluyen el tipo
 * {@link #TIPO_CERROJO} ({@link #sinCerrojos()}), la valla solo retira el documento que ella misma insertó y el prefijo
 * {@link #PREFIJO_CERROJO} queda reservado: no se admite como identificador de conversación ni de evento nuevo
 * ({@link #validarIdentificador}). Un documento ajeno que ya ocupe la clave de coordinación no se interpreta como
 * cerrojo ni se toca: la escritura se rechaza por colisión.</p>
 */
public final class ExclusionBorradoCliente {

    public static final String PREFIJO_CERROJO = "rf33-cerrojo-";
    public static final String TIPO_CERROJO = "RF33_CERROJO";
    private static final Date FIN_DEL_CERROJO = Date.from(Instant.parse("9999-12-31T23:59:59Z"));

    private ExclusionBorradoCliente() {
    }

    /** Filtro que deja fuera los documentos de coordinación en cualquier operación sobre eventos de conversación. */
    public static Bson sinCerrojos() {
        return Filters.ne("event_type", TIPO_CERROJO);
    }

    /**
     * Rechaza un identificador de conversación o de evento que use el prefijo reservado para la coordinación.
     *
     * @throws IllegalArgumentException si el identificador empieza por {@link #PREFIJO_CERROJO}
     */
    public static void validarIdentificador(String id) {
        if (id != null && id.startsWith(PREFIJO_CERROJO)) {
            throw new IllegalArgumentException("Identificador reservado para la coordinación de RF-33: " + PREFIJO_CERROJO + "…");
        }
    }

    static boolean esCerrojo(@Nullable Document doc) {
        if (doc == null || !TIPO_CERROJO.equals(doc.getString("event_type")) || !String.valueOf(doc.get("_id")).equals(doc.getString("session_id"))) {
            return false;
        }
        Document metadata = doc.get("metadata", Document.class);
        return metadata != null && metadata.get("rf33") instanceof Document;
    }

    public static String idCerrojo(long clienteId) {
        if (clienteId <= 0) {
            throw new IllegalArgumentException("El cliente debe ser un entero positivo.");
        }
        return PREFIJO_CERROJO + clienteId;
    }

    /**
     * Comprueba, dentro de la transacción del escritor, que el cliente no tiene una eliminación en curso.
     *
     * @param sesion    sesión con la transacción del escritor
     * @param base      base de datos de la memoria
     * @param clienteId cliente de la escritura; {@code null} en una consulta general, que no se excluye
     * @throws ClienteEnEliminacionException si el cliente tiene el cerrojo de RF-33 puesto
     */
    public static void tocar(ClientSession sesion, MongoDatabase base, @Nullable Long clienteId) {
        if (clienteId == null) {
            return;
        }
        String id = idCerrojo(clienteId);
        Date ahora = new Date();
        Document valla = new Document("_id", id)
                .append("session_id", id)
                .append("seq", 1L)
                .append("timestamp", ahora)
                .append("event_type", TIPO_CERROJO)
                .append("payload", new Document())
                .append("metadata", new Document("rf33", new Document("estado", "escritura").append("desde", ahora)))
                .append("expires_at", FIN_DEL_CERROJO);
        MongoCollection<Document> eventos = base.getCollection(MongoSessionRepository.COLECCION_SESSION_EVENT);
        Bson clave = Filters.eq("_id", id);
        if (eventos.countDocuments(sesion, clave) > 0) {
            if (esCerrojo(eventos.find(sesion, clave).first())) {
                throw new ClienteEnEliminacionException(clienteId);
            }
            throw new IllegalStateException("Un documento ajeno ocupa la clave de coordinación del cliente; no se escribe ni se toca.");
        }
        try {
            eventos.insertOne(sesion, valla);
        } catch (MongoWriteException ex) {
            if (ex.getError().getCategory() == ErrorCategory.DUPLICATE_KEY) {
                throw new ClienteEnEliminacionException(clienteId);
            }
            throw ex;
        }
        // Solo la valla que esta transacción insertó.
        eventos.deleteOne(sesion, Filters.and(clave, Filters.eq("event_type", TIPO_CERROJO), Filters.eq("metadata.rf33.estado", "escritura")));
    }
}

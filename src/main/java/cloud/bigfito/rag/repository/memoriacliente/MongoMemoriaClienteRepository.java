package cloud.bigfito.rag.repository.memoriacliente;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Function;

import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.model.memoriacliente.IdentificadorCliente;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.ConsultaAutoEmbed;
import cloud.bigfito.rag.repository.memoria.ExclusionBorradoCliente;
import com.mongodb.ClientSessionOptions;
import com.mongodb.ErrorCategory;
import com.mongodb.MongoCommandException;
import com.mongodb.MongoWriteException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

/**
 * Implementación de {@link MemoriaClienteRepository} sobre {@code customer_memory}, con
 * documentos del driver para respetar el validador cerrado: sin {@code _class}, con
 * {@code customer_id} de 64 bits y vectores de tipo {@code double}. Una memoria sin vector se guarda
 * sin {@code memory_embedding}, porque en Atlas lo genera el índice {@code autoEmbed} (RF-64).
 */
@Repository
public class MongoMemoriaClienteRepository implements MemoriaClienteRepository {

    public static final String COLECCION = "customer_memory";
    static final String INDICE_VECTORIAL = "memory_vector_index";
    static final String INDICE_AUTO_EMBED = "memory_autoembed_index";
    static final int CANDIDATOS_MINIMOS = 100;
    static final int MAXIMO_LISTA = 50;
    private static final int CODIGO_LLAVE_DUPLICADA = 11000;

    private static final Logger log = LoggerFactory.getLogger(MongoMemoriaClienteRepository.class);

    private final MongoTemplate mongoTemplate;
    private final int mesesCaducidad;

    @Autowired
    public MongoMemoriaClienteRepository(MongoTemplate mongoTemplate, MemoriaClienteProperties properties) {
        this(mongoTemplate, properties.mesesCaducidad());
    }

    public MongoMemoriaClienteRepository(MongoTemplate mongoTemplate, int mesesCaducidad) {
        this.mongoTemplate = mongoTemplate;
        this.mesesCaducidad = mesesCaducidad;
    }

    @Override
    public String guardar(NuevaMemoria memoria, Instant ahora) {
        Long clienteId = IdentificadorCliente.validar(memoria.clienteId());
        Date momento = Date.from(ahora.truncatedTo(ChronoUnit.MILLIS));
        Document metadata = new Document("customer_id", clienteId)
                .append("kind", memoria.tipo().codigo())
                .append("session_id", memoria.sesionId())
                .append("approved_by", memoria.aprobadaPor())
                .append("approved_at", momento)
                .append("last_used_at", momento)
                .append("expires_at", Date.from(caducidad(ahora)));
        List<Double> vector = List.copyOf(memoria.vector());
        boolean conVector = !vector.isEmpty();

        if (memoria.tipo() == TipoMemoria.RESUMEN) {
            Document resumen = new Document("_id", memoria.id())
                    .append("content", memoria.contenido())
                    .append("metadata", metadata);
            if (conVector) {
                resumen.append("memory_embedding", vector);
            }
            enExclusion(clienteId, sesion -> coleccion().insertOne(sesion, resumen));
            log.info("Resumen de conversación guardado en la memoria del cliente (memoria={}).", memoria.id());
            return memoria.id();
        }

        metadata.append("key", memoria.clave().codigo());
        Bson filtro = Filters.and(
                Filters.eq("metadata.customer_id", clienteId),
                Filters.eq("metadata.kind", TipoMemoria.DATO.codigo()),
                Filters.eq("metadata.key", memoria.clave().codigo()));
        // Sin vector, el anterior se borra: describiría un contenido que ya no existe (RF-64, D3).
        Bson cambio = Updates.combine(
                Updates.set("content", memoria.contenido()),
                conVector ? Updates.set("memory_embedding", vector) : Updates.unset("memory_embedding"),
                Updates.set("metadata", metadata),
                Updates.setOnInsert("_id", memoria.id()));

        for (int intento = 0; ; intento++) {
            try {
                String id = enExclusion(clienteId, sesion -> ejecutarReemplazo(sesion, filtro, cambio));
                log.info("Dato del cliente guardado (clave={}, memoria={}).", memoria.clave().codigo(), id);
                return id;
            } catch (MongoWriteException | MongoCommandException ex) {
                if (!esLlaveDuplicada(ex) || intento > 0) {
                    throw ex;
                }
                log.info("Otro operador guardó la misma clave al mismo tiempo (11000); se reintenta y se reemplaza.");
            }
        }
    }

    /**
     * RF-33: ejecuta la escritura en una transacción que antes comprueba la exclusión del cliente
     * ({@link ExclusionBorradoCliente}). Si el cliente tiene una eliminación en curso, se rechaza sin escribir.
     */
    protected <T> T enExclusion(Long clienteId, Function<ClientSession, T> operacion) {
        MongoDatabaseFactory fabrica = mongoTemplate.getMongoDatabaseFactory();
        try (ClientSession sesion = fabrica.getSession(ClientSessionOptions.builder().build())) {
            return sesion.withTransaction(() -> {
                ExclusionBorradoCliente.tocar(sesion, fabrica.getMongoDatabase(), clienteId);
                return operacion.apply(sesion);
            });
        }
    }

    /** Un solo {@code findOneAndUpdate} con upsert, dentro de la transacción: reemplaza el dato existente o lo crea. */
    protected String ejecutarReemplazo(ClientSession sesion, Bson filtro, Bson cambio) {
        Document guardado = coleccion().findOneAndUpdate(sesion, filtro, cambio, new FindOneAndUpdateOptions()
                .upsert(true)
                .returnDocument(ReturnDocument.AFTER)
                .projection(Projections.include("_id")));
        if (guardado == null) {
            throw new IllegalStateException("MongoDB no devolvió el dato guardado.");
        }
        return guardado.getString("_id");
    }

    @Override
    public List<MemoriaCliente> buscarRelevantes(Long clienteId, List<Double> vectorPregunta, int limite, Instant ahora) {
        Long id = IdentificadorCliente.validar(clienteId);
        return agregar(pipelineRelevantes(id, vectorPregunta, limite, Date.from(ahora)));
    }

    @Override
    public List<MemoriaCliente> buscarRelevantesTexto(Long clienteId, String pregunta, int limite, Instant ahora) {
        Long id = IdentificadorCliente.validar(clienteId);
        List<Document> etapas = pipelineRelevantesTexto(id, pregunta, limite, Date.from(ahora));
        return ConsultaAutoEmbed.ejecutar(() -> agregar(etapas),
                "No se pudo vectorizar la pregunta en Atlas para buscar las memorias del cliente.");
    }

    static List<Document> pipelineRelevantes(Long id, List<Double> vectorPregunta, int limite, Date momento) {
        return List.of(
                new Document("$vectorSearch", new Document("index", INDICE_VECTORIAL)
                        .append("path", "memory_embedding")
                        .append("queryVector", vectorPregunta)
                        .append("exact", true)
                        .append("limit", limite)
                        .append("filter", filtroVigente(id, momento))),
                coincidenciaVigente(id, momento),
                new Document("$set", new Document("score", new Document("$meta", "vectorSearchScore"))),
                new Document("$project", new Document("memory_embedding", 0)));
    }

    // RF-64 (D2): ANN sin "exact"; cada cliente tiene pocas memorias, así que 100 candidatos las cubren.
    static List<Document> pipelineRelevantesTexto(Long id, String pregunta, int limite, Date momento) {
        return List.of(
                new Document("$vectorSearch", new Document("index", INDICE_AUTO_EMBED)
                        .append("path", "content")
                        .append("query", new Document("text", pregunta))
                        .append("numCandidates", Math.max(CANDIDATOS_MINIMOS, limite))
                        .append("limit", limite)
                        .append("filter", filtroVigente(id, momento))),
                coincidenciaVigente(id, momento),
                new Document("$set", new Document("score", new Document("$meta", "vectorSearchScore"))),
                new Document("$project", new Document("memory_embedding", 0)));
    }

    private static Document filtroVigente(Long id, Date momento) {
        return new Document("$and", List.of(
                new Document("metadata.customer_id", id),
                new Document("metadata.expires_at", new Document("$gt", momento))));
    }

    private static Document coincidenciaVigente(Long id, Date momento) {
        return new Document("$match", new Document("metadata.customer_id", id)
                .append("metadata.expires_at", new Document("$gt", momento)));
    }

    private List<MemoriaCliente> agregar(List<Document> etapas) {
        List<MemoriaCliente> memorias = new ArrayList<>();
        for (Document doc : coleccion().aggregate(etapas)) {
            memorias.add(aMemoria(doc));
        }
        return List.copyOf(memorias);
    }

    @Override
    public long renovarUso(Long clienteId, List<String> ids, Instant ahora) {
        Long id = IdentificadorCliente.validar(clienteId);
        if (ids == null || ids.isEmpty()) {
            return 0L;
        }
        Date momento = Date.from(ahora.truncatedTo(ChronoUnit.MILLIS));
        return coleccion().updateMany(
                Filters.and(
                        Filters.in("_id", ids),
                        Filters.eq("metadata.customer_id", id),
                        Filters.gt("metadata.expires_at", Date.from(ahora))),
                Updates.combine(
                        Updates.set("metadata.last_used_at", momento),
                        Updates.set("metadata.expires_at", Date.from(caducidad(ahora))))
        ).getModifiedCount();
    }

    @Override
    public List<MemoriaCliente> listarVigentes(Long clienteId, Instant ahora) {
        Long id = IdentificadorCliente.validar(clienteId);
        List<MemoriaCliente> memorias = new ArrayList<>();
        // El orden coincide con el índice memoria_cliente: customer_id + kind + approved_at descendente.
        for (Document doc : coleccion()
                .find(Filters.and(
                        Filters.eq("metadata.customer_id", id),
                        Filters.gt("metadata.expires_at", Date.from(ahora))))
                .projection(Projections.exclude("memory_embedding"))
                .sort(Sorts.orderBy(Sorts.ascending("metadata.kind"), Sorts.descending("metadata.approved_at")))
                .limit(MAXIMO_LISTA)) {
            memorias.add(aMemoria(doc));
        }
        return List.copyOf(memorias);
    }

    /** 12 meses después de {@code desde}, en UTC, igual que {@code caducidadDeMemoria}. */
    Instant caducidad(Instant desde) {
        return desde.truncatedTo(ChronoUnit.MILLIS).atOffset(ZoneOffset.UTC).plusMonths(mesesCaducidad).toInstant();
    }

    private MongoCollection<Document> coleccion() {
        return mongoTemplate.getCollection(COLECCION);
    }

    private static boolean esLlaveDuplicada(RuntimeException ex) {
        if (ex instanceof MongoWriteException escritura) {
            return escritura.getError().getCode() == CODIGO_LLAVE_DUPLICADA
                    || escritura.getError().getCategory() == ErrorCategory.DUPLICATE_KEY;
        }
        return ex instanceof MongoCommandException comando && comando.getErrorCode() == CODIGO_LLAVE_DUPLICADA;
    }

    private static MemoriaCliente aMemoria(Document doc) {
        Document meta = doc.get("metadata", Document.class);
        Number puntaje = doc.get("score", Number.class);
        return new MemoriaCliente(
                doc.getString("_id"),
                ((Number) meta.get("customer_id")).longValue(),
                TipoMemoria.desdeCodigo(meta.getString("kind")),
                meta.getString("key"),
                doc.getString("content"),
                meta.getString("session_id"),
                meta.getString("approved_by"),
                instante(meta.getDate("approved_at")),
                instante(meta.getDate("last_used_at")),
                instante(meta.getDate("expires_at")),
                puntaje != null ? puntaje.doubleValue() : 0.0d
        );
    }

    private static Instant instante(@Nullable Date fecha) {
        return fecha != null ? fecha.toInstant() : Instant.EPOCH;
    }
}

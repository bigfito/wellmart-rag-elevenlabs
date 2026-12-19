package cloud.bigfito.rag.repository.historial;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.conversacion.rastro.EventoRastro;
import cloud.bigfito.rag.model.historial.FilaHistorial;
import cloud.bigfito.rag.model.historial.PaginaCruda;
import cloud.bigfito.rag.model.historial.PaginasHistorial;
import cloud.bigfito.rag.repository.ConsultaAutoEmbed;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Sorts;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.stereotype.Repository;

/**
 * Traducción a Java de {@code sesionesDeCliente}, {@code busquedaTextoDeHistorial},
 * {@code busquedaSemanticaDeHistorial} y {@code busquedaHibridaDeHistorial}.
 * El filtro de cliente y vigencia va dentro de la búsqueda y otra vez en {@code $match}.
 * Las variantes {@code ...Texto} (RF-64) envían el texto al índice {@code autoEmbed} de Atlas en lugar
 * de un vector local.
 */
@Repository
public class MongoHistorialRepository implements HistorialRepository {

    static final String COLECCION = "session";
    static final String INDICE_TEXTO = "session_text_index";
    static final String INDICE_VECTOR = "session_vector_index";
    static final String INDICE_AUTO_EMBED = "session_autoembed_index";
    static final int CANDIDATOS_MINIMOS = 100;
    private static final String MENSAJE_PROVEEDOR =
            "No se pudo vectorizar la consulta en Atlas. Prueba la búsqueda de texto.";

    private final MongoTemplate mongoTemplate;

    public MongoHistorialRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public PaginaCruda listar(long clienteId, boolean ascendente, int pagina, int tamano, Instant ahora) {
        Bson filtro = filtroClienteVigente(clienteId, ahora);
        MongoCollection<Document> sesiones = coleccion();
        long total = sesiones.countDocuments(filtro);
        int tamanoSeguro = Math.max(1, tamano);
        int paginaEfectiva = PaginasHistorial.paginaEfectiva(pagina, tamanoSeguro, total);
        int saltar = PaginasHistorial.desfaseSeguro(pagina, tamanoSeguro, total);
        Bson orden = Sorts.orderBy(
                ascendente ? Sorts.ascending("created_at") : Sorts.descending("created_at"),
                Sorts.ascending("_id")
        );
        List<FilaHistorial> filas = new ArrayList<>();
        for (Document doc : sesiones.find(filtro)
                .projection(Projections.exclude("title_embedding"))
                .sort(orden)
                .skip(saltar)
                .limit(tamanoSeguro)) {
            filas.add(mapear(doc, ModoPuntaje.LISTA));
        }
        return new PaginaCruda(filas, total);
    }

    @Override
    public List<FilaHistorial> buscarTexto(long clienteId, String consulta, int limite, Instant ahora) {
        return agregar(pipelineTexto(clienteId, consulta, limite, Date.from(ahora)), ModoPuntaje.TEXTO);
    }

    @Override
    public List<FilaHistorial> buscarSemantica(long clienteId, List<Double> vector, int limite, Instant ahora) {
        return agregar(pipelineSemantica(clienteId, vector, limite, Date.from(ahora)), ModoPuntaje.SEMANTICA);
    }

    @Override
    public List<FilaHistorial> buscarHibrida(
            long clienteId,
            String consulta,
            List<Double> vector,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Instant ahora
    ) {
        return agregar(
                pipelineHibrida(clienteId, consulta, vector, limite, porBusqueda, puntajeMinimoSemantico, Date.from(ahora)),
                ModoPuntaje.HIBRIDA
        );
    }

    @Override
    public List<FilaHistorial> buscarSemanticaTexto(long clienteId, String consulta, int limite, Instant ahora) {
        List<Document> etapas = pipelineSemanticaTexto(clienteId, consulta, limite, Date.from(ahora));
        return ConsultaAutoEmbed.ejecutar(() -> agregar(etapas, ModoPuntaje.SEMANTICA), MENSAJE_PROVEEDOR);
    }

    @Override
    public List<FilaHistorial> buscarHibridaTexto(
            long clienteId,
            String consulta,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Instant ahora
    ) {
        List<Document> etapas = pipelineHibridaTexto(
                clienteId, consulta, limite, porBusqueda, puntajeMinimoSemantico, Date.from(ahora));
        return ConsultaAutoEmbed.ejecutar(() -> agregar(etapas, ModoPuntaje.HIBRIDA), MENSAJE_PROVEEDOR);
    }

    @Override
    public Optional<FilaHistorial> buscarVigente(String conversacionId, long clienteId, Instant ahora) {
        if (conversacionId == null || conversacionId.isBlank()) {
            return Optional.empty();
        }
        Document doc = coleccion()
                .find(Filters.and(Filters.eq("_id", conversacionId), filtroClienteVigente(clienteId, ahora)))
                .projection(Projections.exclude("title_embedding"))
                .first();
        return doc == null ? Optional.empty() : Optional.of(mapear(doc, ModoPuntaje.LISTA));
    }

    @Override
    public List<EventoRastro> eventos(String conversacionId, Instant ahora) {
        if (conversacionId == null || conversacionId.isBlank()) {
            return List.of();
        }
        List<EventoRastro> salida = new ArrayList<>();
        Bson filtro = Filters.and(
                Filters.eq("session_id", conversacionId),
                Filters.gt("expires_at", Date.from(ahora))
        );
        for (Document doc : mongoTemplate.getCollection("session_event").find(filtro).sort(Sorts.ascending("seq"))) {
            salida.add(evento(doc));
        }
        return salida;
    }

    private static EventoRastro evento(Document doc) {
        Document metadata = doc.get("metadata", Document.class);
        Document payload = doc.get("payload", Document.class);
        Map<String, Object> meta = new LinkedHashMap<>();
        if (metadata != null) {
            metadata.forEach(meta::put);
        }
        Date marca = doc.getDate("timestamp");
        Object seq = doc.get("seq");
        return new EventoRastro(
                seq instanceof Number numero ? numero.longValue() : 0L,
                doc.getString("event_type"),
                doc.getString("message_type"),
                marca == null ? null : marca.toInstant(),
                payload == null ? null : payload.getString("reason"),
                metadata == null ? null : metadata.getString("turn_id"),
                meta
        );
    }

    static List<Document> pipelineTexto(long clienteId, String consulta, int limite, Date ahora) {
        List<Document> etapas = new ArrayList<>();
        etapas.add(etapaTexto(clienteId, consulta, ahora));
        etapas.add(new Document("$limit", limite));
        etapas.addAll(cierre(clienteId, ahora, "searchScore"));
        return etapas;
    }

    static List<Document> pipelineSemantica(long clienteId, List<Double> vector, int limite, Date ahora) {
        List<Document> etapas = new ArrayList<>();
        etapas.add(etapaVectorial(clienteId, vector, limite, ahora));
        etapas.addAll(cierre(clienteId, ahora, "vectorSearchScore"));
        return etapas;
    }

    static List<Document> pipelineSemanticaTexto(long clienteId, String consulta, int limite, Date ahora) {
        List<Document> etapas = new ArrayList<>();
        etapas.add(etapaAutoEmbed(clienteId, consulta, limite, ahora));
        etapas.addAll(cierre(clienteId, ahora, "vectorSearchScore"));
        return etapas;
    }

    static List<Document> pipelineHibrida(
            long clienteId,
            String consulta,
            List<Double> vector,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Date ahora
    ) {
        return fusion(clienteId, consulta, etapaVectorial(clienteId, vector, porBusqueda, ahora),
                limite, porBusqueda, puntajeMinimoSemantico, ahora);
    }

    static List<Document> pipelineHibridaTexto(
            long clienteId,
            String consulta,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Date ahora
    ) {
        return fusion(clienteId, consulta, etapaAutoEmbed(clienteId, consulta, porBusqueda, ahora),
                limite, porBusqueda, puntajeMinimoSemantico, ahora);
    }

    /** Fusión por rangos de la rama semántica recibida con la de texto, con el mismo cierre para ambos modos. */
    private static List<Document> fusion(
            long clienteId,
            String consulta,
            Document etapaSemantica,
            int limite,
            int porBusqueda,
            double puntajeMinimoSemantico,
            Date ahora
    ) {
        Document pipelines = new Document()
                .append("semantica", List.of(etapaSemantica))
                .append("texto", List.of(etapaTexto(clienteId, consulta, ahora), new Document("$limit", porBusqueda)));
        Document rankFusion = new Document("$rankFusion", new Document()
                .append("input", new Document("pipelines", pipelines))
                .append("combination", new Document("weights", new Document("semantica", 1).append("texto", 1)))
                .append("scoreDetails", true));
        List<Document> etapas = new ArrayList<>();
        etapas.add(rankFusion);
        etapas.add(new Document("$match", coincidenciaCliente(clienteId, ahora)));
        etapas.add(new Document("$set", new Document()
                .append("score", new Document("$meta", "score"))
                .append("detalle", new Document("$meta", "scoreDetails"))));
        etapas.add(new Document("$set", new Document()
                .append("origen", new Document("$arrayToObject", mapaDeRangos()))
                .append("puntajeSemantico", puntajeDeLaParteSemantica())));
        etapas.add(new Document("$match", filtroPuntajeHibrida(puntajeMinimoSemantico)));
        etapas.add(new Document("$limit", limite));
        etapas.add(new Document("$project", new Document("title_embedding", 0).append("detalle", 0)));
        return etapas;
    }

    private static Document filtroPuntajeHibrida(double minimo) {
        return new Document("$or", List.of(
                new Document("origen.texto", new Document("$gt", 0)),
                new Document("puntajeSemantico", new Document("$gte", minimo))
        ));
    }

    private List<FilaHistorial> agregar(List<Document> etapas, ModoPuntaje modo) {
        List<AggregationOperation> operaciones = etapas.stream()
                .<AggregationOperation>map(etapa -> contexto -> etapa)
                .toList();
        return mongoTemplate.aggregate(Aggregation.newAggregation(operaciones), COLECCION, Document.class)
                .getMappedResults()
                .stream()
                .map(doc -> mapear(doc, modo))
                .toList();
    }

    private MongoCollection<Document> coleccion() {
        return mongoTemplate.getCollection(COLECCION);
    }

    private static Bson filtroClienteVigente(long clienteId, Instant ahora) {
        return Filters.and(
                Filters.eq("metadata.customer_id", clienteId),
                Filters.gt("expires_at", Date.from(ahora))
        );
    }

    private static Document etapaTexto(long clienteId, String consulta, Date ahora) {
        return new Document("$search", new Document()
                .append("index", INDICE_TEXTO)
                .append("compound", new Document()
                        .append("must", List.of(new Document("text", new Document()
                                .append("query", consulta)
                                .append("path", "metadata.title"))))
                        .append("filter", List.of(
                                new Document("equals", new Document("path", "metadata.customer_id").append("value", clienteId)),
                                new Document("range", new Document("path", "expires_at").append("gt", ahora))
                        ))));
    }

    private static Document etapaVectorial(long clienteId, List<Double> vector, int limite, Date ahora) {
        return new Document("$vectorSearch", new Document()
                .append("index", INDICE_VECTOR)
                .append("path", "title_embedding")
                .append("queryVector", vector)
                .append("exact", true)
                .append("limit", limite)
                .append("filter", filtroVectorial(clienteId, ahora)));
    }

    // RF-64 (D2): ANN sin "exact"; cada cliente tiene pocas sesiones, así que 100 candidatos las cubren.
    private static Document etapaAutoEmbed(long clienteId, String consulta, int limite, Date ahora) {
        return new Document("$vectorSearch", new Document()
                .append("index", INDICE_AUTO_EMBED)
                .append("path", "metadata.title")
                .append("query", new Document("text", consulta))
                .append("numCandidates", Math.max(CANDIDATOS_MINIMOS, limite))
                .append("limit", limite)
                .append("filter", filtroVectorial(clienteId, ahora)));
    }

    private static Document filtroVectorial(long clienteId, Date ahora) {
        return new Document("$and", List.of(
                new Document("metadata.customer_id", clienteId),
                new Document("expires_at", new Document("$gt", ahora))
        ));
    }

    private static List<Document> cierre(long clienteId, Date ahora, String metaPuntaje) {
        return List.of(
                new Document("$match", coincidenciaCliente(clienteId, ahora)),
                new Document("$set", new Document("score", new Document("$meta", metaPuntaje))),
                new Document("$project", new Document("title_embedding", 0))
        );
    }

    private static Document coincidenciaCliente(long clienteId, Date ahora) {
        return new Document("metadata.customer_id", clienteId)
                .append("expires_at", new Document("$gt", ahora));
    }

    private static Document mapaDeRangos() {
        return new Document("$map", new Document()
                .append("input", "$detalle.details")
                .append("as", "d")
                .append("in", new Document()
                        .append("k", "$$d.inputPipelineName")
                        .append("v", new Document("$cond", List.of(
                                new Document("$isNumber", "$$d.rank"),
                                "$$d.rank",
                                0
                        )))));
    }

    private static Document puntajeDeLaParteSemantica() {
        Document detalleSemantico = new Document("$first", new Document("$filter", new Document()
                .append("input", "$detalle.details")
                .append("as", "d")
                .append("cond", new Document("$eq", List.of("$$d.inputPipelineName", "semantica")))));
        return new Document("$let", new Document()
                .append("vars", new Document("s", detalleSemantico))
                .append("in", new Document("$ifNull", List.of("$$s.value", 0))));
    }

    static FilaHistorial mapear(Document doc, ModoPuntaje modo) {
        Document metadata = doc.get("metadata", Document.class);
        String titulo = metadata == null ? null : metadata.getString("title");
        String operador = metadata == null ? null : metadata.getString("principal_name");
        Date creada = doc.getDate("created_at");
        double score = numero(doc.get("score"));
        boolean porTexto = switch (modo) {
            case LISTA, SEMANTICA -> false;
            case TEXTO -> true;
            case HIBRIDA -> rango(doc.get("origen", Document.class), "texto") > 0;
        };
        double semantico = switch (modo) {
            case SEMANTICA -> score;
            case HIBRIDA -> numero(doc.get("puntajeSemantico"));
            case LISTA, TEXTO -> 0.0d;
        };
        Double puntaje = modo == ModoPuntaje.LISTA ? null : score;
        return new FilaHistorial(
                String.valueOf(doc.get("_id")),
                titulo,
                creada == null ? null : creada.toInstant(),
                operador,
                puntaje,
                porTexto,
                semantico
        );
    }

    private static int rango(Document origen, String clave) {
        if (origen == null) {
            return 0;
        }
        return (int) numero(origen.get(clave));
    }

    private static double numero(Object valor) {
        return valor instanceof Number numero ? numero.doubleValue() : 0.0d;
    }

    enum ModoPuntaje {
        LISTA, TEXTO, SEMANTICA, HIBRIDA
    }
}

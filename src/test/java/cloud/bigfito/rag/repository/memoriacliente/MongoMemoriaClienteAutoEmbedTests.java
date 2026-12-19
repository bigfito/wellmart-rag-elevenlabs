package cloud.bigfito.rag.repository.memoriacliente;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoCommandException;
import com.mongodb.client.AggregateIterable;
import com.mongodb.client.MongoCollection;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas sin base de datos de la búsqueda y el guardado de {@code customer_memory} con el índice
 * {@code autoEmbed} de Atlas (RF-64, decisiones D2 a D4 y D7 de la Subfase B).
 */
class MongoMemoriaClienteAutoEmbedTests {

    private static final Instant AHORA = Instant.parse("2026-12-11T18:00:00Z");
    private static final Date MOMENTO = Date.from(AHORA);
    private static final Long CLIENTE = 910001L;
    private static final List<Double> VECTOR = List.of(0.6d, 0.8d);

    @Test
    @DisplayName("la búsqueda autoEmbed envía el texto sin vector ni exact, con 100 candidatos y el mismo filtro")
    void laBusquedaAutoEmbedEnviaElTextoConElMismoFiltro() {
        List<Document> etapas = MongoMemoriaClienteRepository.pipelineRelevantesTexto(
                CLIENTE, "¿Cómo prefiere devolver sus compras?", 5, MOMENTO);
        Document vectorial = etapas.getFirst().get("$vectorSearch", Document.class);

        assertThat(vectorial.getString("index")).isEqualTo("memory_autoembed_index");
        assertThat(vectorial.getString("path")).isEqualTo("content");
        assertThat(vectorial.get("query", Document.class))
                .isEqualTo(new Document("text", "¿Cómo prefiere devolver sus compras?"));
        assertThat(vectorial).doesNotContainKeys("queryVector", "exact");
        assertThat(vectorial.getInteger("numCandidates")).isEqualTo(100);
        assertThat(vectorial.getInteger("limit")).isEqualTo(5);
        assertThat(vectorial.get("filter", Document.class)).isEqualTo(new Document("$and", List.of(
                new Document("metadata.customer_id", CLIENTE),
                new Document("metadata.expires_at", new Document("$gt", MOMENTO)))));
        assertThat(etapas.get(1)).isEqualTo(new Document("$match", new Document("metadata.customer_id", CLIENTE)
                .append("metadata.expires_at", new Document("$gt", MOMENTO))));
        assertThat(etapas.get(2).get("$set").toString()).contains("vectorSearchScore");
        assertThat(etapas.getLast()).isEqualTo(new Document("$project", new Document("memory_embedding", 0)));
    }

    @Test
    @DisplayName("con un límite mayor que 100, numCandidates iguala al límite")
    void conLimiteMayorQueCienLosCandidatosIgualanAlLimite() {
        Document vectorial = MongoMemoriaClienteRepository.pipelineRelevantesTexto(CLIENTE, "envío", 150, MOMENTO)
                .getFirst().get("$vectorSearch", Document.class);

        assertThat(vectorial.getInteger("numCandidates")).isEqualTo(150);
        assertThat(vectorial.getInteger("limit")).isEqualTo(150);
    }

    @Test
    @DisplayName("la búsqueda actual sigue con memory_vector_index, queryVector y exact, y el mismo cierre")
    void laBusquedaActualSigueConVectorLocalYExact() {
        List<Document> actual = MongoMemoriaClienteRepository.pipelineRelevantes(CLIENTE, VECTOR, 5, MOMENTO);
        List<Document> texto = MongoMemoriaClienteRepository.pipelineRelevantesTexto(CLIENTE, "envío", 5, MOMENTO);
        Document vectorial = actual.getFirst().get("$vectorSearch", Document.class);

        assertThat(vectorial.getString("index")).isEqualTo("memory_vector_index");
        assertThat(vectorial.getString("path")).isEqualTo("memory_embedding");
        assertThat(vectorial.get("queryVector")).isEqualTo(VECTOR);
        assertThat(vectorial.getBoolean("exact")).isTrue();
        assertThat(vectorial).doesNotContainKeys("query", "numCandidates");
        assertThat(vectorial.get("filter")).isEqualTo(texto.getFirst().get("$vectorSearch", Document.class).get("filter"));
        assertThat(actual.subList(1, actual.size())).isEqualTo(texto.subList(1, texto.size()));
    }

    @Test
    @DisplayName("reemplazar un dato con vector vacío borra el vector anterior; con vector se sigue escribiendo")
    void reemplazarUnDatoSinVectorBorraElAnterior() {
        AtomicReference<Bson> cambio = new AtomicReference<>();
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mock(MongoTemplate.class), 12) {
            @Override
            protected <T> T enExclusion(Long clienteId, java.util.function.Function<com.mongodb.client.ClientSession, T> operacion) {
                return operacion.apply(null);
            }

            @Override
            protected String ejecutarReemplazo(com.mongodb.client.ClientSession sesion, Bson filtro, Bson actualizacion) {
                cambio.set(actualizacion);
                return "mem2-existente";
            }
        };

        repositorio.guardar(dato(List.of()), AHORA);
        BsonDocument sinVector = renderizar(cambio.get());
        assertThat(sinVector.getDocument("$unset").containsKey("memory_embedding")).isTrue();
        assertThat(sinVector.getDocument("$set").containsKey("memory_embedding")).isFalse();
        assertThat(sinVector.getDocument("$set").containsKey("content")).isTrue();

        repositorio.guardar(dato(VECTOR), AHORA);
        BsonDocument conVector = renderizar(cambio.get());
        assertThat(conVector.containsKey("$unset")).isFalse();
        assertThat(conVector.getDocument("$set").getArray("memory_embedding")).hasSize(2);
    }

    @Test
    @DisplayName("un resumen sin vector se inserta sin memory_embedding; con vector lo conserva")
    @SuppressWarnings("unchecked")
    void unResumenSinVectorSeInsertaSinMemoryEmbedding() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        MongoCollection<Document> coleccion = mock(MongoCollection.class);
        when(mongo.getCollection(MongoMemoriaClienteRepository.COLECCION)).thenReturn(coleccion);
        com.mongodb.client.ClientSession sesion = mock(com.mongodb.client.ClientSession.class);
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mongo, 12) {
            @Override
            protected <T> T enExclusion(Long clienteId, java.util.function.Function<com.mongodb.client.ClientSession, T> operacion) {
                return operacion.apply(sesion);
            }
        };

        repositorio.guardar(resumen("mem2-sin", List.of()), AHORA);
        repositorio.guardar(resumen("mem2-con", VECTOR), AHORA);

        ArgumentCaptor<Document> insertados = ArgumentCaptor.forClass(Document.class);
        verify(coleccion, times(2)).insertOne(org.mockito.ArgumentMatchers.same(sesion), insertados.capture());
        assertThat(insertados.getAllValues().get(0)).doesNotContainKey("memory_embedding").containsKey("content");
        assertThat(insertados.getAllValues().get(1)).containsEntry("memory_embedding", VECTOR);
    }

    @Test
    @DisplayName("un fallo del proveedor de Atlas se traduce a ExcepcionEmbeddings y otro error de MongoDB no")
    @SuppressWarnings("unchecked")
    void soloElFalloDelProveedorSeTraduce() {
        MongoCommandException proveedor = mock(MongoCommandException.class);
        when(proveedor.getErrorMessage()).thenReturn("Embedding provider rate limit exceeded, retry later");
        MongoCommandException indice = mock(MongoCommandException.class);
        when(indice.getErrorMessage()).thenReturn("Index memory_autoembed_index not found");
        MongoTemplate mongo = mock(MongoTemplate.class);
        MongoCollection<Document> coleccion = mock(MongoCollection.class);
        AggregateIterable<Document> resultados = mock(AggregateIterable.class);
        when(mongo.getCollection(MongoMemoriaClienteRepository.COLECCION)).thenReturn(coleccion);
        when(coleccion.aggregate(anyList())).thenReturn(resultados);
        when(resultados.iterator()).thenThrow(proveedor, indice, proveedor);
        MongoMemoriaClienteRepository repositorio = new MongoMemoriaClienteRepository(mongo, 12);

        assertThatThrownBy(() -> repositorio.buscarRelevantesTexto(CLIENTE, "envío", 5, AHORA))
                .isInstanceOf(ExcepcionEmbeddings.class).hasCause(proveedor)
                .extracting(ex -> ((ExcepcionEmbeddings) ex).codigo())
                .isEqualTo(ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE);
        assertThatThrownBy(() -> repositorio.buscarRelevantesTexto(CLIENTE, "envío", 5, AHORA)).isSameAs(indice);
        assertThatThrownBy(() -> repositorio.buscarRelevantes(CLIENTE, VECTOR, 5, AHORA)).isSameAs(proveedor);
    }

    private static NuevaMemoria dato(List<Double> vector) {
        return new NuevaMemoria("mem2-nuevo", CLIENTE, TipoMemoria.DATO, ClaveMemoria.PREFERENCIA_DEVOLUCION,
                "Prefiere devolver sus compras en la tienda física de su país.", vector, "mem2-sesion", "prueba.mem");
    }

    private static NuevaMemoria resumen(String id, List<Double> vector) {
        return new NuevaMemoria(id, CLIENTE, TipoMemoria.RESUMEN, null,
                "Consultó el estado de un envío retrasado.", vector, "mem2-sesion", "prueba.mem");
    }

    private static BsonDocument renderizar(Bson cambio) {
        return cambio.toBsonDocument(BsonDocument.class, MongoClientSettings.getDefaultCodecRegistry());
    }
}

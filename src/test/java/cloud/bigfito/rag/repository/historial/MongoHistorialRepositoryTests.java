package cloud.bigfito.rag.repository.historial;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import com.mongodb.MongoCommandException;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MongoHistorialRepositoryTests {

    private static final Date AHORA = Date.from(java.time.Instant.parse("2026-12-11T18:00:00Z"));
    private static final long CLIENTE = 920001L;

    @Test
    @DisplayName("la búsqueda de texto filtra al cliente dentro y otra vez después, y no devuelve el vector")
    void laBusquedaDeTextoFiltraAlClienteYNoDevuelveElVector() {
        List<Document> etapas = MongoHistorialRepository.pipelineTexto(CLIENTE, "devolución", 100, AHORA);
        String todo = etapas.toString();

        assertThat(etapas.getFirst().containsKey("$search")).isTrue();
        assertThat(todo).contains("session_text_index");
        assertThat(todo).contains("metadata.title");
        assertThat(cantidad(etapas, "$match")).isEqualTo(1);
        assertThat(filtroPosterior(etapas).toString()).contains("customer_id").contains("expires_at");
        assertThat(etapas.getLast().toString()).contains("title_embedding");
    }

    @Test
    @DisplayName("la búsqueda semántica es exacta, filtra al cliente y vuelve a comprobar la vigencia")
    void laBusquedaSemanticaFiltraAlClienteYLaVigencia() {
        List<Document> etapas = MongoHistorialRepository.pipelineSemantica(CLIENTE, List.of(0.1d, 0.2d), 100, AHORA);
        String vector = etapas.getFirst().toString();

        assertThat(vector).contains("session_vector_index").contains("exact").contains("title_embedding");
        assertThat(vector).contains(String.valueOf(CLIENTE));
        assertThat(cantidad(etapas, "$match")).isEqualTo(1);
        assertThat(filtroPosterior(etapas).toString()).contains("expires_at");
        assertThat(etapas.getLast().toString()).contains("title_embedding=0");
    }

    @Test
    @DisplayName("la híbrida fusiona texto y semántica y conserva el puntaje de la parte semántica")
    void laHibridaFusionaYConservaElPuntajeSemantico() {
        List<Document> etapas = MongoHistorialRepository.pipelineHibrida(
                CLIENTE, "envío", List.of(0.3d), 100, 100, 0.69d, AHORA);
        String todo = etapas.toString();

        assertThat(etapas.getFirst().containsKey("$rankFusion")).isTrue();
        assertThat(todo).contains("semantica").contains("texto").contains("scoreDetails");
        assertThat(cantidad(etapas, "$match")).isEqualTo(2);
        assertThat(todo).contains("puntajeSemantico").contains("origen.texto").contains("$limit");
        assertThat(etapas.indexOf(etapas.stream().filter(e -> e.containsKey("$limit")).findFirst().orElseThrow()))
                .isGreaterThan(etapas.indexOf(etapas.stream()
                        .filter(e -> e.containsKey("$match") && e.toString().contains("origen.texto"))
                        .findFirst().orElseThrow()));
        assertThat(todo).contains("title_embedding");
    }

    @Test
    @DisplayName("una fila híbrida solo de texto no se marca como coincidencia semántica")
    void unaFilaHibridaSoloDeTextoNoSeMarcaComoSemantica() {
        Document doc = new Document("_id", "hist-1")
                .append("created_at", AHORA)
                .append("score", 0.4d)
                .append("puntajeSemantico", 0.1d)
                .append("origen", new Document("texto", 1))
                .append("metadata", new Document("title", "Devolución del pedido").append("principal_name", "ana.operadora"));

        var fila = MongoHistorialRepository.mapear(doc, MongoHistorialRepository.ModoPuntaje.HIBRIDA);

        assertThat(fila.coincidioPorTexto()).isTrue();
        assertThat(fila.puntajeSemantico()).isEqualTo(0.1d);
        assertThat(fila.titulo()).isEqualTo("Devolución del pedido");
    }

    @Test
    @DisplayName("la semántica autoEmbed envía el texto sin vector ni exact, con 100 candidatos y el mismo filtro")
    void laSemanticaAutoEmbedEnviaElTextoConElMismoFiltro() {
        List<Document> etapas = MongoHistorialRepository.pipelineSemanticaTexto(CLIENTE, "devolución", 5, AHORA);
        Document vectorial = etapas.getFirst().get("$vectorSearch", Document.class);

        assertThat(vectorial.getString("index")).isEqualTo("session_autoembed_index");
        assertThat(vectorial.getString("path")).isEqualTo("metadata.title");
        assertThat(vectorial.get("query", Document.class)).isEqualTo(new Document("text", "devolución"));
        assertThat(vectorial).doesNotContainKeys("queryVector", "exact");
        assertThat(vectorial.getInteger("numCandidates")).isEqualTo(100);
        assertThat(vectorial.getInteger("limit")).isEqualTo(5);
        assertThat(vectorial.get("filter").toString())
                .contains("metadata.customer_id=" + CLIENTE).contains("expires_at");
        assertThat(cantidad(etapas, "$match")).isEqualTo(1);
        assertThat(filtroPosterior(etapas)).containsEntry("metadata.customer_id", CLIENTE)
                .containsEntry("expires_at", new Document("$gt", AHORA));
        assertThat(etapas.get(2).get("$set").toString()).contains("vectorSearchScore");
        assertThat(etapas.getLast()).isEqualTo(new Document("$project", new Document("title_embedding", 0)));
    }

    @Test
    @DisplayName("con un límite mayor que 100, numCandidates iguala al límite en la semántica y en la híbrida")
    void conLimiteMayorQueCienLosCandidatosIgualanAlLimite() {
        Document semantica = MongoHistorialRepository.pipelineSemanticaTexto(CLIENTE, "envío", 150, AHORA)
                .getFirst().get("$vectorSearch", Document.class);
        Document hibrida = ramaSemantica(MongoHistorialRepository.pipelineHibridaTexto(
                CLIENTE, "envío", 5, 250, 0.69d, AHORA));

        assertThat(semantica.getInteger("numCandidates")).isEqualTo(150);
        assertThat(semantica.getInteger("limit")).isEqualTo(150);
        assertThat(hibrida.getInteger("numCandidates")).isEqualTo(250);
        assertThat(hibrida.getInteger("limit")).isEqualTo(250);
    }

    @Test
    @DisplayName("la híbrida autoEmbed conserva la rama de texto, los pesos, el filtro de puntaje y el cierre")
    void laHibridaAutoEmbedConservaTextoPesosYFiltro() {
        List<Document> etapas = MongoHistorialRepository.pipelineHibridaTexto(
                CLIENTE, "envío", 7, 20, 0.69d, AHORA);
        List<Document> conVector = MongoHistorialRepository.pipelineHibrida(
                CLIENTE, "envío", List.of(0.3d), 7, 20, 0.69d, AHORA);
        Document semantica = ramaSemantica(etapas);

        assertThat(semantica.getString("index")).isEqualTo("session_autoembed_index");
        assertThat(semantica.getString("path")).isEqualTo("metadata.title");
        assertThat(semantica.get("query", Document.class)).isEqualTo(new Document("text", "envío"));
        assertThat(semantica).doesNotContainKeys("queryVector", "exact");
        assertThat(semantica.getInteger("numCandidates")).isEqualTo(100);
        assertThat(semantica.getInteger("limit")).isEqualTo(20);
        assertThat(semantica.get("filter").toString()).contains("metadata.customer_id=" + CLIENTE).contains("expires_at");
        assertThat(etapas.toString()).doesNotContain("queryVector");
        assertThat(pipelines(etapas).get("texto")).isEqualTo(pipelines(conVector).get("texto"));
        assertThat(fusion(etapas).get("combination")).isEqualTo(fusion(conVector).get("combination"));
        assertThat(etapas.subList(1, etapas.size())).isEqualTo(conVector.subList(1, conVector.size()));
        assertThat(filtroPosterior(etapas)).containsEntry("metadata.customer_id", CLIENTE);
        assertThat(etapas.getLast().get("$project", Document.class)).containsEntry("title_embedding", 0);
    }

    @Test
    @DisplayName("los métodos actuales siguen con session_vector_index, queryVector y exact")
    void losMetodosActualesSiguenConVectorLocalYExact() {
        Document semantica = MongoHistorialRepository.pipelineSemantica(CLIENTE, List.of(0.1d), 100, AHORA)
                .getFirst().get("$vectorSearch", Document.class);
        Document hibrida = ramaSemantica(MongoHistorialRepository.pipelineHibrida(
                CLIENTE, "envío", List.of(0.1d), 100, 100, 0.69d, AHORA));

        for (Document vectorial : List.of(semantica, hibrida)) {
            assertThat(vectorial.getString("index")).isEqualTo("session_vector_index");
            assertThat(vectorial.getString("path")).isEqualTo("title_embedding");
            assertThat(vectorial.get("queryVector")).isEqualTo(List.of(0.1d));
            assertThat(vectorial.getBoolean("exact")).isTrue();
            assertThat(vectorial).doesNotContainKeys("query", "numCandidates");
        }
    }

    @Test
    @DisplayName("un fallo del proveedor de Atlas se traduce a ExcepcionEmbeddings y otro error de MongoDB no")
    void soloElFalloDelProveedorSeTraduce() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        MongoCommandException proveedor = mock(MongoCommandException.class);
        when(proveedor.getErrorMessage()).thenReturn("Embedding provider rate limit exceeded, retry later");
        var cuota = new DataAccessResourceFailureException("Agregación fallida", proveedor);
        var red = new DataAccessResourceFailureException("Servidor inaccesible");
        when(mongo.aggregate(any(Aggregation.class), eq("session"), eq(Document.class)))
                .thenThrow(proveedor, cuota, red, red, cuota);
        var repositorio = new MongoHistorialRepository(mongo);
        Instant ahora = AHORA.toInstant();

        assertThatThrownBy(() -> repositorio.buscarSemanticaTexto(CLIENTE, "envío", 5, ahora))
                .isInstanceOf(ExcepcionEmbeddings.class).hasCause(proveedor)
                .extracting(ex -> ((ExcepcionEmbeddings) ex).codigo())
                .isEqualTo(ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE);
        assertThatThrownBy(() -> repositorio.buscarHibridaTexto(CLIENTE, "envío", 5, 20, 0.69d, ahora))
                .isInstanceOf(ExcepcionEmbeddings.class).hasCause(cuota);
        assertThatThrownBy(() -> repositorio.buscarSemanticaTexto(CLIENTE, "envío", 5, ahora)).isSameAs(red);
        assertThatThrownBy(() -> repositorio.buscarHibridaTexto(CLIENTE, "envío", 5, 20, 0.69d, ahora)).isSameAs(red);
        assertThatThrownBy(() -> repositorio.buscarSemantica(CLIENTE, List.of(0.1d), 5, ahora)).isSameAs(cuota);
    }

    private static Document fusion(List<Document> etapas) {
        return etapas.getFirst().get("$rankFusion", Document.class);
    }

    private static Document pipelines(List<Document> etapas) {
        return fusion(etapas).get("input", Document.class).get("pipelines", Document.class);
    }

    @SuppressWarnings("unchecked")
    private static Document ramaSemantica(List<Document> etapas) {
        return ((List<Document>) pipelines(etapas).get("semantica")).getFirst().get("$vectorSearch", Document.class);
    }

    private static long cantidad(List<Document> etapas, String clave) {
        return etapas.stream().filter(etapa -> etapa.containsKey(clave)).count();
    }

    private static Document filtroPosterior(List<Document> etapas) {
        return etapas.stream()
                .filter(etapa -> etapa.containsKey("$match"))
                .findFirst()
                .orElseThrow()
                .get("$match", Document.class);
    }
}

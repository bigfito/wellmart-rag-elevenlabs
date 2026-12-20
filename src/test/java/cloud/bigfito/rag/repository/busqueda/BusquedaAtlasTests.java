package cloud.bigfito.rag.repository.busqueda;

import java.time.Clock;
import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import com.mongodb.MongoCommandException;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** RF-64. Ejercita el recorrido desde el servicio hasta la agregación sin abrir conexiones. */
class BusquedaAtlasTests {

    private static final String CONSULTA = "devolucio\u0301n";
    private static final List<Double> VECTOR = List.of(0.6, 0.8);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final EmbeddingsService embeddings = mock(EmbeddingsService.class);

    private BusquedaConocimientoService servicio(ModoVector modo) {
        var propiedades = new BusquedaProperties(200, 20, 5, 50, modo);
        var repositorio = new MongoConocimientoBusquedaRepository(mongo, propiedades);
        return new BusquedaConocimientoService(repositorio, embeddings, propiedades, Clock.systemUTC());
    }

    @ParameterizedTest
    @EnumSource(TipoBusqueda.class)
    void atlasEnChatYCatalogosNuncaSolicitaVectoresLocales(TipoBusqueda tipo) {
        comprobarConsultas(tipo, ModoVector.ATLAS_AUTO_EMBED);
        verifyNoInteractions(embeddings);
    }

    @ParameterizedTest
    @EnumSource(TipoBusqueda.class)
    void localSoloCalculaUnVectorPorSolicitudSemanticaOHibrida(TipoBusqueda tipo) {
        when(embeddings.vectorizarPregunta(CONSULTA)).thenReturn(VECTOR);
        comprobarConsultas(tipo, ModoVector.LOCAL);
        verify(embeddings, times(tipo.requiereVector() ? 3 : 0)).vectorizarPregunta(CONSULTA);
    }

    private void comprobarConsultas(TipoBusqueda tipo, ModoVector modo) {
        when(mongo.aggregate(any(Aggregation.class), any(String.class), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(), new Document()));
        var servicio = servicio(modo);
        servicio.buscar(CONSULTA, tipo);
        servicio.buscarFaqs(" " + CONSULTA + " ", tipo, 5);
        servicio.buscarPoliticasCatalogo(CONSULTA, tipo);

        for (ColeccionConocimiento coleccion : ColeccionConocimiento.values()) {
            var captor = ArgumentCaptor.forClass(Aggregation.class);
            verify(mongo, times(2)).aggregate(captor.capture(), eq(coleccion.nombreColeccion()), eq(Document.class));
            boolean politica = coleccion == ColeccionConocimiento.POLICY;
            int limiteChat = tipo == TipoBusqueda.HIBRIDA ? 20 : politica ? 10 : 5;
            int limiteCatalogo = politica ? 300 : tipo == TipoBusqueda.HIBRIDA ? 20 : 5;
            comprobarPipeline(captor.getAllValues().getFirst(), tipo, modo, coleccion, limiteChat);
            comprobarPipeline(captor.getAllValues().getLast(), tipo, modo, coleccion, limiteCatalogo);
        }
    }

    private void comprobarPipeline(Aggregation agregacion, TipoBusqueda tipo, ModoVector modo,
                                   ColeccionConocimiento coleccion, int limite) {
        List<Document> etapas = agregacion.toPipeline(Aggregation.DEFAULT_CONTEXT);
        Document primera = etapas.getFirst();
        if (tipo == TipoBusqueda.TEXTO) {
            assertThat(primera.get("$search", Document.class).getString("index")).isEqualTo(coleccion.indiceTexto());
            assertThat(etapas.get(1)).isEqualTo(new Document("$limit", limite));
            assertThat(etapas.toString()).doesNotContain("$vectorSearch", "queryVector");
            return;
        }
        if (tipo == TipoBusqueda.HIBRIDA) {
            Document fusion = primera.get("$rankFusion", Document.class);
            assertThat(fusion.getBoolean("scoreDetails")).isTrue();
            Document ramas = fusion.get("input", Document.class).get("pipelines", Document.class);
            List<Document> texto = ramas.getList("texto", Document.class);
            assertThat(texto.getFirst()).containsKey("$search");
            assertThat(texto.getLast()).isEqualTo(new Document("$limit", limite));
            primera = ramas.getList("semantica", Document.class).getFirst();
            assertThat(etapas.get(3).get("$set", Document.class)).containsKeys("origen", "puntajeSemantico");
        }
        Document vectorial = primera.get("$vectorSearch", Document.class);
        assertThat(vectorial).containsEntry("index", coleccion.indiceVectorial())
                .containsEntry("limit", limite).containsEntry("numCandidates", Math.max(200, limite))
                .containsEntry("filter", new Document("$and", List.of(
                        new Document("metadata.status", coleccion.estadoVigente()),
                        new Document("metadata.locale", "es"))));
        if (modo == ModoVector.ATLAS_AUTO_EMBED) {
            assertThat(vectorial).containsEntry("path", "content")
                    .containsEntry("query", new Document("text", "devolución")).doesNotContainKey("queryVector");
        } else {
            assertThat(vectorial).containsEntry("path", coleccion.rutaVector())
                    .containsEntry("queryVector", VECTOR).doesNotContainKey("query");
        }
    }

    @Test
    void laHibridaSinCodigoCompletoConservaRrfSinReordenarNiDesbordarSecciones() {
        var repo = new MongoConocimientoBusquedaRepository(mongo, new BusquedaProperties(200, 20, 5, 50));
        for (String consulta : List.of("FAQ-DEVO-001", "consulta POL-DEVO-002#5", "POL-DEVO-002#0",
                "POL-DEVO-002#2147483648", "POL-DEVO-002#9999999999999999999999",
                "tarjeta de regalo y tarjeta bancaria con reembolso parcial")) {
            List<Document> etapas = repo.construirPipelineHibrida(
                    ColeccionConocimiento.POLICY, consulta, VECTOR, FiltrosBusqueda.VACIO, 3);
            assertThat(etapas.getFirst()).containsOnlyKeys("$rankFusion");
            assertThat(etapas.get(1)).isEqualTo(new Document("$limit", 3));
            assertThat(etapas.toString()).doesNotContain("codigoExacto", "$sort");
        }
    }

    @ParameterizedTest
    @CsvSource({
            "POLICY,pol-devo-002#5,$_id,POL-DEVO-002#5",
            "POLICY,pol-abc-123#008,$_id,POL-ABC-123#8",
            "POLICY,pol-abc-123,$metadata.policy_id,POL-ABC-123",
            "FAQ,faq-devo-007,$metadata.faq_id,FAQ-DEVO-007"
    })
    void antesDelLimitePriorizaSoloElCodigoFiltradoConservandoPuntajeYRangos(
            ColeccionConocimiento coleccion, String codigo, String campo, String esperado) {
        var filtros = new FiltrosBusqueda("returns", null, null, null, null);
        var consulta = "  " + codigo + "  ";
        var repo = new MongoConocimientoBusquedaRepository(mongo, new BusquedaProperties(200, 20, 5, 50));
        when(mongo.aggregate(any(Aggregation.class), eq(coleccion.nombreColeccion()), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(), new Document()));
        repo.buscarHibridaTexto(coleccion, consulta, filtros, 1, 20);
        var captor = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongo).aggregate(captor.capture(), eq(coleccion.nombreColeccion()), eq(Document.class));
        var atlas = captor.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT);
        var local = repo.construirPipelineHibrida(coleccion, consulta, VECTOR, filtros, 1);
        for (List<Document> etapas : List.of(atlas, local)) {
            Document fusion = etapas.getFirst().get("$rankFusion", Document.class);
            assertThat(fusion.get("combination", Document.class).get("weights"))
                    .isEqualTo(new Document("semantica", 1).append("texto", 1));
            Document ramas = fusion.get("input", Document.class).get("pipelines", Document.class);
            for (String rama : List.of("semantica", "texto")) {
                assertThat(ramas.getList(rama, Document.class).getFirst().toJson())
                        .contains("metadata.status", coleccion.estadoVigente(), "metadata.category", "returns");
            }
            assertThat(etapas.get(1).get("$set", Document.class))
                    .containsEntry("codigoExacto", new Document("$eq", List.of(campo, esperado)))
                    .containsEntry("score", new Document("$meta", "score"))
                    .containsEntry("detalle", new Document("$meta", "scoreDetails"));
            Document orden = etapas.get(2).get("$sort", Document.class);
            assertThat(orden.keySet()).containsExactly("codigoExacto", "score", "_id");
            assertThat(orden.values()).containsExactly(-1, -1, 1);
            assertThat(etapas.get(3)).isEqualTo(new Document("$limit", 1));
            assertThat(etapas.get(4).get("$set", Document.class)).containsKeys("origen", "puntajeSemantico");
            assertThat(etapas.getLast().get("$project", Document.class))
                    .containsEntry("codigoExacto", 0).containsEntry("detalle", 0)
                    .containsEntry(coleccion.rutaVector(), 0);
        }
    }

    @Test
    void soloTraduceErroresDelProveedorEnLasRamasAutoEmbed() {
        MongoCommandException comando = mock(MongoCommandException.class);
        when(comando.getErrorCode()).thenReturn(8);
        when(comando.getErrorMessage()).thenReturn("Embedding provider rate limit exceeded, retry later");
        var cuota = new DataAccessResourceFailureException("Agregación fallida", comando);
        var red = new DataAccessResourceFailureException("Servidor inaccesible");
        when(mongo.aggregate(any(Aggregation.class), eq("faq"), eq(Document.class)))
                .thenThrow(comando, cuota, red, cuota);

        var atlas = servicio(ModoVector.ATLAS_AUTO_EMBED);
        assertThatThrownBy(() -> atlas.buscar(CONSULTA, TipoBusqueda.SEMANTICA))
                .isInstanceOf(ExcepcionEmbeddings.class).hasCause(comando);
        assertThatThrownBy(() -> atlas.buscar(CONSULTA, TipoBusqueda.HIBRIDA))
                .isInstanceOf(ExcepcionEmbeddings.class).hasCause(cuota);
        assertThatThrownBy(() -> atlas.buscar(CONSULTA, TipoBusqueda.HIBRIDA)).isSameAs(red);
        assertThatThrownBy(() -> atlas.buscar(CONSULTA, TipoBusqueda.TEXTO)).isSameAs(cuota);
        verifyNoInteractions(embeddings);
    }

    @ParameterizedTest
    @EnumSource(ModoVector.class)
    void inglesUsaMultiYFiltraTodasLasRamasEnAmbasColecciones(ModoVector modo) {
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            when(embeddings.vectorizarPregunta(any())).thenReturn(VECTOR);
            when(mongo.aggregate(any(Aggregation.class), any(String.class), eq(Document.class)))
                    .thenReturn(new AggregationResults<>(List.of(), new Document()));
            var servicio = servicio(modo);
            for (var tipo : TipoBusqueda.values()) {
                servicio.buscar("returns", tipo);
                servicio.buscarFaqs("returns", tipo, 5);
                servicio.buscarPoliticasCatalogo("returns", tipo);
            }
            for (var coleccion : ColeccionConocimiento.values()) {
                var captor = ArgumentCaptor.forClass(Aggregation.class);
                verify(mongo, times(6)).aggregate(captor.capture(), eq(coleccion.nombreColeccion()), eq(Document.class));
                for (var agregacion : captor.getAllValues()) {
                    var etapa = agregacion.toPipeline(Aggregation.DEFAULT_CONTEXT).getFirst();
                    if (etapa.containsKey("$rankFusion")) {
                        var ramas = etapa.get("$rankFusion", Document.class).get("input", Document.class)
                                .get("pipelines", Document.class);
                        comprobarIngles(ramas.getList("texto", Document.class).getFirst(), coleccion);
                        comprobarIngles(ramas.getList("semantica", Document.class).getFirst(), coleccion);
                    } else {
                        comprobarIngles(etapa, coleccion);
                    }
                }
            }
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    private void comprobarIngles(Document etapa, ColeccionConocimiento coleccion) {
        if (etapa.containsKey("$search")) {
            var compound = etapa.get("$search", Document.class).get("compound", Document.class);
            assertThat(compound.getList("filter", Document.class)).contains(
                    new Document("equals", new Document("path", "metadata.locale").append("value", "en")));
            var texto = compound.getList("should", Document.class).getFirst().get("text", Document.class);
            assertThat(texto.getList("path", Document.class)).containsExactlyElementsOf(coleccion.rutasTexto().stream()
                    .map(ruta -> new Document("value", ruta).append("multi", "en")).toList());
        } else {
            var filtro = etapa.get("$vectorSearch", Document.class).get("filter", Document.class);
            assertThat(filtro.getList("$and", Document.class)).contains(new Document("metadata.locale", "en"));
        }
    }
}

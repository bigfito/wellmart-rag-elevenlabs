package cloud.bigfito.rag.repository.busqueda;

import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de construcción de agregaciones, filtros y mapeo de resultados
 * en {@link MongoConocimientoBusquedaRepository} (T4, RF-05, RF-23 y RF-43).
 */
class MongoConocimientoBusquedaRepositoryTests {

    private MongoTemplate mongoTemplate;
    private MongoConocimientoBusquedaRepository repository;

    @BeforeEach
    void configurar() {
        mongoTemplate = mock(MongoTemplate.class);
        BusquedaProperties props = new BusquedaProperties(200, 20, 10, 50);
        repository = new MongoConocimientoBusquedaRepository(mongoTemplate, props);
    }

    @Test
    void construyePipelineDeTextoParaFaqConIndiceRutasBoostYEstadoActivo() {
        List<Document> etapas = repository.construirPipelineTexto(
                ColeccionConocimiento.FAQ, "faq-devo-001", FiltrosBusqueda.VACIO, 5
        );

        assertThat(etapas).hasSize(4);

        Document search = etapas.get(0).get("$search", Document.class);
        assertThat(search.getString("index")).isEqualTo("faq_search_index");

        Document compound = search.get("compound", Document.class);
        assertThat(compound.getInteger("minimumShouldMatch")).isEqualTo(1);

        List<Document> should = compound.getList("should", Document.class);
        assertThat(should).hasSize(2);
        assertThat(should.get(0).get("text", Document.class).getList("path", String.class))
                .containsExactly("content", "metadata.keywords", "metadata.conditions",
                        "metadata.question", "metadata.alt_questions", "metadata.answer");

        Document boostId = should.get(1).get("equals", Document.class);
        assertThat(boostId.getString("path")).isEqualTo("metadata.faq_id");
        assertThat(boostId.getString("value")).isEqualTo("FAQ-DEVO-001");
        assertThat(boostId.get("score", Document.class).get("boost", Document.class).getInteger("value"))
                .isEqualTo(10);

        List<Document> filtros = compound.getList("filter", Document.class);
        assertThat(filtros).containsExactly(
                new Document("equals", new Document("path", "metadata.status").append("value", "activo")),
                new Document("equals", new Document("path", "metadata.locale").append("value", "es"))
        );

        assertThat(etapas.get(1)).isEqualTo(new Document("$limit", 5));
        assertThat(etapas.get(2)).isEqualTo(
                new Document("$set", new Document("score", new Document("$meta", "searchScore")))
        );
        assertThat(etapas.get(3)).isEqualTo(
                new Document("$project", new Document("faq_embedding", 0))
        );
    }

    @Test
    void construyeBoostDeSeccionExactaEnBusquedaDeTextoParaPolicy() {
        List<Document> etapas = repository.construirPipelineTexto(
                ColeccionConocimiento.POLICY, "  pol-devo-002#5 ", FiltrosBusqueda.VACIO, 3
        );

        Document compound = etapas.get(0).get("$search", Document.class).get("compound", Document.class);
        List<Document> should = compound.getList("should", Document.class);
        assertThat(should).hasSize(3);

        Document boostPolitica = should.get(1).get("equals", Document.class);
        assertThat(boostPolitica.getString("path")).isEqualTo("metadata.policy_id");
        assertThat(boostPolitica.getString("value")).isEqualTo("POL-DEVO-002");

        Document boostSeccion = should.get(2).get("compound", Document.class);
        List<Document> must = boostSeccion.getList("must", Document.class);
        assertThat(must).containsExactly(
                new Document("equals", new Document("path", "metadata.policy_id").append("value", "POL-DEVO-002")),
                new Document("equals", new Document("path", "metadata.section_number").append("value", 5))
        );
        assertThat(boostSeccion.get("score", Document.class).get("boost", Document.class).getInteger("value"))
                .isEqualTo(20);
    }

    @Test
    void premiaLaCoberturaDeLasDosVariantesEnTextoYEnLaRamaTextualDeLaHibrida() {
        String consulta = "¿Se admite entrega de mostrador y ENTREGA exprés si hay alta demanda?";
        List<Document> texto = repository.construirPipelineTexto(
                ColeccionConocimiento.POLICY, consulta, FiltrosBusqueda.VACIO, 3);
        List<Document> hibrida = repository.construirPipelineHibrida(
                ColeccionConocimiento.POLICY, consulta, List.of(1.0d), FiltrosBusqueda.VACIO, 3);
        Document ramas = hibrida.getFirst().get("$rankFusion", Document.class)
                .get("input", Document.class).get("pipelines", Document.class);
        assertThat(ramas.getList("texto", Document.class).getFirst()).isEqualTo(texto.getFirst());
        Document vector = repository.construirPipelineSemantica(
                ColeccionConocimiento.POLICY, List.of(1.0d), FiltrosBusqueda.VACIO, 20).getFirst();
        assertThat(ramas.getList("semantica", Document.class)).containsExactly(vector);

        Document compuesto = texto.getFirst().get("$search", Document.class).get("compound", Document.class);
        assertThat(compuesto.getInteger("minimumShouldMatch")).isOne();
        List<Document> opciones = compuesto.getList("should", Document.class);
        assertThat(opciones).hasSize(4);
        assertThat(opciones.getFirst().get("text", Document.class).getString("query")).isEqualTo(consulta);
        Document refuerzo = opciones.get(2).get("compound", Document.class);
        assertThat(refuerzo.getList("must", Document.class)).containsExactly(
                new Document("phrase", new Document("path", "content").append("query", "entrega de mostrador")),
                new Document("phrase", new Document("path", "content").append("query", "entrega exprés")));
        Document puntaje = new Document("constant", new Document("value", 2));
        assertThat(refuerzo.get("score")).isEqualTo(puntaje);
        assertThat(opciones.getLast().get("phrase")).isEqualTo(new Document("path", "content")
                .append("query", List.of("alta demanda")).append("slop", 1).append("score", puntaje));
    }

    @Test
    void omiteParesConPalabrasFuncionalesSinPerderElConceptoDeLaPregunta() {
        String consulta = "Envío normal y envío urgente para productos. ¿Como hacer un reembolso parcial? "
                + "¿A dónde vuelve el dinero?";
        Document busqueda = repository.construirPipelineTexto(
                ColeccionConocimiento.POLICY, consulta, FiltrosBusqueda.VACIO, 3)
                .getFirst().get("$search", Document.class);
        Document pares = busqueda.get("compound", Document.class).getList("should", Document.class)
                .getLast().get("phrase", Document.class);
        assertThat(pares.getList("query", String.class)).containsExactly("reembolso parcial");
    }

    @Test
    void laComparacionPorSiSolaNoGeneraUnaFraseVacia() {
        Document busqueda = repository.construirPipelineTexto(
                ColeccionConocimiento.POLICY, "Envío normal o envío urgente", FiltrosBusqueda.VACIO, 3)
                .getFirst().get("$search", Document.class);
        List<Document> opciones = busqueda.get("compound", Document.class).getList("should", Document.class);
        assertThat(opciones).hasSize(3);
        assertThat(opciones.getLast()).containsOnlyKeys("compound");
    }

    @Test
    void limitaLosParesSinCruzarLaComparacionNiRepetirlos() {
        String consulta = "Entrega nacional. ¿Puedo combinar envío normal y envío urgente durante eventos especiales "
                + "con entrega nacional para productos frágiles? Embalaje seguro, transporte aéreo, "
                + "cobertura adicional, entrega programada.";
        Document busqueda = repository.construirPipelineTexto(
                ColeccionConocimiento.POLICY, consulta, FiltrosBusqueda.VACIO, 3)
                .getFirst().get("$search", Document.class);
        Document pares = busqueda.get("compound", Document.class).getList("should", Document.class)
                .getLast().get("phrase", Document.class);
        assertThat(pares.getList("query", String.class)).containsExactly(
                "entrega nacional", "eventos especiales", "productos frágiles", "embalaje seguro",
                "transporte aéreo", "cobertura adicional");
    }

    @Test
    void noRefuerzaExpresionesRepetidasIncompletasONoRelacionadasNiModificaFaqs() {
        for (String consulta : List.of("envío normal y envío normal", "envío normal y recogida urgente",
                "entrega DE   mostrador y entrega de mostrador", "envío normal y envío",
                "envío normal. Y envío urgente", "envío normal y envío urgente ".repeat(40))) {
            Document busqueda = repository.construirPipelineTexto(
                    ColeccionConocimiento.POLICY, consulta, FiltrosBusqueda.VACIO, 3)
                    .getFirst().get("$search", Document.class);
            List<Document> opciones = busqueda.get("compound", Document.class).getList("should", Document.class);
            assertThat(opciones).as(consulta).hasSize(2);
            assertThat(opciones.getFirst().get("text", Document.class).getString("query")).isEqualTo(consulta);
        }
        Document faq = repository.construirPipelineTexto(
                ColeccionConocimiento.FAQ, "envío normal y envío urgente", FiltrosBusqueda.VACIO, 3)
                .getFirst().get("$search", Document.class);
        assertThat(faq.get("compound", Document.class).getList("should", Document.class)).hasSize(2);
    }

    @Test
    void construyeFiltrosOpcionalesDePolicyIncluyendoCamposAusentesYCanalAll() {
        FiltrosBusqueda filtros = new FiltrosBusqueda("returns", null, "fragancias_corporales", "online", "store");

        Document filtroVec = repository.filtroVectorial(ColeccionConocimiento.POLICY, filtros);
        List<Document> andVec = filtroVec.getList("$and", Document.class);
        assertThat(andVec).hasSize(6).contains(new Document("metadata.locale", "es"));
        assertThat(andVec.get(0)).isEqualTo(new Document("metadata.status", "active"));
        assertThat(andVec.get(1)).isEqualTo(new Document("metadata.category", "returns"));
        assertThat(andVec.get(2).toJson()).contains("\"$exists\": false");
        assertThat(andVec.get(3).toJson()).contains("\"online\", \"all\"");
        assertThat(andVec.get(4).toJson()).contains("\"metadata.purchase_origin\"");

        List<Document> filtroTxt = repository.filtroDeTexto(ColeccionConocimiento.POLICY, filtros);
        assertThat(filtroTxt).hasSize(6);
        assertThat(filtroTxt.get(3).toJson()).contains("\"mustNot\"");
        assertThat(filtroTxt.get(3).toJson()).contains("\"online\", \"all\"");
    }

    @Test
    void construyePipelineVectorialYHibridoConCandidatosPesosYOrigen() {
        List<Double> vector = List.of(0.6d, 0.8d);

        List<Document> semantica = repository.construirPipelineSemantica(
                ColeccionConocimiento.POLICY, vector, FiltrosBusqueda.VACIO, 4
        );
        assertThat(semantica).hasSize(3);
        Document vs = semantica.get(0).get("$vectorSearch", Document.class);
        assertThat(vs.getString("index")).isEqualTo("policy_vector_index");
        assertThat(vs.getString("path")).isEqualTo("policy_embedding");
        assertThat(vs.getInteger("numCandidates")).isEqualTo(200);
        assertThat(vs.getInteger("limit")).isEqualTo(4);
        assertThat(vs.get("filter", Document.class).getList("$and", Document.class)).containsExactly(
                new Document("metadata.status", "active"), new Document("metadata.locale", "es"));

        List<Document> hibrida = repository.construirPipelineHibrida(
                ColeccionConocimiento.FAQ, "envío gratis", vector, FiltrosBusqueda.VACIO, 5
        );
        assertThat(hibrida).hasSize(5);
        Document rf = hibrida.get(0).get("$rankFusion", Document.class);
        assertThat(rf.getBoolean("scoreDetails")).isTrue();
        assertThat(rf.get("combination", Document.class).get("weights", Document.class))
                .isEqualTo(new Document("semantica", 1).append("texto", 1));

        Document pipelines = rf.get("input", Document.class).get("pipelines", Document.class);
        assertThat(pipelines.getList("semantica", Document.class).get(0)
                .get("$vectorSearch", Document.class).getInteger("limit")).isEqualTo(20);
        assertThat(pipelines.getList("texto", Document.class).get(1).getInteger("$limit")).isEqualTo(20);
        assertThat(hibrida.get(4)).isEqualTo(
                new Document("$project", new Document("detalle", 0).append("faq_embedding", 0))
        );
    }

    @Test
    void mapeaDocumentoHibridoDePolicyConOrigenEtiquetaDeCitaYFragmentoDeSeccion() {
        Document docSimulado = new Document("_id", "POL-DEVO-002#5")
                .append("content", "Devolución de compras en línea\nDevoluciones parciales\nTexto íntegro de la sección 5.")
                .append("score", 0.0328d)
                .append("origen", new Document("texto", 1).append("semantica", 2))
                .append("metadata", new Document("policy_id", "POL-DEVO-002")
                        .append("policy_name", "Devolución de compras en línea")
                        .append("policy_type", "policy")
                        .append("category", "returns")
                        .append("market", "global")
                        .append("locale", "es")
                        .append("effective_date", "2026-01-01")
                        .append("last_verified", "2026-12-10")
                        .append("version", 1)
                        .append("authority_level", 1)
                        .append("requires_human_escalation", false)
                        .append("status", "active")
                        .append("section_number", 5)
                        .append("section_title", "Devoluciones parciales"));

        when(mongoTemplate.aggregate(any(Aggregation.class), eq("policy"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(docSimulado), new Document()));

        List<ResultadoFuente> resultados = repository.buscarHibrida(
                ColeccionConocimiento.POLICY, "devolución parcial", List.of(1.0d), FiltrosBusqueda.VACIO, 3
        );

        ArgumentCaptor<Aggregation> captor = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongoTemplate).aggregate(captor.capture(), eq("policy"), eq(Document.class));
        assertThat(captor.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT)).hasSize(5);

        assertThat(resultados).hasSize(1);
        ResultadoFuente r = resultados.getFirst();
        assertThat(r.id()).isEqualTo("POL-DEVO-002#5");
        assertThat(r.etiquetaCita()).isEqualTo("POL-DEVO-002, sección 5");
        assertThat(r.fragmento()).isEqualTo("Texto íntegro de la sección 5.");
        assertThat(r.origen()).isNotNull();
        assertThat(r.origen().posicionTexto()).isEqualTo(1);
        assertThat(r.origen().posicionSemantica()).isEqualTo(2);
    }

    @Test
    void rechazaFiltrosConValoresFueraDeLasListasCerradas() {
        assertThatThrownBy(() -> new FiltrosBusqueda("categoria_inventada", null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FiltrosBusqueda(null, null, null, "whatsapp", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FiltrosBusqueda(null, null, null, null, "mercado_gris"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void idInternoEnDetalleYRefuerzoHibridoNoSeExponeEnCitas() {
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            var query = ArgumentCaptor.forClass(org.springframework.data.mongodb.core.query.Query.class);
            Document seccion = new Document("_id", "POL-DEVO-001#2@en").append("content", "Name\nTitle\nBody")
                    .append("metadata", new Document("locale", "en").append("policy_id", "POL-DEVO-001")
                            .append("section_number", 2).append("status", "active"));
            when(mongoTemplate.findOne(query.capture(), eq(Document.class), eq("policy"))).thenReturn(seccion);
            var resultado = repository.buscarPoliticaPorId("POL-DEVO-001#2").orElseThrow();
            assertThat(query.getValue().getQueryObject()).containsEntry("_id", "POL-DEVO-001#2@en")
                    .containsEntry("metadata.locale", "en");
            assertThat(resultado.id()).isEqualTo("POL-DEVO-001#2");
            assertThat(resultado.claveDom()).isEqualTo("POL-DEVO-001-2");
            assertThat(repository.buscarPoliticaPorId("POL-DEVO-001#2@en")).isEmpty();
            var hibrida = repository.construirPipelineHibrida(ColeccionConocimiento.POLICY,
                    "POL-DEVO-001#2", List.of(1.0), FiltrosBusqueda.VACIO, 5);
            assertThat(hibrida.get(1).toJson()).contains("POL-DEVO-001#2@en");
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }
}

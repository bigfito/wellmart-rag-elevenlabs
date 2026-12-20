package cloud.bigfito.rag.repository.catalogo;

import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoPolitica;
import cloud.bigfito.rag.model.catalogo.OrdenPolitica;
import org.bson.Document;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MongoCatalogoPoliticaRepositoryTests {

    @Test
    void reuneRelacionesDeTodasLasSeccionesSinRepetir() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        when(mongo.aggregate(any(Aggregation.class), eq("policy"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(seccion(1, List.of("POL-A"), List.of("FAQ-1", "FAQ-2")),
                        seccion(4, List.of("POL-A", "POL-B"), List.of("FAQ-2", "FAQ-3"))), new Document()));
        DocumentoPolitica doc = new MongoCatalogoPoliticaRepository(mongo).buscarPorId("POL-DEVO-001").orElseThrow();
        assertThat(doc.politicasRelacionadas()).containsExactly("POL-A", "POL-B");
        assertThat(doc.faqsRelacionadas()).containsExactly("FAQ-1", "FAQ-2", "FAQ-3");
        assertThat(doc.secciones()).extracting(s -> s.numero()).containsExactly(1, 4);
    }

    @Test
    void lasPaginasDosYTresDesplazan() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        ArgumentCaptor<Aggregation> captor = ArgumentCaptor.forClass(Aggregation.class);
        when(mongo.aggregate(captor.capture(), eq("policy"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(new Document("n", 80)), new Document()));
        MongoCatalogoPoliticaRepository repositorio = new MongoCatalogoPoliticaRepository(mongo);
        java.time.LocalDate hoy = java.time.LocalDate.of(2026, 12, 13);
        repositorio.listar(OrdenPolitica.ID, DireccionCatalogo.ASC, 2, 25, hoy);
        repositorio.listar(OrdenPolitica.ID, DireccionCatalogo.ASC, 3, 25, hoy);
        verify(mongo, times(4)).aggregate(any(Aggregation.class), eq("policy"), eq(Document.class));
        assertThat(salto(captor.getAllValues().get(1))).isEqualTo(25);
        assertThat(salto(captor.getAllValues().get(3))).isEqualTo(50);
        assertThat(limite(captor.getAllValues().get(1))).isEqualTo(25);
        assertThat(limite(captor.getAllValues().get(3))).isEqualTo(25);
    }

    @Test
    void elOrdenDeVigenciaEsInclusivoYAnteriorALaPagina() {
        MongoCatalogoPoliticaRepository repositorio = new MongoCatalogoPoliticaRepository(mock(MongoTemplate.class));
        java.time.LocalDate hoy = java.time.LocalDate.of(2026, 12, 13);
        List<Document> asc = repositorio.etapasListado(OrdenPolitica.ESTADO, DireccionCatalogo.ASC, 25, 25, hoy);
        List<Document> desc = repositorio.etapasListado(OrdenPolitica.ESTADO, DireccionCatalogo.DESC, 50, 25, hoy);
        List<Document> hasta = repositorio.etapasListado(OrdenPolitica.HASTA, DireccionCatalogo.DESC, 25, 25, hoy);

        assertThat(asc).extracting(Document::keySet).containsExactly(
                java.util.Set.of("$match"), java.util.Set.of("$group"), java.util.Set.of("$set"), java.util.Set.of("$sort"),
                java.util.Set.of("$skip"), java.util.Set.of("$limit"));
        assertThat(asc.get(4)).isEqualTo(new Document("$skip", 25));
        assertThat(asc.get(5)).isEqualTo(new Document("$limit", 25));
        assertThat(desc.get(4)).isEqualTo(new Document("$skip", 50));
        assertThat(hasta.get(4)).isEqualTo(new Document("$skip", 25));

        Document sortAsc = asc.get(3).get("$sort", Document.class);
        Document sortDesc = desc.get(3).get("$sort", Document.class);
        assertThat(sortAsc.keySet()).containsExactly("ordenEstado", "_id");
        assertThat(sortAsc.getInteger("ordenEstado")).isEqualTo(1);
        assertThat(sortAsc.getInteger("_id")).isEqualTo(1);
        assertThat(sortDesc.getInteger("ordenEstado")).isEqualTo(-1);
        assertThat(sortDesc.getInteger("_id")).isEqualTo(1);
        Document sortHasta = hasta.get(3).get("$sort", Document.class);
        assertThat(sortHasta.keySet()).containsExactly("finAusente", "hasta", "_id");
        assertThat(sortHasta.getInteger("finAusente")).isEqualTo(1);
        assertThat(sortHasta.getInteger("hasta")).isEqualTo(-1);
        assertThat(sortHasta.getInteger("_id")).isEqualTo(1);

        Document etiquetas = asc.get(2).get("$set", Document.class);
        Document sinHasta = new Document("$in", List.of(new Document("$ifNull", List.of("$hasta", "")), List.of("")));
        assertThat(etiquetas.get("finAusente")).isEqualTo(new Document("$cond", List.of(sinHasta, 1, 0)));
        List<?> vigencia = ((Document) ((Document) etiquetas.get("ordenEstado")).getList("$cond", Object.class).get(0))
                .getList("$and", Object.class);
        assertThat(vigencia.get(0)).isEqualTo(new Document("$eq", List.of("$estado", "active")));
        assertThat(((Document) vigencia.get(1)).getList("$or", Object.class).get(1))
                .isEqualTo(new Document("$lte", List.of("$desde", hoy.toString())));
        assertThat(((Document) vigencia.get(2)).getList("$or", Object.class).get(0)).isEqualTo(sinHasta);
        assertThat(((Document) vigencia.get(2)).getList("$or", Object.class).get(1))
                .isEqualTo(new Document("$gte", List.of("$hasta", hoy.toString())));
        assertThat(((Document) etiquetas.get("ordenEstado")).getList("$cond", Object.class).get(1)).isEqualTo("Vigente");
        assertThat(((Document) ((Document) etiquetas.get("ordenEstado")).getList("$cond", Object.class).get(2))
                .getList("$cond", Object.class).get(1)).isEqualTo("No vigente");
    }

    @Test
    void inglesAislaElConteoLaAgrupacionElDetalleYLosResultados() {
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.US);
            MongoTemplate mongo = mock(MongoTemplate.class);
            var captor = ArgumentCaptor.forClass(Aggregation.class);
            when(mongo.aggregate(captor.capture(), eq("policy"), eq(Document.class)))
                    .thenReturn(new AggregationResults<>(List.of(new Document("n", 55)), new Document()))
                    .thenReturn(new AggregationResults<>(List.of(), new Document()));
            var repo = new MongoCatalogoPoliticaRepository(mongo);
            assertThat(repo.listar(OrdenPolitica.ID, DireccionCatalogo.ASC, 1, 25, java.time.LocalDate.now()).total())
                    .isEqualTo(55);
            repo.buscarPorId("POL-DEVO-001");
            repo.porIds(List.of("POL-DEVO-001"));
            assertThat(captor.getAllValues()).hasSize(4).allSatisfy(agregacion ->
                    assertThat(agregacion.toPipeline(Aggregation.DEFAULT_CONTEXT).getFirst().get("$match", Document.class))
                            .containsEntry("metadata.locale", "en"));
            assertThat(etapa(captor.getAllValues().get(2), "$match").get("$match", Document.class))
                    .containsEntry("metadata.policy_id", "POL-DEVO-001");
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    private static int salto(Aggregation agregacion) {
        return entero(etapa(agregacion, "$skip"), "$skip");
    }

    private static int limite(Aggregation agregacion) {
        return entero(etapa(agregacion, "$limit"), "$limit");
    }

    private static Document etapa(Aggregation agregacion, String operador) {
        return agregacion.toPipeline(Aggregation.DEFAULT_CONTEXT).stream()
                .filter(documento -> documento.containsKey(operador))
                .findFirst()
                .orElseThrow();
    }

    private static int entero(Document etapa, String operador) {
        return ((Number) etapa.get(operador)).intValue();
    }

    private static Document seccion(int numero, List<String> politicas, List<String> faqs) {
        return new Document("content", "texto").append("tamano", 5).append("metadata", new Document("policy_id", "POL-DEVO-001")
                .append("policy_name", "Devoluciones").append("section_number", numero).append("section_title", "S" + numero)
                .append("status", "active").append("related_policy_ids", politicas).append("related_faq_ids", faqs));
    }
}

package cloud.bigfito.rag.repository.catalogo;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoFaq;
import cloud.bigfito.rag.model.catalogo.OrdenCatalogo;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MongoCatalogoFaqRepositoryTests {

    private MongoTemplate mongo;
    private MongoCatalogoFaqRepository repositorio;

    @BeforeEach
    void configurar() {
        mongo = mock(MongoTemplate.class);
        repositorio = new MongoCatalogoFaqRepository(mongo);
    }

    @Test
    void elListadoCalculaElTamanoConStrLenCpYDesempataPorId() {
        List<Document> etapas = repositorio.etapasListado(OrdenCatalogo.TAMANO, DireccionCatalogo.DESC, 75, 25);
        Document proyecto = etapas.get(1).get("$project", Document.class);
        Document orden = etapas.get(2).get("$sort", Document.class);

        assertThat(proyecto.keySet()).doesNotContain("faq_embedding", "content");
        assertThat(proyecto.get("tamano").toString()).contains("$strLenCP");
        assertThat(etapas.getFirst()).isEqualTo(new Document("$match", new Document("metadata.locale", "es")));
        assertThat(proyecto.getString("_id")).isEqualTo("$metadata.faq_id");
        assertThat(orden.getInteger("tamano")).isEqualTo(-1);
        assertThat(orden.getInteger("_id")).isEqualTo(1);
        assertThat(etapas.get(3)).isEqualTo(new Document("$skip", 75));
        assertThat(etapas.get(4)).isEqualTo(new Document("$limit", 25));
    }

    @Test
    void categoriaYEstadoOrdenanPorLaEtiquetaVisibleAntesDePaginar() {
        List<Document> asc = repositorio.etapasListado(OrdenCatalogo.CATEGORIA, DireccionCatalogo.ASC, 25, 25);
        Document categoria = asc.get(2).get("$sort", Document.class);
        String clave = asc.get(1).get("$project", Document.class).get("ordenCategoria").toString();

        assertThat(categoria.getInteger("ordenCategoria")).isEqualTo(1);
        assertThat(categoria.getInteger("_id")).isEqualTo(1);
        assertThat(clave).contains("Círculo Aura", "Descuentos y promociones", "$metadata.subcategory");
        assertThat(asc.get(3)).isEqualTo(new Document("$skip", 25));
        assertThat(asc.get(4)).isEqualTo(new Document("$limit", 25));

        List<Document> desc = repositorio.etapasListado(OrdenCatalogo.ESTADO, DireccionCatalogo.DESC, 0, 100);
        Document estado = desc.get(2).get("$sort", Document.class);
        String visible = desc.get(1).get("$project", Document.class).get("ordenEstado").toString();

        assertThat(estado.getInteger("ordenEstado")).isEqualTo(-1);
        assertThat(estado.getInteger("_id")).isEqualTo(1);
        assertThat(visible).contains("En revisión", "Obsoleta", "Vigente");
        assertThat(desc.get(3)).isEqualTo(new Document("$skip", 0));
        assertThat(desc.get(4)).isEqualTo(new Document("$limit", 100));
    }

    @Test
    void elDetalleTampocoProyectaElVector() {
        List<Document> etapas = repositorio.etapasDetalle("FAQ-PROD-001");
        Document proyecto = etapas.get(2).get("$project", Document.class);

        assertThat(etapas.get(0)).isEqualTo(new Document("$match", new Document("metadata.locale", "es")
                .append("metadata.faq_id", "FAQ-PROD-001")));
        assertThat(proyecto.keySet()).doesNotContain("faq_embedding", "content");
        assertThat(proyecto.get("tamano").toString()).contains("$strLenCP");
        assertThat(proyecto.getString("respuesta")).isEqualTo("$metadata.answer");
    }

    @Test
    void unaPaginaFueraDeRangoVuelveALaUltimaYNoDuplicaElId() {
        when(mongo.count(any(Query.class), eq("faq"))).thenReturn(87L);
        when(mongo.aggregate(any(Aggregation.class), eq("faq"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(fila("FAQ-DESC-016"), fila("FAQ-DESC-016")), new Document()));

        PaginaFaqs pagina = repositorio.listar(OrdenCatalogo.ID, DireccionCatalogo.ASC, 9, 25);

        assertThat(pagina.total()).isEqualTo(87);
        assertThat(pagina.pagina()).isEqualTo(4);
        assertThat(pagina.filas()).extracting(cloud.bigfito.rag.model.catalogo.FilaFaq::id).containsExactly("FAQ-DESC-016");
        assertThat(pagina.filas().getFirst().estado()).isEqualTo("obsoleto");
        assertThat(pagina.filas().getFirst().tamano()).isEqualTo(42);
    }

    @Test
    void sinIdsNoConsultaYUnIdAusenteQuedaVacio() {
        assertThat(repositorio.porIds(List.of())).isEmpty();
        verify(mongo, never()).aggregate(any(Aggregation.class), eq("faq"), eq(Document.class));

        when(mongo.aggregate(any(Aggregation.class), eq("faq"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(), new Document()));
        Optional<DocumentoFaq> ausente = repositorio.buscarPorId("FAQ-DEVO-999");
        assertThat(ausente).isEmpty();
    }

    @Test
    void inglesFiltraAntesDeContarOrdenarYResolverIdsPublicos() {
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.UK);
            var query = org.mockito.ArgumentCaptor.forClass(Query.class);
            when(mongo.count(any(Query.class), eq("faq"))).thenReturn(87L);
            when(mongo.aggregate(any(Aggregation.class), eq("faq"), eq(Document.class)))
                    .thenReturn(new AggregationResults<>(List.of(fila("FAQ-DEVO-001")), new Document()));
            assertThat(repositorio.listar(OrdenCatalogo.ID, DireccionCatalogo.ASC, 1, 25).total()).isEqualTo(87);
            verify(mongo).count(query.capture(), eq("faq"));
            assertThat(query.getValue().getQueryObject()).containsEntry("metadata.locale", "en");
            var lista = repositorio.etapasListado(OrdenCatalogo.ID, DireccionCatalogo.ASC, 0, 25);
            assertThat(lista.getFirst().get("$match", Document.class)).containsEntry("metadata.locale", "en");
            var detalle = repositorio.etapasDetalle("FAQ-DEVO-001");
            assertThat(detalle.getFirst().get("$match", Document.class)).containsEntry("metadata.locale", "en")
                    .containsEntry("metadata.faq_id", "FAQ-DEVO-001");
            assertThat(repositorio.etapasPorIds(List.of("FAQ-DEVO-001")).getFirst().get("$match", Document.class))
                    .containsEntry("metadata.locale", "en").containsKey("metadata.faq_id");
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    private static Document fila(String id) {
        return new Document("_id", id)
                .append("pregunta", "¿Cómo uso el cupón?")
                .append("categoria", "discounts")
                .append("subcategoria", "Cupones")
                .append("alcance", "general")
                .append("verificacion", "2026-03-01")
                .append("tamano", 42)
                .append("estado", "obsoleto")
                .append("sensible", false);
    }
}

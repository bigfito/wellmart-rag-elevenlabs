package cloud.bigfito.rag.controller.catalogo;

import java.net.URI;
import java.util.List;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.WellmartConfig;
import cloud.bigfito.rag.repository.busqueda.MongoConocimientoBusquedaRepository;
import cloud.bigfito.rag.repository.catalogo.MongoCatalogoFaqRepository;
import cloud.bigfito.rag.repository.catalogo.MongoCatalogoPoliticaRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import com.mongodb.MongoTimeoutException;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** RF-49. Interrumpe el acceso en MongoTemplate y sigue el enlace de la plantilla con los servicios reales. */
@WebMvcTest({FaqsController.class, PoliticasController.class})
@ActiveProfiles("atlas")
@Import({WellmartConfig.class, CatalogoFaqService.class, BusquedaConocimientoService.class,
        MongoCatalogoPoliticaRepository.class, CatalogoPoliticaService.class,
        MongoCatalogoFaqRepository.class, MongoConocimientoBusquedaRepository.class})
class RecuperacionAtlasPantallaTests {

    private static final String CONSULTA = "devolución A+B & 10%";
    private static final String ID = "FAQ-DEVO-001";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MongoTemplate mongo;

    @MockitoBean
    private EmbeddingsService embeddings;

    @Test
    @WithMockUser
    void reintentarTrasUnaInterrupcionDeAtlasRepiteLaConsultaSemanticaYRecuperaLaFaq() throws Exception {
        Document coincidencia = new Document("_id", ID).append("score", 0.86)
                .append("metadata", new Document("status", "activo").append("locale", "es").append("answer", "Presenta tu comprobante."));
        Document ficha = new Document("_id", ID).append("pregunta", "¿Cómo solicito una devolución?")
                .append("estado", "activo").append("categoria", "returns").append("tamano", 42);
        when(mongo.aggregate(any(Aggregation.class), eq("faq"), eq(Document.class)))
                .thenThrow(new DataAccessResourceFailureException("servidor-privado",
                        new MongoTimeoutException("detalle-privado")))
                .thenReturn(resultado(coincidencia))
                .thenReturn(resultado(ficha));

        String aviso = mvc.perform(get("/faqs").param("consulta", CONSULTA).param("tipo", "semantica"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(aviso).contains("No pudimos consultar los documentos", "Tu consulta se conservó")
                .doesNotContain("0 resultados", "Búsqueda sin resultados", "Buscar en texto completo",
                        "servidor-privado", "detalle-privado", ID);
        var enlace = Pattern.compile("<a\\b[^>]*href=\"([^\"]+)\"[^>]*>\\s*Reintentar\\s*</a>").matcher(aviso);
        assertThat(enlace.find()).as("Enlace de reintento del aviso").isTrue();
        URI reintentar = URI.create(enlace.group(1).replace("&amp;", "&"));
        assertThat(reintentar.getPath()).isEqualTo("/faqs");
        assertThat(reintentar.getRawQuery()).contains("tipo=semantica", "A%2BB", "%26", "10%25");

        String recuperada = mvc.perform(get(reintentar))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(recuperada).contains("1 resultado", ID, "¿Cómo solicito una devolución?", "Presenta tu comprobante.")
                .doesNotContain("Reintentar", "No pudimos consultar los documentos", "Búsqueda sin resultados");

        var captor = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongo, times(3)).aggregate(captor.capture(), eq("faq"), eq(Document.class));
        var etapas = captor.getAllValues().stream().map(a -> a.toPipeline(Aggregation.DEFAULT_CONTEXT)).toList();
        assertThat(etapas.get(1)).isEqualTo(etapas.getFirst());
        Document vector = etapas.getFirst().getFirst().get("$vectorSearch", Document.class);
        assertThat(vector).containsEntry("query", new Document("text", CONSULTA)).doesNotContainKey("queryVector");
        assertThat(etapas.get(2).getFirst()).containsEntry("$match", new Document("metadata.locale", "es")
                .append("metadata.faq_id", new Document("$in", List.of(ID))));
        verifyNoInteractions(embeddings);
    }

    @Test
    @WithMockUser
    void lasRutasPublicasSinSufijoSeleccionanElDetalleInglesYConservanLosEnlaces() throws Exception {
        String politica = "POL-DEVO-001";
        Document faq = new Document("_id", ID).append("pregunta", "How do I return an item?")
                .append("respuesta", "Bring your receipt.").append("estado", "activo").append("idioma", "en")
                .append("fuentes", List.of(politica + "#1")).append("categoria", "returns");
        Document meta = new Document("policy_id", politica).append("section_number", 1).append("locale", "en")
                .append("section_title", "Scope").append("policy_name", "Return window").append("status", "active")
                .append("category", "returns").append("related_faq_ids", List.of(ID));
        when(mongo.aggregate(any(Aggregation.class), eq("faq"), eq(Document.class))).thenReturn(resultado(faq));
        when(mongo.aggregate(any(Aggregation.class), eq("policy"), eq(Document.class))).thenReturn(resultado(
                new Document("_id", politica + "#1@en").append("metadata", meta).append("content", "Return within 30 days.")));

        String faqHtml = mvc.perform(get("/faqs/" + ID).header("Accept-Language", "en-US"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String politicaHtml = mvc.perform(get("/politicas/" + politica).header("Accept-Language", "en-US"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(faqHtml).contains("Bring your receipt.", "/politicas/" + politica).doesNotContain("@en", "%40en");
        assertThat(politicaHtml).contains("Return window", "/faqs/" + ID).doesNotContain("@en", "%40en");

        for (String coleccion : List.of("faq", "policy")) {
            var captor = ArgumentCaptor.forClass(Aggregation.class);
            verify(mongo).aggregate(captor.capture(), eq(coleccion), eq(Document.class));
            var primera = captor.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT).getFirst();
            assertThat(primera.get("$match", Document.class)).containsEntry("metadata.locale", "en")
                    .containsEntry("metadata." + coleccion + "_id", coleccion.equals("faq") ? ID : politica);
        }
    }

    private static AggregationResults<Document> resultado(Document documento) {
        return new AggregationResults<>(List.of(documento), new Document());
    }
}

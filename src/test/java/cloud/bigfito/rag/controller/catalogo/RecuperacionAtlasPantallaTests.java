package cloud.bigfito.rag.controller.catalogo;

import java.net.URI;
import java.util.List;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.WellmartConfig;
import cloud.bigfito.rag.repository.busqueda.MongoConocimientoBusquedaRepository;
import cloud.bigfito.rag.repository.catalogo.MongoCatalogoFaqRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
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
@WebMvcTest(FaqsController.class)
@ActiveProfiles("atlas")
@Import({WellmartConfig.class, CatalogoFaqService.class, BusquedaConocimientoService.class,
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
                .append("metadata", new Document("status", "activo").append("answer", "Presenta tu comprobante."));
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
        assertThat(etapas.get(2).getFirst()).containsEntry("$match", new Document("_id", new Document("$in", List.of(ID))));
        verifyNoInteractions(embeddings);
    }

    private static AggregationResults<Document> resultado(Document documento) {
        return new AggregationResults<>(List.of(documento), new Document());
    }
}

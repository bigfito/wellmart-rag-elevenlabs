package cloud.bigfito.rag;

import java.util.List;

import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Resultados de /fuentes contra MongoDB, mongot y embeddings reales, sin Claude (RF-31 y RF-23).
 */
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "prueba.it.fuentes")
@TestPropertySource(properties = "spring.ai.anthropic.api-key=clave-simulada-integracion")
class FuentesIntegracionIT {

    private static final List<String> NO_VIGENTES = List.of(
            "FAQ-DESC-016", "FAQ-FIDE-016", "POL-DEVO-011", "POL-ENVI-006", "POL-PROM-006"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BusquedaConocimientoService busqueda;

    @Autowired
    private MongoTemplate mongo;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    @DisplayName("/fuentes redirige a /faqs")
    void fuentesRedirigeAFaqs() throws Exception {
        mockMvc.perform(get("/fuentes").param("consulta", "BIENVENIDA").param("tipo", "texto"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/faqs"));
    }

    @Test
    @DisplayName("los tres tipos devuelven resultados en FAQs y políticas")
    void losTresTiposDevuelvenResultadosEnLosCatalogos() throws Exception {
        for (TipoBusqueda tipo : TipoBusqueda.values()) {
            mockMvc.perform(get("/faqs").param("consulta", "devolver un regalo").param("tipo", tipo.codigo()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("FAQ-")));
            mockMvc.perform(get("/politicas").param("consulta", "devolver un regalo").param("tipo", tipo.codigo()))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("POL-")));
        }
    }

    @Test
    @DisplayName("la búsqueda de texto encuentra BIENVENIDA en cada catálogo")
    void laBusquedaDeTextoEncuentraBienvenida() throws Exception {
        mockMvc.perform(get("/faqs").param("consulta", "BIENVENIDA").param("tipo", "texto"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ-DESC-002")));
        mockMvc.perform(get("/politicas").param("consulta", "BIENVENIDA").param("tipo", "texto"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("POL-PROM-002")));
    }

    @Test
    @DisplayName("ningún documento no vigente aparece en las búsquedas")
    void ningunDocumentoNoVigenteApareceEnNingunaPagina() throws Exception {
        for (TipoBusqueda tipo : TipoBusqueda.values()) {
            ResultadosBusqueda resultados = busqueda.buscar("devolución", tipo, 50);
            assertThat(identificadores(resultados)).doesNotContainAnyElementsOf(NO_VIGENTES);
            for (String ruta : List.of("/faqs", "/politicas")) {
                for (int pagina = 1; pagina <= 2; pagina++) {
                    String html = mockMvc.perform(get(ruta)
                                    .param("consulta", "devolución")
                                    .param("tipo", tipo.codigo())
                                    .param("pagina", String.valueOf(pagina)))
                            .andExpect(status().isOk())
                            .andReturn().getResponse().getContentAsString();
                    for (String prohibido : NO_VIGENTES) {
                        assertThat(html).doesNotContain(prohibido);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("los catálogos paginan la secuencia completa, incluida la última página")
    void losCatalogosPaginan() throws Exception {
        assertThat(idsDeTabla("/faqs", java.util.regex.Pattern.compile("FAQ-(?:PROD|COMP|DEVO|DESC|FIDE)-\\d{3}")))
                .containsExactlyElementsOf(idsFaq());
        assertThat(idsDeTabla("/politicas", java.util.regex.Pattern.compile("POL-[A-Z]{3,4}-\\d{3}")))
                .containsExactlyElementsOf(idsPolitica());
    }

    private java.util.List<String> idsFaq() {
        Query consulta = new Query().with(Sort.by(Sort.Direction.ASC, "_id"));
        consulta.fields().include("_id");
        return mongo.find(consulta, Document.class, "faq").stream().map(d -> String.valueOf(d.get("_id"))).toList();
    }

    private java.util.List<String> idsPolitica() {
        java.util.List<String> ids = new java.util.ArrayList<>(
                mongo.findDistinct(new Query(), "metadata.policy_id", "policy", String.class));
        ids.sort(java.util.Comparator.naturalOrder());
        return ids;
    }

    private java.util.List<String> idsDeTabla(String ruta, java.util.regex.Pattern patron) throws Exception {
        java.util.List<String> esperados = "/faqs".equals(ruta) ? idsFaq() : idsPolitica();
        int tamano = 25;
        int paginas = Math.max(1, (esperados.size() + tamano - 1) / tamano);
        java.util.List<String> vistos = new java.util.ArrayList<>();
        for (int pagina = 1; pagina <= paginas; pagina++) {
            String html = mockMvc.perform(get(ruta).param("pagina", String.valueOf(pagina)).param("tamano", "25"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("consulta="))))
                    .andReturn().getResponse().getContentAsString();
            int cuerpo = html.indexOf("<tbody");
            int finCuerpo = html.indexOf("</tbody>", cuerpo);
            assertThat(cuerpo).isGreaterThanOrEqualTo(0);
            java.util.List<String> dePagina = idsPorFila(html.substring(cuerpo, finCuerpo), patron);
            int esperadas = pagina < paginas ? tamano : esperados.size() - (paginas - 1) * tamano;
            assertThat(dePagina).hasSize(esperadas);
            vistos.addAll(dePagina);
        }
        return vistos;
    }

    private static java.util.List<String> idsPorFila(String cuerpo, java.util.regex.Pattern patron) {
        java.util.List<String> ids = new java.util.ArrayList<>();
        int desde = 0;
        while (true) {
            int fila = cuerpo.indexOf("<tr", desde);
            if (fila < 0) {
                return ids;
            }
            int fin = cuerpo.indexOf("</tr>", fila);
            java.util.regex.Matcher coincidencias = patron.matcher(cuerpo.substring(fila, fin));
            assertThat(coincidencias.find()).isTrue();
            String id = coincidencias.group();
            while (coincidencias.find()) {
                assertThat(coincidencias.group()).isEqualTo(id);
            }
            ids.add(id);
            desde = fin + 5;
        }
    }

    private static List<String> identificadores(ResultadosBusqueda resultados) {
        return java.util.stream.Stream.concat(resultados.faqs().stream(), resultados.politicas().stream())
                .map(ResultadoFuente::id)
                .toList();
    }
}

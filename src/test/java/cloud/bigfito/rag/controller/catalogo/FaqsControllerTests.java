package cloud.bigfito.rag.controller.catalogo;

import java.net.URI;
import java.util.List;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.CriteriosCatalogo;
import cloud.bigfito.rag.model.catalogo.DireccionCatalogo;
import cloud.bigfito.rag.model.catalogo.DocumentoFaq;
import cloud.bigfito.rag.model.catalogo.FilaBusqueda;
import cloud.bigfito.rag.model.catalogo.FilaFaq;
import cloud.bigfito.rag.model.catalogo.LecturaFaq;
import cloud.bigfito.rag.model.catalogo.OrdenCatalogo;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.catalogo.TextosFaq;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FaqsController.class)
class FaqsControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CatalogoFaqService catalogo;

    @Test
    @WithAnonymousUser
    void sinSesionNoMuestraElCatalogo() throws Exception {
        mockMvc.perform(get("/faqs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void abrirLaListaMuestraTodasYNoEsUnaBusqueda() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(
                new PaginaFaqs(List.of(fila("FAQ-PROD-001", "activo", false)), 87, 1, 25)
        ));
        when(catalogo.leer(anyString())).thenReturn(new LecturaFaq.Ok(documento("activo")));

        String html = mockMvc.perform(get("/faqs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("87 FAQs")))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("consulta=").doesNotContain("aria-invalid");

        String pregunta = enlace(html, "/faqs/FAQ-PROD-001");
        String pagina2 = enlace(html, "pagina=2");
        assertThat(pregunta).doesNotContain("consulta=");
        assertThat(pagina2).doesNotContain("consulta=");

        String detalle = mockMvc.perform(get(URI.create(pregunta)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(detalle).doesNotContain("consulta=").doesNotContain("aria-invalid");
        String volver = enlace(detalle, "Volver a FAQs");
        mockMvc.perform(get(URI.create(volver)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("consulta="))))
                .andExpect(content().string(not(containsString("aria-invalid"))));

        String lista = mockMvc.perform(get(URI.create(pagina2)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(lista).doesNotContain("consulta=").doesNotContain("aria-invalid");

        CriteriosCatalogo criterios = criterios();
        assertThat(criterios.buscando()).isFalse();
        assertThat(criterios.consultaVacia()).isFalse();
        assertThat(criterios.pagina()).isEqualTo(2);
    }

    @Test
    @WithMockUser
    void unaConsultaVaciaAvisaYNoBusca() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 87, 1, 25)));

        for (String blanco : List.of("   ", "\u2003", "\u00A0", "\t", "\n", "\u3000", " \t\u00A0")) {
            mockMvc.perform(get("/faqs").param("consulta", blanco).param("tipo", "texto"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(TextosFaq.AVISO_CONSULTA_VACIA)))
                    .andExpect(content().string(containsString("aria-invalid=\"true\"")))
                    .andExpect(content().string(not(containsString("0 resultados"))));
            CriteriosCatalogo criterios = criterios();
            assertThat(criterios.consultaVacia()).isTrue();
            assertThat(criterios.buscando()).isFalse();
        }
    }

    @Test
    @WithMockUser
    void losParametrosInvalidosUsanLaOmision() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 1, 1, 25)));

        mockMvc.perform(get("/faqs")
                        .param("pagina", "abc")
                        .param("tamano", "treinta")
                        .param("orden", "lado")
                        .param("direccion", "arriba")
                        .param("tipo", "foo"))
                .andExpect(status().isOk());

        CriteriosCatalogo criterios = criterios();
        assertThat(criterios.pagina()).isEqualTo(1);
        assertThat(criterios.tamano()).isEqualTo(25);
        assertThat(criterios.orden()).isEqualTo(OrdenCatalogo.ID);
        assertThat(criterios.direccion()).isEqualTo(DireccionCatalogo.ASC);
        assertThat(criterios.tipo()).isEqualTo(TipoBusqueda.HIBRIDA);
    }

    @Test
    @WithMockUser
    void ordenarPorTamanoDescendenteQuedaEnLaUrl() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(
                new PaginaFaqs(List.of(fila("FAQ-PROD-001", "activo", false)), 200, 1, 100)
        ));

        mockMvc.perform(get("/faqs").param("tamano", "100").param("orden", "tamano").param("direccion", "desc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("orden=tamano")))
                .andExpect(content().string(containsString("direccion=desc")))
                .andExpect(content().string(containsString("tamano=100")))
                .andExpect(content().string(containsString("pagina=2")));
    }

    @Test
    @WithMockUser
    void laHibridaMuestraLugarFragmentoYLasDosPosiciones() throws Exception {
        FilaFaq ficha = fila("FAQ-DEVO-001", "activo", false);
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.busqueda(List.of(
                new FilaBusqueda(ficha, 1, "Treinta días para devolverlo", "Texto: 2.º · Semántica: 1.º")
        )));

        mockMvc.perform(get("/faqs").param("tipo", "hibrida").param("consulta", "devolver un regalo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1.º")))
                .andExpect(content().string(containsString("Treinta días para devolverlo")))
                .andExpect(content().string(containsString("Texto: 2.º · Semántica: 1.º")))
                .andExpect(content().string(containsString("devolver un regalo")))
                .andExpect(content().string(containsString("de la búsqueda híbrida")))
                .andExpect(content().string(not(containsString("faq_embedding"))));
    }

    @Test
    @WithMockUser
    void siFaltanVectoresOfreceTextoYConservaLaConsulta() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.fallo(ResultadoCatalogo.Fallo.VECTORES));
        String consulta = "A+B & 10%";

        String html = mockMvc.perform(get("/faqs").param("consulta", consulta).param("tipo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Búsqueda no disponible")))
                .andExpect(content().string(containsString(TextosFaq.AVISO_VECTORES)))
                .andExpect(content().string(containsString("value=\"hibrida\"")))
                .andExpect(content().string(not(containsString("Búsqueda sin resultados"))))
                .andExpect(content().string(not(containsString("No encontramos preguntas frecuentes vigentes"))))
                .andReturn().getResponse().getContentAsString();
        String texto = enlace(html, "Buscar en texto completo");
        assertThat(texto).contains("A%2BB", "%26", "10%25", "tipo=texto").doesNotContain("%252B", "consulta=A+B");

        mockMvc.perform(get(URI.create(texto))).andExpect(status().isOk());
        CriteriosCatalogo criterios = criterios();
        assertThat(criterios.consulta()).isEqualTo(consulta);
        assertThat(criterios.tipo()).isEqualTo(TipoBusqueda.TEXTO);
    }

    @Test
    @WithMockUser
    void unFalloNoSePresentaComoCeroResultados() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.fallo(ResultadoCatalogo.Fallo.DATOS));
        String consulta = "A+B & 10%";

        String html = mockMvc.perform(get("/faqs").param("consulta", consulta).param("tipo", "semantica"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No pudimos consultar los documentos")))
                .andExpect(content().string(containsString("Tu consulta se conservó")))
                .andExpect(content().string(not(containsString("No encontramos preguntas frecuentes vigentes"))))
                .andReturn().getResponse().getContentAsString();
        String reintentar = enlace(html, "Reintentar");
        assertThat(reintentar).contains("A%2BB", "tipo=semantica").doesNotContain("%252B");

        mockMvc.perform(get(URI.create(reintentar))).andExpect(status().isOk());
        CriteriosCatalogo criterios = criterios();
        assertThat(criterios.consulta()).isEqualTo(consulta);
        assertThat(criterios.tipo()).isEqualTo(TipoBusqueda.SEMANTICA);
    }

    @Test
    @WithMockUser
    void ceroResultadosConservaLaConsulta() throws Exception {
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.busqueda(List.of()));

        mockMvc.perform(get("/faqs").param("consulta", "devolver un regalo").param("tipo", "texto"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No encontramos preguntas frecuentes vigentes")))
                .andExpect(content().string(containsString("value=\"devolver un regalo\"")))
                .andExpect(content().string(containsString("Ver todas las FAQs")));
    }

    @Test
    @WithMockUser
    void elDetalleMuestraLaFichaYElSkuSinEnlace() throws Exception {
        when(catalogo.leer(anyString())).thenReturn(new LecturaFaq.Ok(documento("activo")));
        when(catalogo.consultar(any())).thenReturn(ResultadoCatalogo.busqueda(List.of()));
        String consulta = "A+B & 10%";

        String html = mockMvc.perform(get("/faqs/FAQ-PROD-001")
                        .param("consulta", consulta)
                        .param("tipo", "hibrida")
                        .param("orden", "titulo")
                        .param("direccion", "desc")
                        .param("tamano", "50")
                        .param("pagina", "2"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("¿Cuál es el aroma?")
                .contains("Un aroma amaderado.")
                .contains("Solo en línea.")
                .contains("otra forma")
                .contains("aroma")
                .contains("/politicas/POL-DEVO-002#seccion-5")
                .contains("WM-CC-2401")
                .contains("A%2BB")
                .contains("orden=titulo")
                .contains("tamano=50")
                .contains("pagina=2")
                .doesNotContain("faq_embedding")
                .doesNotContain(">WM-CC-2401</a>")
                .doesNotContain("%252B")
                .doesNotContain("No sirve para responder");

        mockMvc.perform(get(URI.create(enlace(html, "Volver a FAQs")))).andExpect(status().isOk());
        assertThat(criterios().consulta()).isEqualTo(consulta);
        assertThat(criterios().tipo()).isEqualTo(TipoBusqueda.HIBRIDA);
        assertThat(criterios().orden()).isEqualTo(OrdenCatalogo.TITULO);
        assertThat(criterios().tamano()).isEqualTo(50);
        assertThat(criterios().pagina()).isEqualTo(2);
    }

    @Test
    @WithMockUser
    void unaFaqNoVigenteExplicaQueNoSirveParaResponder() throws Exception {
        when(catalogo.leer("FAQ-DESC-016")).thenReturn(new LecturaFaq.Ok(documentoObsoleto()));

        mockMvc.perform(get("/faqs/FAQ-DESC-016"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("está obsoleto")))
                .andExpect(content().string(containsString("No sirve para responder")));
    }

    @Test
    @WithMockUser
    void unIdInvalidoInexistenteOCaidoTieneMensajeClaro() throws Exception {
        when(catalogo.leer("malo")).thenReturn(new LecturaFaq.Invalido());
        when(catalogo.leer("FAQ-DEVO-999")).thenReturn(new LecturaFaq.Ausente());
        when(catalogo.leer("FAQ-PROD-001")).thenReturn(new LecturaFaq.Fallo());

        mockMvc.perform(get("/faqs/malo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TextosFaq.ERROR_ID)))
                .andExpect(content().string(not(containsString("caida-interna-xyz"))));
        mockMvc.perform(get("/faqs/FAQ-DEVO-999"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TextosFaq.ERROR_AUSENTE)));
        mockMvc.perform(get("/faqs/FAQ-PROD-001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No pudimos consultar el documento")))
                .andExpect(content().string(containsString("Reintentar")))
                .andExpect(content().string(not(containsString("DataAccess"))));
    }

    private CriteriosCatalogo criterios() {
        ArgumentCaptor<CriteriosCatalogo> captor = ArgumentCaptor.forClass(CriteriosCatalogo.class);
        verify(catalogo, org.mockito.Mockito.atLeastOnce()).consultar(captor.capture());
        return captor.getValue();
    }

    private static String enlace(String html, String marca) {
        int from = 0;
        while (from < html.length()) {
            int href = html.indexOf("href=\"", from);
            if (href < 0) {
                break;
            }
            int end = html.indexOf('"', href + 6);
            String valor = html.substring(href + 6, end).replace("&amp;", "&");
            int cierre = html.indexOf("</a>", end);
            String alrededor = cierre < 0 ? valor : html.substring(href, cierre);
            if (valor.contains(marca) || alrededor.contains(marca)) {
                return valor;
            }
            from = end + 1;
        }
        throw new AssertionError(marca);
    }

    private static FilaFaq fila(String id, String estado, boolean sensible) {
        return new FilaFaq(id, "¿Cuál es el aroma?", "product", "Fragancia", "producto", "Cedro Nocturno",
                "2026-12-01", 128, estado, sensible);
    }

    private static DocumentoFaq documento(String estado) {
        return new DocumentoFaq(
                "FAQ-PROD-001", "¿Cuál es el aroma?", "Un aroma amaderado.", "Solo en línea.",
                List.of("otra forma"), List.of("aroma"),
                List.of("POL-DEVO-002#5", "WM-CC-2401"),
                "product", "Fragancia", "producto", "Cedro Nocturno", "consultar_aroma", "es",
                false, "2026-12-01", estado, 128
        );
    }

    private static DocumentoFaq documentoObsoleto() {
        return new DocumentoFaq(
                "FAQ-DESC-016", "Cupón retirado", "Ya no aplica.", null,
                List.of(), List.of(), List.of(),
                "discounts", "Cupones", "general", null, "cupon", "es",
                null, "2026-01-01", "obsoleto", 40
        );
    }
}

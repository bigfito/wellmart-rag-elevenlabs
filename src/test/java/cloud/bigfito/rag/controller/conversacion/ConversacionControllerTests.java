package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings.Codigo;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.springframework.context.annotation.Import;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas unitarias de la capa web, plantillas Thymeleaf y cumplimiento de recursos estáticos
 * y variables CSS de {@code branding/BRANDING.md} (T6, RF-01 parcial y RF-24).
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "maria.lopez")
@Import({PresentadorEstados.class, IdiomaConfig.class})
class ConversacionControllerTests {

    private static final Pattern COLOR_LITERAL_EN_VALOR_CSS =
            Pattern.compile(":\\s*[^;{}]*(#[0-9a-fA-F]{3,8}\\b|rgba?\\()");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @Test
    @org.junit.jupiter.api.DisplayName("El chat tiene mejora progresiva y conserva el POST clásico")
    void chatTieneMejoraProgresivaYConservaElPostClasico() throws Exception {
        String html = mockMvc.perform(get("/home"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String js = Files.readString(Path.of("src/main/resources/static/js/chat.js"), StandardCharsets.UTF_8);

        assertThat(html)
                .contains("id=\"chat-panel\"", "id=\"chat-historial\"", "id=\"thread-list\"")
                .contains("id=\"query-form\"", "method=\"post\"", "name=\"modo\" value=\"hibrida\"")
                .contains("id=\"send-submit\"", "/js/chat.js")
                .doesNotContain("id=\"search-submit\"", "id=\"search-mode\"", "id=\"form-fuentes\"");
        assertThat(js)
                .contains("fetch(formulario.action", "new FormData(formulario)", "credentials: \"same-origin\"")
                .contains("respuesta.status !== 409", "new AbortController()", "pagehide")
                .contains("mostrarOperador(consulta, id)", "mostrarEspera(id)");
    }

    @Test
    void raizRedirigeAHomeYPantallaPrincipalMuestraAvisoDePrivacidadYHibridaPorOmision() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"));

        mockMvc.perform(get("/home"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"es\"")))
                .andExpect(content().string(containsString("Consulta al copiloto")))
                .andExpect(content().string(containsString("No incluyas contraseñas, CVV ni números completos de tarjeta.")))
                .andExpect(content().string(containsString("name=\"modo\" value=\"hibrida\"")))
                .andExpect(content().string(containsString("Enviar mensaje")));
    }

    @Test
    void turnoEnInglesConservaElPasajeYLocalizaLaCitaYElTextoCopiable() throws Exception {
        var fuente = new ResultadoFuente(1, 0.0328d, "POL-DEVO-002#5", ColeccionConocimiento.POLICY,
                "POL-DEVO-002", 5, "Texto original", "Plazos", "Treinta días.", null, "Treinta días.",
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1));
        var respuesta = new RespuestaCopiloto(EstadoRespuestaCopiloto.CON_FUENTES, "Returns", TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T20:15:08Z"),
                List.of(new FraseRespuesta("Treinta días.", TipoFrase.FUENTE, fuente, "Treinta días.")),
                List.of(), List.of(), null, null, List.of(fuente), List.of(fuente),
                new ResultadosBusqueda("Returns", TipoBusqueda.HIBRIDA, List.of(), List.of(fuente)));
        when(copilotoService.responder("Returns", TipoBusqueda.HIBRIDA)).thenReturn(respuesta);

        String html = mockMvc.perform(post("/home").with(csrf()).header("Accept-Language", "en-US")
                        .param("consulta", "Returns").param("modo", "hibrida"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("Treinta días.", "Sources: POL-DEVO-002, section 5", "Copy response",
                        "Sources for this query", "Search type: Hybrid", "Official policy (level 1)",
                        "Dec 11, 2026", "Combined RRF score: 0.0328", "Cited only (1)")
                .doesNotContain("Copiar respuesta", "Ver fuente", "sección 5", "Vigente desde", "??");
    }

    @Test
    void postHomeMuestraPreguntaRespuestaCitasFragmentosYBotonCopiar() throws Exception {
        ResultadoFuente pol = new ResultadoFuente(
                1, 0.0328d, "POL-DEVO-002#5", ColeccionConocimiento.POLICY, "POL-DEVO-002", 5,
                "Devolución de compras en línea", "Devoluciones parciales",
                "El costo de envío original no se reembolsa en devoluciones por cambio de opinión.",
                null, "Contenido completo POL-DEVO-002#5", "policy", "returns", 1, "global", "es",
                "2026-12-10", "2026-01-01", null, "active", 1, false, new OrigenHibrido(1, 1)
        );
        ResultadoFuente faq = new ResultadoFuente(
                1, 0.0310d, "FAQ-DEVO-009", ColeccionConocimiento.FAQ, "FAQ-DEVO-009", null,
                "¿Me reembolsan el costo de envío original cuando devuelvo un pedido?", null,
                "No, el costo de envío original pagado al comprar no se reembolsa por cambio de opinión.",
                "Plazo de 30 días naturales desde la entrega.", "Contenido completo FAQ-DEVO-009",
                "faq", "returns", null, null, "es", "2026-12-10", null, null, "activo", 5, false,
                new OrigenHibrido(1, 2)
        );

        ResultadosBusqueda resultados = new ResultadosBusqueda(
                "¿me regresan el envío?", TipoBusqueda.HIBRIDA, List.of(faq), List.of(pol)
        );
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES,
                "¿me regresan el envío?",
                TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T20:15:08Z"),
                List.of(new FraseRespuesta("No, el costo de envío original no se reembolsa en devoluciones por cambio de opinión.",
                        TipoFrase.FUENTE, pol, "el costo de envío original no se reembolsa")),
                List.of(new FraseRespuesta("Solo se reembolsa el importe neto pagado por las unidades devueltas.",
                        TipoFrase.FUENTE, faq, "importe neto pagado por las unidades devueltas")),
                List.of(FraseRespuesta.enlace("Confirma con el cliente la fecha de entrega.")),
                null,
                null,
                List.of(pol, faq),
                List.of(pol, faq),
                resultados
        );

        when(copilotoService.responder(eq("¿me regresan el envío?"), eq(TipoBusqueda.HIBRIDA)))
                .thenReturn(respuesta);

        mockMvc.perform(post("/home")
                        .with(csrf())
                        .param("consulta", "¿me regresan el envío?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("¿me regresan el envío?")))
                // Hora 20:15:08 UTC -> 14:15:08 CST (UTC−06:00) en Ciudad de México
                .andExpect(content().string(containsString("11 dic 2026, 14:15:08 CST (UTC\u221206:00)")))
                .andExpect(content().string(containsString("Respuesta generada con fuentes")))
                .andExpect(content().string(containsString("POL-DEVO-002, sección 5")))
                .andExpect(content().string(containsString("FAQ-DEVO-009")))
                .andExpect(content().string(containsString("href=\"#fuente-POL-DEVO-002-5\"")))
                .andExpect(content().string(containsString("id=\"fuente-POL-DEVO-002-5\"")))
                .andExpect(content().string(containsString("Fuentes de la consulta")))
                .andExpect(content().string(containsString("La búsqueda híbrida")))
                .andExpect(content().string(containsString("Solo las citadas (2)")))
                .andExpect(content().string(containsString("data-citada=\"true\"")))
                .andExpect(content().string(containsString("data-puntaje=\"Puntaje combinado RRF: 0.0328\"")))
                .andExpect(content().string(containsString("El costo de envío original no se reembolsa en devoluciones por cambio de opinión.")))
                .andExpect(content().string(containsString("data-cita-textual=\"el costo de envío original no se reembolsa\"")))
                .andExpect(content().string(containsString("Confirma con el cliente la fecha de entrega.")))
                .andExpect(content().string(containsString("Copiar respuesta")));
    }

    @Test
    void chatMuestraOtroOffsetEnElTextoVisible() throws Exception {
        ResultadosBusqueda resultados = new ResultadosBusqueda(
                "¿a qué hora?", TipoBusqueda.HIBRIDA, List.of(), List.of()
        );
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.SIN_INFORMACION,
                "¿a qué hora?",
                TipoBusqueda.HIBRIDA,
                Instant.parse("2022-07-15T18:00:00Z"),
                List.of(), List.of(), List.of(),
                "No hay fuentes vigentes para esa consulta.",
                null,
                List.of(), List.of(),
                resultados
        );
        when(copilotoService.responder(eq("¿a qué hora?"), eq(TipoBusqueda.HIBRIDA))).thenReturn(respuesta);

        String html = mockMvc.perform(post("/home")
                        .with(csrf())
                        .param("consulta", "¿a qué hora?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String visible = html.replaceAll("(?s)<[^>]*>", " ");

        assertThat(visible)
                .contains("15 jul 2022, 13:00:00 CDT (UTC−05:00)")
                .doesNotContain("15 jul 2022, 13:00:00 CST (UTC−06:00)");
    }

    @Test
    void conservaConsultaEscritaCuandoFallaElModeloOFallaLaBusquedaOEstaVacia() throws Exception {
        // 1. Consulta vacía -> muestra error de validación
        mockMvc.perform(post("/home").with(csrf()).param("consulta", "   ").param("modo", "texto"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ConversacionController.ERROR_CONSULTA_VACIA)))
                .andExpect(content().string(containsString("name=\"modo\" value=\"hibrida\"")));

        // 2. Fallo del modelo -> muestra las fuentes vigentes, un aviso sin detalles técnicos y conserva la consulta
        ResultadoFuente pol = new ResultadoFuente(
                1, 0.90d, "POL-ENVI-001#3", ColeccionConocimiento.POLICY, "POL-ENVI-001", 3,
                "Opciones, destinos y costos de envío", "Tarifas por país",
                "En México el envío estándar cuesta 99.00 MXN.", null, "Contenido",
                "policy", "shipping", 1, "global", "es", "2026-12-10", null, null, "active", 1, false, null
        );
        ResultadosBusqueda res = new ResultadosBusqueda("¿cuánto cuesta el envío en México?", TipoBusqueda.HIBRIDA, List.of(), List.of(pol));
        RespuestaCopiloto falloModelo = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.FALLO_MODELO,
                "¿cuánto cuesta el envío en México?",
                TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T20:00:00Z"),
                List.of(), List.of(), List.of(),
                null,
                "No pudimos generar la respuesta del copiloto en este momento. Tu consulta se conservó.",
                List.of(), List.of(pol), res
        );
        when(copilotoService.responder(eq("¿cuánto cuesta el envío en México?"), eq(TipoBusqueda.HIBRIDA)))
                .thenReturn(falloModelo);

        mockMvc.perform(post("/home")
                        .with(csrf())
                        .param("consulta", "¿cuánto cuesta el envío en México?")
                        .param("modo", "semantica"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No pudimos generar la respuesta")))
                .andExpect(content().string(not(containsString("Respuesta del copiloto"))))
                .andExpect(content().string(containsString("POL-ENVI-001, sección 3")))
                .andExpect(content().string(containsString("Sin coincidencias vigentes para esta consulta")))
                .andExpect(content().string(containsString("data-citada=\"false\"")))
                .andExpect(content().string(not(containsString("Solo las citadas"))))
                .andExpect(content().string(containsString(">¿cuánto cuesta el envío en México?</textarea>")));

        // 3. Fallo del servicio de embeddings -> conserva la consulta y oculta detalles técnicos
        when(copilotoService.responder(eq("pregunta con embeddings caído"), eq(TipoBusqueda.HIBRIDA)))
                .thenThrow(new ExcepcionEmbeddings(Codigo.SERVICIO_NO_DISPONIBLE, "Connection refused 127.0.0.1:8082"));

        mockMvc.perform(post("/home")
                        .with(csrf())
                        .param("consulta", "pregunta con embeddings caído")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No pude usar la búsqueda de vectores")))
                .andExpect(content().string(containsString("Buscar en texto")))
                .andExpect(content().string(not(containsString("8082"))))
                .andExpect(content().string(containsString(">pregunta con embeddings caído</textarea>")));
    }

    @Test
    void hojasDeEstiloYRecursosEstaticosCumplenLaGuiaDeMarcaEIncluyenLicencias() throws Exception {
        Path baseStatic = Path.of("src/main/resources/static");
        assertThat(baseStatic.resolve("css/wellmart.css")).isRegularFile();
        for (String hoja : new String[]{"base.css", "conversacion.css", "voz.css"}) {
            Path archivo = baseStatic.resolve("css").resolve(hoja);
            assertThat(archivo).isRegularFile();
            assertThat(COLOR_LITERAL_EN_VALOR_CSS.matcher(Files.readString(archivo)).find())
                    .as("Colores de marca sin literales en %s", hoja).isFalse();
        }
        assertThat(baseStatic.resolve("js/evidencia.js")).isRegularFile();

        // Verifica tipografías locales y sus tres licencias OFL
        assertThat(baseStatic.resolve("assets/fonts/SourceSans3-Regular.woff2")).isRegularFile();
        assertThat(baseStatic.resolve("assets/fonts/Fraunces-SemiBold.woff2")).isRegularFile();
        assertThat(baseStatic.resolve("assets/fonts/IBMPlexMono-Regular.woff2")).isRegularFile();
        assertThat(baseStatic.resolve("assets/fonts/SourceSans3-OFL.md")).isRegularFile();
        assertThat(baseStatic.resolve("assets/fonts/Fraunces-OFL.txt")).isRegularFile();
        assertThat(baseStatic.resolve("assets/fonts/IBMPlexMono-OFL.txt")).isRegularFile();

        // Verifica iconos Tabler y su licencia MIT
        assertThat(baseStatic.resolve("assets/icons/LICENSE")).isRegularFile();
        assertThat(baseStatic.resolve("assets/icons/book-2.svg")).isRegularFile();

        // Verifica que el HTML renderizado no carga ningún recurso ni enlace externo (http:// o https://)
        String htmlRenderizado = mockMvc.perform(get("/home"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        var doc = Jsoup.parse(htmlRenderizado);
        assertThat(doc.select("link[rel=stylesheet]").eachAttr("href"))
                .containsExactly("/css/wellmart.css", "/css/base.css", "/css/conversacion.css", "/css/voz.css");
        assertThat(doc.select("head script[defer]").eachAttr("src"))
                .containsSubsequence("/js/acceso.js", "/js/evidencia.js", "/js/chat.js");
        assertThat(doc.select("body.app.app-chat > .carril #app-nav")).hasSize(1);
        assertThat(doc.select("#panel-lateral.lateral #panel-evidencia[role=tabpanel]")).hasSize(1);
        assertThat(htmlRenderizado).doesNotContain("http://").doesNotContain("https://");
    }
}

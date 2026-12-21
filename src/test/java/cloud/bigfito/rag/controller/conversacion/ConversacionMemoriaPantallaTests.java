package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.memoria.ExcepcionTurnoEnCurso;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas MVC y de plantillas Thymeleaf para la conversación multi-turno en {@code /home}
 * (T5: RF-01, RF-03 y RF-44).
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "maria.lopez")
@Import({PresentadorEstados.class, OperadorAutenticadoService.class, ControlConcurrenciaConversacion.class})
class ConversacionMemoriaPantallaTests {

    private static final Pattern COLOR_LITERAL_EN_VALOR_CSS =
            Pattern.compile(":\\s*[^;{}]*(#[0-9a-fA-F]{3,8}\\b|rgba?\\()");

    private static final String TEXTO_POL_PLAZO =
            "Dispones de un plazo único de 30 días naturales contados a partir de la fecha de entrega.";
    private static final String TEXTO_POL_CONDICION =
            "El producto debe presentarse en su envase original sin roturas y conservar al menos el 80 % de su contenido.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ControlConcurrenciaConversacion controlConcurrencia;

    @Autowired
    private BusquedaConocimientoService busquedaService;

    @Autowired
    private TestMemoriaConfig.ModeloConmutable modeloConmutable;

    @Autowired
    private ConversacionMemoriaService conversaciones;

    @MockitoBean
    private ClienteService clienteService;

    @TestConfiguration
    static class TestMemoriaConfig {

        static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
        static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-11T20:00:00Z"), ZONA);

        @Bean
        ZoneId wellmartZoneId() {
            return ZONA;
        }

        @Bean
        BusquedaConocimientoService busquedaConocimientoService() {
            BusquedaConocimientoService mockBusqueda = mock(BusquedaConocimientoService.class);
            when(mockBusqueda.esFuenteVigente(any(ResultadoFuente.class), any(LocalDate.class))).thenReturn(true);
            return mockBusqueda;
        }

        @Bean
        InMemorySessionRepository inMemorySessionRepository() {
            return InMemorySessionRepository.builder().build();
        }

        @Bean
        TurnoMemoriaSessionService turnoMemoriaSessionService(InMemorySessionRepository repo) {
            return new TurnoMemoriaSessionService(repo, MemoriaProperties.porOmision());
        }

        @Bean
        ConversacionMemoriaService conversacionMemoriaService(
                TurnoMemoriaSessionService sessionService,
                InMemorySessionRepository repo
        ) {
            EmbeddingsService emb = mock(EmbeddingsService.class);
            when(emb.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
            return new ConversacionMemoriaService(sessionService, repo, emb, MemoriaProperties.porOmision(), RELOJ);
        }

        @Bean
        ModeloConmutable modeloConmutable() {
            return new ModeloConmutable();
        }

        @Bean
        CopilotoService copilotoService(
                BusquedaConocimientoService busquedaService,
                ModeloConmutable modeloConmutable,
                ConversacionMemoriaService memoriaService
        ) {
            return new CopilotoService(
                    busquedaService,
                    ChatClient.builder(modeloConmutable).build(),
                    CopilotoProperties.basicas(5, Duration.ofSeconds(30)),
                    RELOJ,
                    () -> true,
                    new ClassPathResource("prompts/instrucciones-sistema.txt"),
                    null,
                    null,
                    null,
                    memoriaService,
                    ZONA
            );
        }

        static final class ModeloConmutable implements ChatModel {
            private volatile ChatModel delegado = prompt -> respuestaJson("""
                    {"informacionSuficiente": true,
                     "respuestaDirecta": [{"texto": "Respuesta por omisión.", "tipo": "ENLACE"}],
                     "detalles": [], "condiciones": [], "explicacion": ""}
                    """);

            void fijar(ChatModel nuevo) {
                this.delegado = nuevo;
            }

            @Override
            public ChatResponse call(org.springframework.ai.chat.prompt.Prompt prompt) {
                return delegado.call(prompt);
            }
        }
    }

    private static RequestPostProcessor conversacionVisible() {
        return request -> {
            if (request.getSession().getAttribute(ConversacionController.CONVERSACION_SESION) instanceof String id) {
                request.addParameter("conversacionId", id);
            }
            return request;
        };
    }

    /** RF-52: precondition de agente conectado con una conversación activa real de prueba. */
    private MockHttpSession sesionConectada() {
        org.springframework.ai.session.Session sesion = conversaciones.asegurarConversacionActiva(null, "maria.lopez", 7L);
        when(clienteService.revalidar(7L)).thenReturn(java.util.Optional.of(
                new ClientePerfil(7L, "Ana", "Pérez", "ana@example.test", "0000000", 1L)));
        MockHttpSession http = new MockHttpSession();
        http.setAttribute(ClienteController.CLIENTE_SESION, 7L);
        http.setAttribute(ConversacionController.CONVERSACION_SESION, sesion.id());
        return http;
    }

    @Test
    void listaDeTurnosMuestraTodosLosTurnosEnOrdenYPersisteAlVolverAHome() throws Exception {
        ResultadoFuente pol1 = crearPolitica("POL-DEVO-001#2", TEXTO_POL_PLAZO);
        ResultadoFuente pol2 = crearPolitica("POL-DEVO-001#4", TEXTO_POL_CONDICION);
        when(busquedaService.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("p1", TipoBusqueda.HIBRIDA, List.of(), List.of(pol1)))
                .thenReturn(new ResultadosBusqueda("p2", TipoBusqueda.HIBRIDA, List.of(), List.of(pol2)));

        modeloConmutable.fijar(prompt -> respuestaJson("""
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega.",
                   "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#2",
                   "citaTextual": "plazo único de 30 días naturales"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """));

        MockHttpSession httpSession = sesionConectada();
        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(httpSession)
                        .param("consulta", "¿Cuántos días tengo para devolver?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Turno 1")));

        modeloConmutable.fijar(prompt -> respuestaJson("""
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Debe conservar al menos el 80 % de su contenido.",
                   "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#4",
                   "citaTextual": "conservar al menos el 80 % de su contenido"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """));

        String htmlDosTurnos = mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(httpSession)
                        .param("consulta", "¿Y si ya lo abrió?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        int idxP1 = htmlDosTurnos.indexOf("¿Cuántos días tengo para devolver?");
        int idxR1 = htmlDosTurnos.indexOf("Tienes 30 días naturales desde la entrega.");
        int idxP2 = htmlDosTurnos.indexOf("¿Y si ya lo abrió?");
        int idxR2 = htmlDosTurnos.indexOf("Debe conservar al menos el 80 % de su contenido.");
        assertThat(idxP1).isPositive();
        assertThat(idxR1).isGreaterThan(idxP1);
        assertThat(idxP2).isGreaterThan(idxR1);
        assertThat(idxR2).isGreaterThan(idxP2);

        // Cada turno tiene su propio botón y campo de copia independiente, sin IDs duplicados
        assertThat(htmlDosTurnos)
                .contains("id=\"texto-copiable-respuesta\"")
                .contains("id=\"texto-copiable-respuesta-2\"")
                .contains("data-copy-target=\"texto-copiable-respuesta\"")
                .contains("data-copy-target=\"texto-copiable-respuesta-2\"")
                .contains("POL-DEVO-001, sección 2")
                .contains("POL-DEVO-001, sección 4");

        // Al navegar a otra página y volver con GET /home, la conversación completa sigue como estaba
        String htmlAlVolver = mockMvc.perform(get("/home").session(httpSession))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"thread-empty\""))))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(htmlAlVolver)
                .contains("Turno 1")
                .contains("Turno 2")
                .contains("¿Cuántos días tengo para devolver?")
                .contains("Tienes 30 días naturales desde la entrega.")
                .contains("¿Y si ya lo abrió?")
                .contains("Debe conservar al menos el 80 % de su contenido.")
                .contains("data-cita-textual=\"plazo único de 30 días naturales\"")
                .contains("data-cita-textual=\"conservar al menos el 80 % de su contenido\"")
                .contains("data-fragmento=\"" + TEXTO_POL_PLAZO + "\"")
                .contains("data-fragmento=\"" + TEXTO_POL_CONDICION + "\"");

        // RF-44: otro operador con ese identificador en sesión no ve la conversación ajena
        mockMvc.perform(get("/home").session(httpSession).with(user("teresa.aguilar")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"thread-empty\"")))
                .andExpect(content().string(not(containsString("Tienes 30 días naturales desde la entrega."))));

        // Reanudación tras nueva sesión HTTP (reinicio de servidor) solo para la operadora dueña (RF-03 y RF-44)
        int attrIdx = htmlDosTurnos.indexOf("data-conversacion-id=\"");
        assertThat(attrIdx).isPositive();
        int inicioId = attrIdx + "data-conversacion-id=\"".length();
        String idConversacion = htmlDosTurnos.substring(inicioId, htmlDosTurnos.indexOf('"', inicioId));
        assertThat(idConversacion).isNotBlank();

        MockHttpSession sesionTrasReinicio = new MockHttpSession();
        mockMvc.perform(get("/home").param("conversacionId", idConversacion).session(sesionTrasReinicio))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tienes 30 días naturales desde la entrega.")))
                .andExpect(content().string(containsString("Debe conservar al menos el 80 % de su contenido.")));
        assertThat(sesionTrasReinicio.getAttribute(ConversacionController.CONVERSACION_SESION)).isEqualTo(idConversacion);

        MockHttpSession sesionOperadoraAjena = new MockHttpSession();
        mockMvc.perform(get("/home")
                        .param("conversacionId", idConversacion)
                        .session(sesionOperadoraAjena)
                        .with(user("teresa.aguilar")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"thread-empty\"")))
                .andExpect(content().string(not(containsString("Tienes 30 días naturales desde la entrega."))));
        assertThat(sesionOperadoraAjena.getAttribute(ConversacionController.CONVERSACION_SESION)).isNull();
    }

    @Test
    void turnoFallidoMuestraSuAvisoConservaLaConsultaEnLaCajaYEl409NoBorraLoEscrito() throws Exception {
        ResultadoFuente pol1 = crearPolitica("POL-DEVO-001#2", TEXTO_POL_PLAZO);
        when(busquedaService.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, List.of(), List.of(pol1)));

        MockHttpSession httpSession = sesionConectada();

        // Turno 1 exitoso
        modeloConmutable.fijar(prompt -> respuestaJson("""
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega.",
                   "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#2",
                   "citaTextual": "plazo único de 30 días naturales"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """));
        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(httpSession)
                        .param("consulta", "Primera pregunta")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk());

        // Turno 2 fallido -> muestra el aviso de fallo, conserva el turno 1 y deja la consulta en el textarea
        modeloConmutable.fijar(prompt -> {
            throw new RuntimeException("Error simulado del proveedor");
        });
        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(httpSession)
                        .param("consulta", "Consulta que falló en el modelo")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tienes 30 días naturales desde la entrega.")))
                .andExpect(content().string(containsString("No pudimos generar la respuesta")))
                .andExpect(content().string(containsString(">Consulta que falló en el modelo</textarea>")));

        // Bloqueo 409 sobre la conversación activa -> devuelve HTTP 409, muestra aviso y no borra lo escrito
        String conversacionId = (String) httpSession.getAttribute(ConversacionController.CONVERSACION_SESION);
        assertThat(conversacionId).isNotBlank();
        assertThat(controlConcurrencia.intentarAdquirir(conversacionId)).isTrue();
        try {
            mockMvc.perform(post("/home")
                            .with(csrf()).with(conversacionVisible())
                            .session(httpSession)
                            .param("consulta", "Consulta simultánea que debe conservarse")
                            .param("modo", "hibrida"))
                    .andExpect(status().isConflict())
                    .andExpect(content().string(containsString("Consulta en curso")))
                    .andExpect(content().string(containsString(ExcepcionTurnoEnCurso.MENSAJE_OPERADOR)))
                    .andExpect(content().string(containsString(">Consulta simultánea que debe conservarse</textarea>")))
                    .andExpect(content().string(containsString("Tienes 30 días naturales desde la entrega.")));
        } finally {
            controlConcurrencia.liberar(conversacionId);
        }
    }

    @Test
    void memoriaCssUsaExclusivamenteVariablesDeMarcaYReglasResponsivasSinEnlacesExternos() throws Exception {
        Path cssMemoria = Path.of("src/main/resources/static/css/conversacion.css");
        assertThat(cssMemoria).isRegularFile();

        String contenidoCss = Files.readString(cssMemoria, StandardCharsets.UTF_8);
        assertThat(COLOR_LITERAL_EN_VALOR_CSS.matcher(contenidoCss).find())
                .as("conversacion.css no debe usar colores hex ni rgb() fuera de las variables --wm-* de BRANDING.md")
                .isFalse();
        assertThat(contenidoCss)
                .contains("var(--wm-")
                .contains(".memory-proposal { display: grid;", ".memory-item { display: grid;")
                .containsSubsequence("@media (max-width: 47.99rem)", ".cite-inline { grid-column: 1;",
                        "@media (min-width: 64rem)", "clamp(21rem, 31vw, var(--wm-ancho-evidencia))");

        String html = mockMvc.perform(get("/home"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(html)
                .contains("/css/conversacion.css", "id=\"panel-memoria\"", "aria-controls=\"panel-memoria\"")
                .doesNotContain("http://")
                .doesNotContain("https://");
    }

    private static ChatResponse respuestaJson(String json) {
        ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                .finishReason("end_turn")
                .finishReasonCategory(FinishReasonCategory.COMPLETED)
                .build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(json), meta)));
    }

    private static ResultadoFuente crearPolitica(String id, String texto) {
        String docId = id.substring(0, id.indexOf('#'));
        int seccion = Integer.parseInt(id.substring(id.indexOf('#') + 1));
        return new ResultadoFuente(
                1, 0.92d, id, ColeccionConocimiento.POLICY, docId, seccion,
                "Política " + docId, "Sección " + seccion, texto, null, texto,
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1, 0.92d)
        );
    }
}

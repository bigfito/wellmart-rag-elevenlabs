package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas MVC del aviso de escalamiento en {@code /home} y en el historial de la conversación
 * (RF-21), incluido el turno reconstruido desde los eventos guardados.
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "maria.lopez")
@Import({PresentadorEstados.class, OperadorAutenticadoService.class, ControlConcurrenciaConversacion.class})
class EscalamientoPantallaTests {

    private static final String TEXTO_POL_PLAZO =
            "Dispones de un plazo único de 30 días naturales contados a partir de la fecha de entrega.";
    private static final String TEXTO_DESTINO =
            "Escala a Seguridad y Prevención de Fraude (seguridad@wellmart.example).";
    private static final String CANAL = "Seguridad y Prevención de Fraude (seguridad@wellmart.example)";

    private static final String JSON_CON_FUENTES_Y_FRAUDE = """
            {"informacionSuficiente": true,
             "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega.",
               "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#2",
               "citaTextual": "plazo único de 30 días naturales"}],
             "detalles": [], "condiciones": [], "explicacion": "", "motivoEscalamiento": "fraude"}
            """;
    private static final String JSON_SIN_INFORMACION_Y_FRAUDE = """
            {"informacionSuficiente": false, "respuestaDirecta": [], "detalles": [], "condiciones": [],
             "explicacion": "No consta el dato solicitado.", "motivoEscalamiento": "fraude"}
            """;
    private static final String JSON_NORMAL = """
            {"informacionSuficiente": true,
             "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega.",
               "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#2",
               "citaTextual": "plazo único de 30 días naturales"}],
             "detalles": [], "condiciones": [], "explicacion": ""}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BusquedaConocimientoService busquedaService;

    @Autowired
    private TestEscalamientoConfig.ModeloConmutable modeloConmutable;

    @Autowired
    private ConversacionMemoriaService conversaciones;

    @MockitoBean
    private ClienteService clienteService;

    @TestConfiguration
    static class TestEscalamientoConfig {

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
            private volatile ChatModel delegado = prompt -> respuestaJson(JSON_NORMAL);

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
    void turnoConFuentesMuestraElAvisoConMotivoDestinoYResumenCopiable() throws Exception {
        prepararBusqueda();
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2", TEXTO_DESTINO)));
        modeloConmutable.fijar(prompt -> respuestaJson(JSON_CON_FUENTES_Y_FRAUDE));

        String html = mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesionConectada())
                        .param("consulta", "me cobraron dos veces el mismo pedido")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(html)
                .contains("Este caso debe escalarse")
                .contains("Motivo: posible fraude")
                .contains("Destino: " + CANAL)
                .contains("Siguiente paso: copia el resumen y envíalo al equipo.")
                .contains("Copiar resumen para escalar")
                .contains("id=\"resumen-escalamiento-1\"")
                .contains("data-copy-target=\"resumen-escalamiento-1\"")
                .contains("Resumen copiado.")
                .contains("No se pudo copiar. Selecciona el resumen manualmente.")
                .doesNotContain(">Resolver<")
                .doesNotContain(">Descartar<");
        assertThat(html.indexOf("Este caso debe escalarse")).isGreaterThan(html.indexOf("<h3>Fuentes</h3>"));
    }

    @Test
    void turnoSinInformacionConAvisoNoMuestraLaAccionSugerida() throws Exception {
        prepararBusqueda();
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2", TEXTO_DESTINO)));
        modeloConmutable.fijar(prompt -> respuestaJson(JSON_SIN_INFORMACION_Y_FRAUDE));

        String html = mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesionConectada())
                        .param("consulta", "¿hay excepción para productos abiertos?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No tengo información suficiente")))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(html)
                .contains("Este caso debe escalarse")
                .contains("Motivo: posible fraude")
                .contains("Datos que faltan:")
                .doesNotContain("Acción sugerida")
                .doesNotContain(">Resolver<")
                .doesNotContain(">Descartar<");
        assertThat(html.indexOf("Este caso debe escalarse")).isPositive();
    }

    @Test
    void turnoSinInformacionSinAvisoConservaLaAccionSugerida() throws Exception {
        prepararBusqueda();
        modeloConmutable.fijar(prompt -> respuestaJson("""
                {"informacionSuficiente": false, "respuestaDirecta": [], "detalles": [], "condiciones": [],
                 "explicacion": "No consta el dato solicitado."}
                """));

        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesionConectada())
                        .param("consulta", "¿hay excepción para productos abiertos?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No tengo información suficiente")))
                .andExpect(content().string(containsString("Acción sugerida")))
                .andExpect(content().string(not(containsString("Este caso debe escalarse"))));
    }

    @Test
    void sinDestinoVerificadoMuestraElCanalNoDisponible() throws Exception {
        prepararBusqueda();
        when(busquedaService.politicaVigente("POL-ATEN-002#2")).thenReturn(Optional.empty());
        modeloConmutable.fijar(prompt -> respuestaJson(JSON_CON_FUENTES_Y_FRAUDE));

        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesionConectada())
                        .param("consulta", "me cobraron dos veces el mismo pedido")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Este caso debe escalarse")))
                .andExpect(content().string(containsString(
                        "Canal de escalamiento no disponible en las fuentes consultadas")))
                .andExpect(content().string(not(containsString("Destino:"))));
    }

    @Test
    void unTurnoNormalNoMuestraElAviso() throws Exception {
        prepararBusqueda();
        modeloConmutable.fijar(prompt -> respuestaJson(JSON_NORMAL));

        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesionConectada())
                        .param("consulta", "¿cuántos días tengo para devolver?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tienes 30 días naturales desde la entrega.")))
                .andExpect(content().string(not(containsString("Este caso debe escalarse"))))
                .andExpect(content().string(not(containsString("Copiar resumen para escalar"))));
    }

    @Test
    void elHistorialConservaElAvisoAlReleerloDeLosEventosGuardados() throws Exception {
        prepararBusqueda();
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2", TEXTO_DESTINO)));

        MockHttpSession sesion = sesionConectada();
        modeloConmutable.fijar(prompt -> respuestaJson(JSON_CON_FUENTES_Y_FRAUDE));
        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesion)
                        .param("consulta", "me cobraron dos veces el mismo pedido")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk());

        modeloConmutable.fijar(prompt -> respuestaJson(JSON_SIN_INFORMACION_Y_FRAUDE));
        mockMvc.perform(post("/home")
                        .with(csrf()).with(conversacionVisible())
                        .session(sesion)
                        .param("consulta", "¿hay excepción para productos abiertos?")
                        .param("modo", "hibrida"))
                .andExpect(status().isOk());

        String htmlMismaSesion = mockMvc.perform(get("/home").session(sesion))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(htmlMismaSesion)
                .contains("Este caso debe escalarse")
                .contains("id=\"resumen-escalamiento-1\"")
                .contains("id=\"resumen-escalamiento-2\"");

        String idConversacion = (String) sesion.getAttribute(ConversacionController.CONVERSACION_SESION);
        assertThat(idConversacion).isNotBlank();
        String htmlReanudado = mockMvc.perform(get("/home")
                        .param("conversacionId", idConversacion)
                        .session(sesionConectada()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(htmlReanudado)
                .contains("Este caso debe escalarse")
                .contains("Motivo: posible fraude")
                .contains("Destino: " + CANAL)
                .contains("Copiar resumen para escalar")
                .contains("id=\"resumen-escalamiento-1\"")
                .contains("id=\"resumen-escalamiento-2\"")
                .doesNotContain(">Resolver<")
                .doesNotContain(">Descartar<");
    }

    private void prepararBusqueda() {
        when(busquedaService.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, List.of(),
                        List.of(crearPolitica("POL-DEVO-001#2", TEXTO_POL_PLAZO))));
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
package cloud.bigfito.rag.controller.conversacion;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.conversacion.VistaFrase;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.conversacion.rastro.EstadoPaso;
import cloud.bigfito.rag.model.conversacion.rastro.VistaPaso;
import cloud.bigfito.rag.model.conversacion.rastro.VistaRastro;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.Session;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El rastro de cada turno en la conversación activa de {@code /home} (RF-10).
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "prueba.it.rastro")
@Import({PresentadorEstados.class, OperadorAutenticadoService.class, ControlConcurrenciaConversacion.class,
        RastroEnConversacionTests.Zona.class})
class RastroEnConversacionTests {

    private static final String CONVERSACION = "conv-rastro";
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConversacionController controller;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

    @MockitoBean
    private ConversacionMemoriaService memoria;

    @MockitoBean
    private HistorialService historial;

    @TestConfiguration
    static class Zona {
        @Bean
        ZoneId wellmartZoneId() {
            return ZONA;
        }
    }

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(controller, "historialService", historial);
        when(memoria.obtenerConversacionVigentePropia(eq(CONVERSACION), anyString(), eq(7L)))
                .thenReturn(Optional.of(mock(Session.class)));
        when(memoria.listarTurnosDeConversacion(eq(CONVERSACION), any())).thenReturn(turnos());
        when(historial.rastros(eq(CONVERSACION), eq(3))).thenReturn(List.of(
                rastro("rastro-con-fuentes"),
                rastro("rastro-sin-informacion"),
                rastro("rastro-turno-fallido")));
    }

    @Test
    void cadaTurnoMuestraSuRastroEnOrdenIncluidoElFallidoYElSinInformacion() throws Exception {
        String html = pagina();

        assertThat(html.indexOf("consulta con fuentes"))
                .isLessThan(html.indexOf("rastro-con-fuentes"));
        assertThat(html.indexOf("rastro-con-fuentes"))
                .isLessThan(html.indexOf("consulta sin datos"));
        assertThat(html.indexOf("consulta sin datos"))
                .isLessThan(html.indexOf("No tengo información suficiente"));
        assertThat(html.indexOf("No tengo información suficiente"))
                .isLessThan(html.indexOf("rastro-sin-informacion"));
        assertThat(html.indexOf("rastro-sin-informacion"))
                .isLessThan(html.indexOf("consulta fallida"));
        assertThat(html.indexOf("consulta fallida"))
                .isLessThan(html.indexOf("No pudimos generar la respuesta"));
        assertThat(html.indexOf("No pudimos generar la respuesta"))
                .isLessThan(html.indexOf("rastro-turno-fallido"));
        assertThat(html).contains("Cómo se obtuvo la respuesta").doesNotContain(" open");
    }

    @Test
    void elAvisoDePrivacidadYElFalloDePedidoMuestranAccionesDistintasDeLaBusquedaDocumental() throws Exception {
        when(memoria.listarTurnosDeConversacion(eq(CONVERSACION), any())).thenReturn(List.of(
                turno(EstadoRespuestaCopiloto.SIN_INFORMACION, "consulta por folio",
                        RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS, null),
                turno(EstadoRespuestaCopiloto.SIN_INFORMACION, "reintento",
                        RespuestaCopiloto.AVISO_FALLO_CONSULTA_PEDIDO, null)));

        when(historial.rastros(CONVERSACION, 2)).thenReturn(List.of(rastro("privacidad"), rastro("fallo")));
        assertThat(pagina()).contains("Acceso a pedidos", RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS,
                        "Consulta de pedido no disponible", RespuestaCopiloto.AVISO_FALLO_CONSULTA_PEDIDO)
                .doesNotContain("No tengo información suficiente", "reformula la consulta");
    }

    @Test
    void siElHistorialFallaLaPaginaConservaLosTurnosSinRastro() throws Exception {
        when(historial.rastros(anyString(), anyInt())).thenThrow(new IllegalStateException("Ana Solís"));

        String html = pagina();

        assertThat(html)
                .contains("consulta con fuentes")
                .contains("consulta sin datos")
                .contains("consulta fallida")
                .doesNotContain("Cómo se obtuvo la respuesta");
    }

    @Test
    void sinHistorialServiceNoSeMuestraElRastro() throws Exception {
        ReflectionTestUtils.setField(controller, "historialService", null);

        String html = pagina();

        assertThat(html)
                .contains("consulta con fuentes")
                .contains("consulta fallida")
                .doesNotContain("Cómo se obtuvo la respuesta");
    }

    private String pagina() throws Exception {
        when(clienteService.revalidar(7L)).thenReturn(java.util.Optional.of(
                new ClientePerfil(7L, "Ana", "Pérez", "ana@example.test", "0000000", 1L)));
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 7L);
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, CONVERSACION);
        return mockMvc.perform(get("/home").session(sesion))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private static List<VistaTurno> turnos() {
        return List.of(
                turno(EstadoRespuestaCopiloto.CON_FUENTES, "consulta con fuentes", null, null),
                turno(EstadoRespuestaCopiloto.SIN_INFORMACION, "consulta sin datos",
                        "No tengo información suficiente para confirmar esta condición.", null),
                turno(EstadoRespuestaCopiloto.FALLO_MODELO, "consulta fallida", null,
                        "No pudimos generar la respuesta.")
        );
    }

    private static VistaTurno turno(EstadoRespuestaCopiloto estado, String consulta, String mensaje, String aviso) {
        return new VistaTurno(
                estado,
                consulta,
                "Híbrida",
                "2026-12-12T16:00:00Z",
                "12 dic 2026, 10:00:00 CST (UTC−06:00)",
                estado == EstadoRespuestaCopiloto.CON_FUENTES
                        ? List.of(new VistaFrase("Respuesta fundada", false, null, null, null, false, null))
                        : List.of(),
                List.of(),
                List.of(),
                mensaje,
                aviso,
                "",
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );
    }

    private static VistaRastro rastro(String marca) {
        return new VistaRastro(
                marca,
                List.of(new VistaPaso("knowledge_search", Instant.parse("2026-12-12T16:00:00Z"), EstadoPaso.OK, marca)),
                List.of(),
                List.of(),
                List.of(),
                null,
                Duration.ofMillis(12),
                null
        );
    }
}

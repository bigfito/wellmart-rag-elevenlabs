package cloud.bigfito.rag.controller.voz;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.PropuestasVozService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Comprueba que las cuatro rutas comparten un único registro real a través de ambas cadenas. */
@WebMvcTest(controllers = {VozAgenteSesionController.class, ElevenAgentsToolsController.class,
        CustomLlmController.class, ElevenLabsWebhookController.class}, properties = {
        "wellmart.voz.habilitado=true", "wellmart.voz.agent-id=agente", "wellmart.voz.webhook-secret=simulado"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SeguridadConfig.class, ElevenLabsSeguridadConfig.class, IdiomaConfig.class,
        OperadorAutenticadoService.class, RegistroSesionVoz.class, PropuestasVozService.class})
class FlujoSesionVozTests {
    @TestConfiguration
    static class Tiempo {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;
    @MockitoSpyBean
    private RegistroSesionVoz sesiones;
    @MockitoBean
    private ElevenLabsApiClient cliente;
    @MockitoBean
    private BusquedaConocimientoService conocimiento;
    @MockitoBean
    private CopilotoPedidoRepository pedidos;
    @MockitoBean
    private CopilotoService copiloto;

    @Test
    void sinClienteNoSolicitaUrlNiEmiteSesion() throws Exception {
        mvc.perform(post("/voz/agente-sesion").with(user("operador")).with(csrf())
                        .param("clienteId", "10"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("cliente_requerido"));
        verifyNoInteractions(cliente, sesiones);
    }

    @Test
    void alCerrarLaLlamadaSePierdeElContextoEnPedidoYEnElCopiloto() throws Exception {
        when(cliente.obtenerSignedUrl("agente"))
                .thenReturn(new ElevenLabsApiClient.SignedUrlRespuesta("wss://simulado.invalid/voz"));
        byte[] inicio = mvc.perform(post("/voz/agente-sesion").with(user("operador")).with(csrf())
                        .header("Accept-Language", "en-US")
                        .sessionAttr(ClienteController.CLIENTE_SESION, 10L)
                        .sessionAttr(ConversacionController.CONVERSACION_SESION, "interna"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.locale").value("en"))
                .andReturn().getResponse().getContentAsByteArray();
        String token = JsonMapper.builder().build().readTree(inicio).at("/dynamicVariables/session_token").stringValue();
        String pedido = """
                {"sessionToken":"%s","folio":"wm 0016","customer_id":20}
                """.formatted(token);
        String turno = """
                {"messages":[{"role":"user","content":"Order?"}],"stream":false,
                 "extra_body":{"session_token":"%s","clienteId":20,"conversacionId":"externa"}}
                """.formatted(token);
        var respuesta = new RespuestaCopiloto(EstadoRespuestaCopiloto.SIN_INFORMACION, "Order?",
                TipoBusqueda.HIBRIDA, Instant.EPOCH, null, null, null, "Aviso", null, null, null, null);
        when(copiloto.responder("Order?", TipoBusqueda.HIBRIDA, 10L, "interna", Locale.ENGLISH)).thenReturn(respuesta);
        when(copiloto.responder("Order?", TipoBusqueda.HIBRIDA, null, null, Locale.forLanguageTag("es")))
                .thenReturn(respuesta);

        enviar("tools/pedido", pedido).andExpect(jsonPath("$.estado").value("NO_ENCONTRADO"));
        enviar("v1/chat/completions", turno).andExpect(jsonPath("$.object").value("chat.completion"));
        enviar("webhooks/post-call", """
                {"conversation_id":"externa","session_token":"%s"}
                """.formatted(token)).andExpect(jsonPath("$.estado").value("SIN_RESUMEN"));
        enviar("tools/pedido", pedido).andExpect(jsonPath("$.estado").value("REQUIERE_CLIENTE"));
        enviar("v1/chat/completions", turno).andExpect(jsonPath("$.object").value("chat.completion"));

        verify(pedidos).pedidoPorFolio("WM-0016", 10L);
        verify(copiloto).responder("Order?", TipoBusqueda.HIBRIDA, 10L, "interna", Locale.ENGLISH);
        verify(copiloto).responder("Order?", TipoBusqueda.HIBRIDA, null, null, Locale.forLanguageTag("es"));
        verifyNoMoreInteractions(pedidos, copiloto);
    }

    private ResultActions enviar(String ruta, String cuerpo) throws Exception {
        return mvc.perform(post("/api/elevenlabs/" + ruta).header("Authorization", "Bearer simulado")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk());
    }
}

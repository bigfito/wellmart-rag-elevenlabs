package cloud.bigfito.rag.controller.conversacion;

import org.springframework.security.test.context.support.WithMockUser;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(username = "maria.lopez")
@WebMvcTest(ConversacionController.class)
@Import(PresentadorEstados.class)
class ConversacionClienteTests {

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
    void consultaPasaClienteRevalidadoYFraseDatoEnlazaAlPedido() throws Exception {
        ClientePerfil ana = new ClientePerfil(1L, "Ana", "Solís", "ana@correo.demo", "+525500010001", 1);
        when(clienteService.revalidar(1)).thenReturn(Optional.of(ana));
        ResultadosBusqueda resultados = new ResultadosBusqueda("pedido", TipoBusqueda.HIBRIDA, List.of(), List.of());
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES, "pedido", TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T18:00:00Z"),
                List.of(FraseRespuesta.dato("El pedido WM-0010 está enviado.", "pedido:WM-0010")),
                List.of(), List.of(), null, null, List.of(), List.of(), resultados
        );
        when(copilotoService.responder("pedido", TipoBusqueda.HIBRIDA, 1L)).thenReturn(respuesta);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ClienteController.CLIENTE_SESION, 1L);

        mockMvc.perform(post("/home").with(csrf()).session(session).param("consulta", "pedido").param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("El pedido WM-0010 está enviado.")))
                .andExpect(content().string(containsString("href=\"/pedidos/WM-0010\"")))
                .andExpect(content().string(containsString("pedido:WM-0010")));

        verify(copilotoService).responder("pedido", TipoBusqueda.HIBRIDA, 1L);
    }
}

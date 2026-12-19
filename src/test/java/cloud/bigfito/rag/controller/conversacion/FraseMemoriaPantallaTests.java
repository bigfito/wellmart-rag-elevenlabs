package cloud.bigfito.rag.controller.conversacion;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La pantalla distingue una frase que sale de una memoria del cliente (RF-04).
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "prueba.it.mem")
@Import(PresentadorEstados.class)
class FraseMemoriaPantallaTests {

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
    void unaFraseDeMemoriaSeMuestraConElTextoMemoriaDelClienteYSinSuIdentificador() throws Exception {
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES, "¿Cómo prefiere devolver?", TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T18:00:00Z"),
                List.of(FraseRespuesta.memoria("El cliente prefiere devolver sus compras en la tienda física de su país.", "mem2-id-real")),
                List.of(), List.of(), null, null, List.of(), List.of(),
                new ResultadosBusqueda("¿Cómo prefiere devolver?", TipoBusqueda.HIBRIDA, List.of(), List.of()),
                RecuperacionMemorias.consultaGeneral(), null);
        when(copilotoService.responder(anyString(), any())).thenReturn(respuesta);

        String html = mockMvc.perform(post("/home").with(csrf())
                        .param("consulta", "¿Cómo prefiere devolver?").param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        int frase = html.indexOf("El cliente prefiere devolver sus compras en la tienda física de su país.");
        assertThat(frase).isPositive();
        String despues = html.substring(frase, Math.min(html.length(), frase + 400));
        assertThat(despues).contains("data-memoria-cliente=\"true\"").contains("Memoria del cliente");
        assertThat(html).doesNotContain("mem2-id-real");
    }
}

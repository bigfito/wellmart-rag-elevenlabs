package cloud.bigfito.rag.controller.fuentes;

import java.nio.charset.StandardCharsets;

import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El inicio ofrece únicamente el envío híbrido del chat, también sin JavaScript. */
@WithMockUser(username = "prueba.it.cuatro")
@WebMvcTest(ConversacionController.class)
@Import({PresentadorEstados.class, BuscarFuentesDesdeInicioTests.ZonaTestConfig.class})
class BuscarFuentesDesdeInicioTests {

    private static final String CONSULTA = "dias de devolucion";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

    @Test
    @DisplayName("El chat conserva su POST híbrido y retira el acceso auxiliar a fuentes")
    void elChatConservaSuPostHibridoYRetiraElAccesoAuxiliar() throws Exception {
        String inicio = html(get("/home"));
        String formulario = formularioDeClase(inicio, "id=\"query-form\"");

        assertThat(inicio)
                .doesNotContain("id=\"search-mode\"", "id=\"search-submit\"", "id=\"form-fuentes\"")
                .doesNotContain("Buscar fuentes", "/js/fuentes.js")
                .contains("/js/chat.js");
        assertThat(formulario)
                .contains("method=\"post\"", "action=\"/home\"")
                .contains("name=\"modo\" value=\"hibrida\"", "name=\"consulta\"", "name=\"_csrf\"");
    }

    @Test
    @DisplayName("El envío normal usa híbrida y no expone consulta ni token en la URL")
    void elEnvioNormalUsaHibridaSinConsultaNiTokenEnLaUrl() throws Exception {
        when(copilotoService.responder(eq(CONSULTA), eq(TipoBusqueda.HIBRIDA)))
                .thenThrow(new ExcepcionEmbeddings(
                        ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE, "vectores"));

        MvcResult resultado = mockMvc.perform(post("/home").with(csrf()).param("consulta", CONSULTA))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(resultado.getRequest().getRequestURI()).isEqualTo("/home");
        assertThat(resultado.getRequest().getQueryString()).isNull();
        verify(copilotoService).responder(CONSULTA, TipoBusqueda.HIBRIDA);
    }

    private String html(org.springframework.test.web.servlet.RequestBuilder peticion) throws Exception {
        return mockMvc.perform(peticion)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private static String formularioDeClase(String html, String marca) {
        int id = html.indexOf(marca);
        assertThat(id).isGreaterThanOrEqualTo(0);
        int apertura = html.lastIndexOf("<form", id);
        int cierre = html.indexOf("</form>", id);
        assertThat(apertura).isGreaterThanOrEqualTo(0);
        assertThat(cierre).isGreaterThan(id);
        return html.substring(apertura, cierre);
    }

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        java.time.ZoneId wellmartZoneId() {
            return java.time.ZoneId.of("America/Mexico_City");
        }
    }
}

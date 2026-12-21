package cloud.bigfito.rag.controller.voz;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contrato bilingüe de ElevenAgents en /home y no regresión del chat M1-04. */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "maria.lopez")
@Import({PresentadorEstados.class, IdiomaConfig.class})
class VozVistaTests {

    private static final Map<String, Map<String, String>> TEXTOS = Map.of(
            "es", Map.ofEntries(
                    Map.entry("titulo", "Agente de voz"),
                    Map.entry("iniciar", "Iniciar agente"),
                    Map.entry("detener", "Detener agente"),
                    Map.entry("estado", "Agente desconectado"),
                    Map.entry("aviso", "Avise al cliente que esta conversación de voz se transcribe para darle seguimiento."),
                    Map.entry("alerta", "Se detectó una alerta de escalamiento; revise la conversación antes de continuar."),
                    Map.entry("propuesta", "Propuesta pendiente de confirmación")),
            "en", Map.ofEntries(
                    Map.entry("titulo", "Voice agent"),
                    Map.entry("iniciar", "Start agent"),
                    Map.entry("detener", "Stop agent"),
                    Map.entry("estado", "Agent disconnected"),
                    Map.entry("aviso", "Let the customer know this voice conversation is transcribed for follow-up."),
                    Map.entry("alerta", "An escalation alert was detected; review the conversation before continuing."),
                    Map.entry("propuesta", "Proposal awaiting confirmation"))
    );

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
    void homeEnEspanolRenderizaElevenAgentsYConservaElChat() throws Exception {
        verificarHome("es");
    }

    @Test
    void homeEnInglesRenderizaElevenAgentsYConservaElChat() throws Exception {
        verificarHome("en");
    }

    private void verificarHome(String idioma) throws Exception {
        String html = mockMvc.perform(get("/home").with(csrf())
                        .header("Accept-Language", idioma))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Document home = Jsoup.parse(html);
        Map<String, String> texto = TEXTOS.get(idioma);

        assertThat(home.select("html").attr("lang")).isEqualTo(idioma);
        assertThat(home.select("head link[rel=stylesheet]").eachAttr("href"))
                .containsExactly("/css/wellmart.css", "/css/base.css", "/css/conversacion.css", "/css/voz.css");
        List<String> scripts = home.select("head script[src]").eachAttr("src");
        assertThat(scripts).contains("/js/evidencia.js", "/js/chat.js", "/js/agente-voz.js");
        assertThat(scripts.indexOf("/js/agente-voz.js")).isGreaterThan(scripts.indexOf("/js/chat.js"));
        assertThat(scripts.indexOf("/js/agente-voz.js")).isGreaterThan(scripts.indexOf("/js/evidencia.js"));
        assertThat(home.select("meta[name=_csrf]").attr("content")).isNotBlank();
        assertThat(home.select("meta[name=_csrf_header]").attr("content")).isNotBlank();

        assertThat(home.select("#voz-agente")).hasSize(1);
        assertThat(home.select("#voz-agente").attr("data-sesion-url")).isEqualTo("/voz/agente-sesion");
        assertThat(home.select("#voz-agente").attr("aria-label")).isEqualTo(texto.get("titulo"));
        assertThat(home.select("#voz-agente-iniciar").text()).isEqualTo(texto.get("iniciar"));
        assertThat(home.select("#voz-agente-iniciar").attr("data-icon")).isEqualTo("phone");
        assertThat(home.select("#voz-agente-detener").text()).isEqualTo(texto.get("detener"));
        assertThat(home.select("#voz-agente-detener").hasAttr("hidden")).isTrue();
        assertThat(home.select("#voz-agente-detener").hasAttr("disabled")).isTrue();
        assertThat(home.select("#voz-agente-estado").text()).isEqualTo(texto.get("estado"));
        assertThat(home.select("#voz-agente-estado").attr("aria-live")).isEqualTo("polite");
        assertThat(home.select("#voz-agente-aviso").text()).isEqualTo(texto.get("aviso"));
        assertThat(home.select("#voz-agente-transcripcion").hasAttr("hidden")).isTrue();
        assertThat(home.select("#voz-agente-transcripcion").attr("aria-live")).isEqualTo("polite");
        assertThat(home.select("#voz-agente-alerta").text()).isEqualTo(texto.get("alerta"));
        assertThat(home.select("#voz-agente-alerta").attr("role")).isEqualTo("alert");
        assertThat(home.select("#voz-agente-alerta").hasAttr("hidden")).isTrue();
        assertThat(home.select("#voz-agente-propuesta").text()).isEqualTo(texto.get("propuesta"));

        assertThat(home.select(".carril")).hasSize(1);
        assertThat(home.select(".cuenta")).hasSize(1);
        assertThat(home.select("#conexion-agente")).hasSize(1);
        assertThat(home.select("#conectar")).hasSize(1);
        assertThat(home.select("#desconectar")).hasSize(1);
        assertThat(home.select("#query-form")).hasSize(1);
        assertThat(home.select("#customer-query")).hasSize(1);
        assertThat(home.select("#send-submit")).hasSize(1);
    }
}

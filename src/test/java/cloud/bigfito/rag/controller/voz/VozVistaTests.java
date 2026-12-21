package cloud.bigfito.rag.controller.voz;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
                    Map.entry("propuesta", "Propuesta pendiente de confirmación"),
                    Map.entry("escuchar", "Escuchar al cliente"),
                    Map.entry("escuchaTitulo", "Escuchando al cliente"),
                    Map.entry("terminar", "Terminar y revisar"),
                    Map.entry("escribir", "Escribir en su lugar"),
                    Map.entry("revisarTitulo", "Revisa lo que se entendió"),
                    Map.entry("revisarGuia", "El texto está en el campo de abajo. Corrige folios, fechas e importes antes de enviarlo: nada se consulta hasta que tú lo envías."),
                    Map.entry("leer", "Leer la respuesta"),
                    Map.entry("pausar", "Pausar"),
                    Map.entry("progreso", "Progreso de lectura"),
                    Map.entry("detenerLectura", "Detener"),
                    Map.entry("lecturaInicial", "Cada frase se resalta junto a su prueba mientras se lee.")),
            "en", Map.ofEntries(
                    Map.entry("titulo", "Voice agent"),
                    Map.entry("iniciar", "Start agent"),
                    Map.entry("detener", "Stop agent"),
                    Map.entry("estado", "Agent disconnected"),
                    Map.entry("aviso", "Let the customer know this voice conversation is transcribed for follow-up."),
                    Map.entry("alerta", "An escalation alert was detected; review the conversation before continuing."),
                    Map.entry("propuesta", "Proposal awaiting confirmation"),
                    Map.entry("escuchar", "Listen to the customer"),
                    Map.entry("escuchaTitulo", "Listening to the customer"),
                    Map.entry("terminar", "Finish and review"),
                    Map.entry("escribir", "Type instead"),
                    Map.entry("revisarTitulo", "Review what was understood"),
                    Map.entry("revisarGuia", "The text is in the field below. Correct folios, dates and amounts before sending: nothing is looked up until you send it."),
                    Map.entry("leer", "Read aloud"),
                    Map.entry("pausar", "Pause"),
                    Map.entry("progreso", "Playback progress"),
                    Map.entry("detenerLectura", "Stop"),
                    Map.entry("lecturaInicial", "Each sentence highlights alongside its evidence as it is read."))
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

    @ParameterizedTest
    @ValueSource(strings = {"es", "en"})
    void porDefectoSoloMuestraElAgenteDelChat(String idioma) throws Exception {
        Document home = verificarHome(mockMvc, idioma);
        assertThat(home.select("#voz-agente, #voz-agente-iniciar, #voz-agente-detener, script[src=/js/agente-voz.js]"))
                .isEmpty();
    }

    @Nested
    @EnableConfigurationProperties(ElevenLabsProperties.class)
    @TestPropertySource(properties = {"wellmart.voz.habilitado=true",
            "wellmart.voz.agente-conversacional.habilitado=true"})
    class AgenteHabilitado {
        @ParameterizedTest
        @ValueSource(strings = {"es", "en"})
        void renderizaElevenAgentsYConservaElChat(String idioma, @Autowired MockMvc mvc) throws Exception {
            Document home = verificarHome(mvc, idioma);
            verificarAgente(home, TEXTOS.get(idioma));
            assertThat(home.select("#conectar[disabled], #voz-agente-iniciar[disabled]")).hasSize(2);

            when(clienteService.revalidar(10L)).thenReturn(java.util.Optional.of(
                    new ClientePerfil(10L, "Ana", "Pérez", "ana@example.test", "0000000", 1L)));
            var identificado = Jsoup.parse(mvc.perform(get("/home").header("Accept-Language", idioma)
                            .sessionAttr(ClienteController.CLIENTE_SESION, 10L))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
            assertThat(identificado.select("#conectar:not([disabled]), #voz-agente-iniciar:not([disabled])")).hasSize(2);
        }
    }

    @Nested
    @EnableConfigurationProperties(ElevenLabsProperties.class)
    @TestPropertySource(properties = {"wellmart.voz.habilitado=true",
            "wellmart.voz.agente-conversacional.habilitado=false"})
    class AgenteDeshabilitadoConVozHabilitada {
        @ParameterizedTest
        @ValueSource(strings = {"es", "en"})
        void ocultaElevenAgentsYConservaElChat(String idioma, @Autowired MockMvc mvc) throws Exception {
            Document home = verificarHome(mvc, idioma);
            assertThat(home.select("#voz-agente, #voz-agente-iniciar, #voz-agente-detener, script[src=/js/agente-voz.js]"))
                    .isEmpty();
        }
    }

    @Nested
    @EnableConfigurationProperties(ElevenLabsProperties.class)
    @TestPropertySource(properties = {"wellmart.voz.habilitado=false",
            "wellmart.voz.agente-conversacional.habilitado=true"})
    class VozDeshabilitadaConAgenteHabilitado {
        @ParameterizedTest
        @ValueSource(strings = {"es", "en"})
        void ocultaElevenAgentsCuandoVozEstaDeshabilitada(String idioma, @Autowired MockMvc mvc) throws Exception {
            Document home = verificarHome(mvc, idioma);
            assertThat(home.select("#voz-agente, #voz-agente-iniciar, #voz-agente-detener, script[src=/js/agente-voz.js]"))
                    .isEmpty();
        }
    }

    @Test
    void turnoConFuentesRenderizaLecturaLocalizadaEnEspanolEIngles() throws Exception {
        var fuente = new ResultadoFuente(1, 0.0328d, "POL-DEVO-002#5", ColeccionConocimiento.POLICY,
                "POL-DEVO-002", 5, "Devoluciones", "Plazos", "Treinta días.", null, "Treinta días.",
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1));
        var respuesta = new RespuestaCopiloto(EstadoRespuestaCopiloto.CON_FUENTES, "Consulta", TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T20:15:08Z"),
                List.of(new FraseRespuesta("Treinta días.", TipoFrase.FUENTE, fuente, "Treinta días.")),
                List.of(), List.of(), null, null, List.of(fuente), List.of(fuente),
                new ResultadosBusqueda("Consulta", TipoBusqueda.HIBRIDA, List.of(), List.of(fuente)));
        when(copilotoService.responder("Consulta", TipoBusqueda.HIBRIDA)).thenReturn(respuesta);

        for (String idioma : List.of("es", "en")) {
            String html = mockMvc.perform(post("/home").with(csrf())
                            .header("Accept-Language", idioma)
                            .param("consulta", "Consulta").param("modo", "hibrida"))
                    .andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);
            Document home = Jsoup.parse(html);
            assertThat(home.select("li[data-turno-respuesta=1] button[data-voz-leer][data-turno-indice=1]"))
                    .hasSize(1);
            assertThat(home.select("button[data-voz-leer]").attr("data-icon")).isEqualTo("volume-2");
            assertThat(home.select("button[data-voz-leer]").text()).isEqualTo(TEXTOS.get(idioma).get("leer"));
        }
    }

    private Document verificarHome(MockMvc mockMvc, String idioma) throws Exception {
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
        assertThat(scripts).contains("/js/evidencia.js", "/js/chat.js", "/js/voz.js");
        assertThat(home.select("meta[name=_csrf]").attr("content")).isNotBlank();
        assertThat(home.select("meta[name=_csrf_header]").attr("content")).isNotBlank();

        assertThat(home.select("#query-form").attr("data-scribe-token-url")).isEqualTo("/voz/scribe-token");
        assertThat(home.select("#query-form").attr("data-sintetizar-url")).isEqualTo("/voz/sintetizar");
        assertThat(home.select("#voz-escuchar").attr("aria-label")).isEqualTo(texto.get("escuchar"));
        assertThat(home.select("#voz-escuchar").attr("data-icon")).isEqualTo("microphone");
        assertThat(home.select("#voz-escucha-panel").hasAttr("hidden")).isTrue();
        assertThat(home.select("#voz-escucha-titulo").text()).isEqualTo(texto.get("escuchaTitulo"));
        assertThat(home.select("#voz-terminar-revisar").text()).isEqualTo(texto.get("terminar"));
        assertThat(home.select("#voz-escribir-lugar").text()).isEqualTo(texto.get("escribir"));
        assertThat(home.select("#voz-revisar-panel").hasAttr("hidden")).isTrue();
        assertThat(home.select("#voz-revisar-titulo").text()).isEqualTo(texto.get("revisarTitulo"));
        assertThat(home.select("#voz-revisar-guia").text()).isEqualTo(texto.get("revisarGuia"));
        assertThat(home.select("#voz-lectura-barra").hasAttr("hidden")).isTrue();
        assertThat(home.select("#voz-lectura-barra").attr("aria-label")).isEqualTo(texto.get("leer"));
        assertThat(home.select("#voz-leer-pausar").text()).isEqualTo(texto.get("pausar"));
        assertThat(home.select("#voz-leer-pausar").attr("data-icon")).isEqualTo("player-pause");
        assertThat(home.select("#voz-leer-detener").text()).isEqualTo(texto.get("detenerLectura"));
        var progreso = home.select("#voz-lectura-barra input#voz-leer-progreso[type=range][disabled]");
        assertThat(progreso).hasSize(1);
        assertThat(progreso.attr("aria-label")).isEqualTo(texto.get("progreso"));
        assertThat(progreso.attr("step")).isEqualTo("100");
        assertThat(home.select("#voz-leer-tiempo[aria-live=off]").text()).isEqualTo("0:00 / 0:00");
        assertThat(home.select("#voz-lectura-estado").text()).isEqualTo(texto.get("lecturaInicial"));

        assertThat(home.select(".carril")).hasSize(1);
        assertThat(home.select(".cuenta")).hasSize(1);
        assertThat(home.select("#conexion-agente")).hasSize(1);
        assertThat(home.select("#conectar")).hasSize(1);
        assertThat(home.select("#desconectar")).hasSize(1);
        assertThat(home.select("#query-form")).hasSize(1);
        assertThat(home.select("#customer-query")).hasSize(1);
        assertThat(home.select("#send-submit")).hasSize(1);
        return home;
    }

    private void verificarAgente(Document home, Map<String, String> texto) {
        List<String> scripts = home.select("head script[src]").eachAttr("src");
        assertThat(scripts).contains("/js/evidencia.js", "/js/chat.js", "/js/agente-voz.js", "/js/voz.js");
        assertThat(scripts.indexOf("/js/agente-voz.js")).isGreaterThan(scripts.indexOf("/js/chat.js"));
        assertThat(scripts.indexOf("/js/agente-voz.js")).isGreaterThan(scripts.indexOf("/js/evidencia.js"));
        assertThat(scripts.indexOf("/js/voz.js")).isGreaterThan(scripts.indexOf("/js/agente-voz.js"));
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
    }
}

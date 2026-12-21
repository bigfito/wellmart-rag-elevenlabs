package cloud.bigfito.rag.controller.voz;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.only;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@WebMvcTest(controllers = CustomLlmController.class, properties = {
        "wellmart.voz.habilitado=true", "wellmart.voz.webhook-secret=simulado-local"
})
@Import(ElevenLabsSeguridadConfig.class)
class CustomLlmControllerTests {
    private static final String RUTA = "/api/elevenlabs/v1/chat/completions";
    private static final Locale ES = Locale.forLanguageTag("es");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SesionVozActiva SESION = new SesionVozActiva(
            "sesion-simulada", "operador", 10L, "conv-10", Locale.ENGLISH, Instant.MAX);

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private CopilotoService copiloto;
    @MockitoBean
    private RegistroSesionVoz sesiones;

    @Test
    void rechazaSinAutenticacionAntesDeResolverLaSesion() throws Exception {
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("""
                        {"error":"unauthorized"}
                        """));
        verifyNoInteractions(sesiones, copiloto);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", """
            {"messages":[null,{"role":"system","content":"Instrucción"},
                         {"role":"user","content":"   "},{"role":"assistant","content":"Texto"}]}
            """, """
            {"messages":[{"role":"user","content":[{"type":"image_url","text":"ignorar"},{"type":"text"}]}]}
            """})
    void exigeUnMensajeDeUsuarioConTexto(String cuerpo) throws Exception {
        mvc.perform(solicitud(cuerpo).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"error":{"message":"user_message_required","type":"invalid_request_error"}}
                        """));
        verifyNoInteractions(sesiones, copiloto);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"stream\":true,"})
    void emiteSoloLasFrasesVerificadasDelUltimoTurnoYRespetaLaSesion(String stream) throws Exception {
        when(sesiones.resolver(SESION.sessionToken())).thenReturn(Optional.of(SESION));
        when(copiloto.responder("¿Cuánto tarda?", TipoBusqueda.HIBRIDA, 10L, "conv-10", ES))
                .thenReturn(conFrases());

        String eventos = recibirSse(solicitud("""
                {%s "customer_id":20, "clienteId":20, "conversacionId":"conv-20",
                 "messages":[{"role":"user","content":"Turno anterior"},
                             {"role":"user","content":[{"type":"text","text":" ¿Cuánto "},
                                 {"type":"image_url","text":"ignorar"},{"type":"text","text":"tarda?"}]},
                             {"role":"assistant","content":"Ignorar"},{"role":"user","content":" "}],
                 "elevenlabs_extra_body":{"session_token":"sesion-simulada","locale":"es-MX","customer_id":20},
                 "extra_body":{"session_token":"otro","locale":"en"}}
                """.formatted(stream)).header("X-Wellmart-Session-Token", "otro")
                .header("X-Wellmart-Locale", "en").header("customer_id", "20"));

        verify(copiloto, only()).responder("¿Cuánto tarda?", TipoBusqueda.HIBRIDA, 10L, "conv-10", ES);
        comprobarSse(eventos, "Llegará mañana.", " Consulta \"Envíos\".", " Sujeto a\nexistencias.");
    }

    @Test
    void respondeJsonCompletoConElModeloSolicitadoYElIdiomaDeSesionSinFiltrarReferencias() throws Exception {
        when(sesiones.resolver(SESION.sessionToken())).thenReturn(Optional.of(SESION));
        when(copiloto.responder("When?", TipoBusqueda.HIBRIDA, 10L, "conv-10", Locale.ENGLISH))
                .thenReturn(conFrases());
        mvc.perform(solicitud("""
                        {"stream":false,"model":"modelo-prueba","messages":[{"role":"user","content":" When? "}],
                         "extra_body":{"session_token":"sesion-simulada","clienteId":20}}
                        """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.created").isNumber())
                .andExpect(jsonPath("$.object").value("chat.completion"))
                .andExpect(jsonPath("$.model").value("modelo-prueba"))
                .andExpect(jsonPath("$.choices.length()").value(1))
                .andExpect(jsonPath("$.choices[0].index").value(0))
                .andExpect(jsonPath("$.choices[0].finish_reason").value("stop"))
                .andExpect(jsonPath("$.choices[0].message.role").value("assistant"))
                .andExpect(jsonPath("$.choices[0].message.content")
                        .value("Llegará mañana. Consulta \"Envíos\". Sujeto a\nexistencias."));
        verify(copiloto, only()).responder("When?", TipoBusqueda.HIBRIDA, 10L, "conv-10", Locale.ENGLISH);
    }

    @Test
    void usaCabecerasDeRespaldoYElAvisoDeFalloSinOtrosDatosDelModelo() throws Exception {
        var sesionEs = new SesionVozActiva("sesion-es", "operador", 10L, "conv-10", ES, Instant.MAX);
        when(sesiones.resolver(sesionEs.sessionToken())).thenReturn(Optional.of(sesionEs));
        when(copiloto.responder("Check", TipoBusqueda.HIBRIDA, 10L, "conv-10", Locale.ENGLISH))
                .thenReturn(sinFrases(EstadoRespuestaCopiloto.FALLO_MODELO, "Omitir", "Try again later."));
        String eventos = recibirSse(solicitud("""
                {"messages":[{"role":"user","content":"Check"}]}
                """).header("X-Wellmart-Session-Token", sesionEs.sessionToken()).header("X-Wellmart-Locale", "en_GB"));
        comprobarSse(eventos, "Try again later.");
        verify(copiloto, only()).responder("Check", TipoBusqueda.HIBRIDA, 10L, "conv-10", Locale.ENGLISH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"session_token\":\"invalido\"}"})
    void sinSesionIgnoraIdentidadesExternasYEmiteElMensajeSinInformacion(String extra) throws Exception {
        when(copiloto.responder("Pedido", TipoBusqueda.HIBRIDA, null, null, ES))
                .thenReturn(sinFrases(EstadoRespuestaCopiloto.SIN_INFORMACION, "Identifica al cliente.", "Omitir"));
        String eventos = recibirSse(solicitud("""
                {"messages":[{"role":"user","content":"Pedido"}],"extra_body":%s,"customer_id":20,
                 "clienteId":20,"elevenlabs_extra_body":{"customer_id":20,"conversacionId":"externa"}}
                """.formatted(extra)).header("clienteId", "20").header("conversacionId", "externa"));
        comprobarSse(eventos, "Identifica al cliente.");
        verify(copiloto, only()).responder("Pedido", TipoBusqueda.HIBRIDA, null, null, ES);
    }

    @ParameterizedTest
    @ValueSource(strings = {"es", "en"})
    void usaRespaldoLocalizadoSiNoHayTextoAprovechable(String idioma) throws Exception {
        Locale locale = Locale.forLanguageTag(idioma);
        when(copiloto.responder("?", TipoBusqueda.HIBRIDA, null, null, locale))
                .thenReturn(sinFrases(EstadoRespuestaCopiloto.SIN_INFORMACION, "  ", "Omitir"));
        String eventos = recibirSse(solicitud("""
                {"messages":[{"role":"user","content":"?"}],"extra_body":{"locale":"%s"}}
                """.formatted(idioma)));
        comprobarSse(eventos, Mensajes.fuente().getMessage("aviso.sinInformacion", null, locale));
    }

    @Test
    void ocultaLosTokensYElTextoEnElDiagnosticoDeSolicitud() {
        var cuerpo = JSON.readValue("""
                {"messages":[{"role":"user","content":"privado"}],"extra_body":{"session_token":"primero"},
                 "elevenlabs_extra_body":{"session_token":"segundo"}}
                """, CustomLlmController.Solicitud.class);
        assertThat(cuerpo.toString()).contains("***").doesNotContain("primero", "segundo", "privado");
    }

    private MockHttpServletRequestBuilder solicitud(String cuerpo) {
        return post(RUTA).header("Authorization", "Bearer simulado-local")
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private String recibirSse(MockHttpServletRequestBuilder solicitud) throws Exception {
        return mvc.perform(solicitud.accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/event-stream; charset=UTF-8"))
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static void comprobarSse(String eventos, String... textos) {
        assertThat(eventos).doesNotContain("\r").endsWith("data: [DONE]\n\n");
        String[] bloques = eventos.split("\n\n", -1);
        assertThat(bloques).hasSize(textos.length + 3);
        JsonNode primero = null;
        for (int i = 0; i <= textos.length; i++) {
            assertThat(bloques[i]).startsWith("data: {").endsWith("}").doesNotContain("\n");
            var chunk = JSON.readTree(bloques[i].substring("data: ".length()));
            if (primero == null) {
                primero = chunk;
                assertThat(primero.path("id").asString()).startsWith("chatcmpl-");
                assertThat(primero.path("created").asLong()).isPositive();
            }
            assertThat(chunk.path("id").asString()).isEqualTo(primero.path("id").asString());
            assertThat(chunk.path("created").asLong()).isEqualTo(primero.path("created").asLong());
            assertThat(chunk.path("object").asString()).isEqualTo("chat.completion.chunk");
            assertThat(chunk.path("model").asString()).isEqualTo("wellmart-roc");
            assertThat(chunk.path("choices").size()).isOne();
            var opcion = chunk.at("/choices/0");
            assertThat(opcion.path("index").asInt(-1)).isZero();
            var delta = opcion.path("delta");
            if (i == textos.length) {
                assertThat(delta.isObject() && delta.isEmpty()).isTrue();
                assertThat(opcion.path("finish_reason").asString()).isEqualTo("stop");
            } else {
                assertThat(opcion.path("finish_reason").isNull()).isTrue();
                assertThat(delta.path("content").asString()).isEqualTo(textos[i]);
                if (i == 0) {
                    assertThat(delta.path("role").asString()).isEqualTo("assistant");
                }
            }
        }
    }

    private static RespuestaCopiloto conFrases() {
        return new RespuestaCopiloto(EstadoRespuestaCopiloto.CON_FUENTES, "consulta", TipoBusqueda.HIBRIDA,
                Instant.EPOCH, List.of(FraseRespuesta.dato(" Llegará mañana. ", "pedido:interno")),
                List.of(FraseRespuesta.enlace("  "), FraseRespuesta.enlace("Consulta \"Envíos\".")),
                List.of(FraseRespuesta.enlace("Sujeto a\nexistencias.")), "Omitir", "Omitir", null, null, null);
    }

    private static RespuestaCopiloto sinFrases(EstadoRespuestaCopiloto estado, String mensaje, String fallo) {
        return new RespuestaCopiloto(estado, "consulta", TipoBusqueda.HIBRIDA, Instant.EPOCH,
                List.of(), List.of(), List.of(), mensaje, fallo, null, null, null);
    }
}

package cloud.bigfito.rag.controller.voz;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import cloud.bigfito.rag.service.voz.PropuestasVozService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@WebMvcTest(controllers = ElevenLabsWebhookController.class,
        properties = "wellmart.voz.webhook-secret=entrada-simulada")
@Import({ElevenLabsSeguridadConfig.class, RegistroSesionVoz.class, PropuestasVozService.class})
class ElevenLabsWebhookControllerTests {
    private static final String RUTA = "/api/elevenlabs/webhooks/post-call";

    @TestConfiguration
    static class Tiempo {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private RegistroSesionVoz sesiones;
    @Autowired
    private PropuestasVozService propuestas;
    @MockitoBean
    private MemoriaClienteService memoria;

    @AfterEach
    void nuncaGuardaMemoriaSinAprobacion() {
        verify(memoria, never()).guardarAprobada(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ocultaResumenYTokenEnDiagnosticos() {
        var evento = JsonMapper.builder().build().readValue("""
                {"summary":"dato-privado","session_token":"simulado"}
                """, ElevenLabsWebhookController.Evento.class);
        assertThat(evento.toString()).contains("***").doesNotContain("dato-privado", "simulado");
    }

    @Test
    void sinAutenticacionNoPuedeRevocarLaSesion() throws Exception {
        String token = emitir(10L);
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversation_id\":\"c\",\"session_token\":\"" + token + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("{\"error\":\"unauthorized\"}"));
        assertThat(sesiones.resolver(token)).isPresent();
        verifyNoInteractions(memoria);
    }

    @Test
    void filtraPrivacidadYRegistraSoloUnaPropuestaDelTitularInclusoAnteReintento() throws Exception {
        String token = emitir(10L);
        String evento = """
                {"data":{"conversation_id":"externa","analysis":{"transcript_summary":"  Revisar el pedido.  "},
                "conversation_initiation_client_data":{"dynamic_variables":{"session_token":"%s","customer_id":20}}}}
                """.formatted(token);
        when(memoria.motivoDeRechazoDelResumen(10L, "Revisar el pedido.")).thenReturn(Optional.empty());
        enviar(evento).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROPUESTA_REGISTRADA"))
                .andExpect(jsonPath("$.guardadaEnMemoria").value(false))
                .andExpect(jsonPath("$.propuestaId").isNotEmpty())
                .andExpect(jsonPath("$.resumen").doesNotExist())
                .andExpect(jsonPath("$.session_token").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains(propuestas.consultar("operador", 10L).getFirst().id()));
        assertThat(sesiones.resolver(token)).isEmpty();
        exigirEstado(evento, "SIN_CLIENTE");
        verify(memoria).motivoDeRechazoDelResumen(10L, "Revisar el pedido.");
        var pendientes = propuestas.consultar("operador", 10L);
        assertThat(pendientes).hasSize(1);
        var propuesta = pendientes.getFirst();
        assertThat(propuesta.resumen()).isEqualTo("Revisar el pedido.");
        assertThat(propuesta.toString()).doesNotContain(propuesta.resumen());
        assertThat(propuestas.consultar("otro", 10L)).isEmpty();
        assertThat(propuestas.consultar("operador", 20L)).isEmpty();
        assertThat(propuestas.consumir("otro", 10L, propuesta.id())).isEmpty();
        assertThat(propuestas.consumir("operador", 20L, propuesta.id())).isEmpty();
        assertThat(propuestas.consumir("operador", 10L, propuesta.id())).contains(propuesta);
        assertThat(propuestas.consultar("operador", 10L)).isEmpty();
    }

    @Test
    void descartaResumenRechazadoSinExponerMotivo() throws Exception {
        String token = emitir(11L);
        when(memoria.motivoDeRechazoDelResumen(11L, "Descartar")).thenReturn(Optional.of("motivo privado"));
        exigirEstado("""
                {"conversation_id":"c","analysis":{"transcript_summary":"Descartar"},
                 "dynamic_variables":{"session_token":"%s"}}
                """.formatted(token), "DESCARTADA_PRIVACIDAD");
        verify(memoria).motivoDeRechazoDelResumen(11L, "Descartar");
        assertThat(propuestas.consultar("operador", 11L)).isEmpty();
        assertThat(sesiones.resolver(token)).isEmpty();
    }

    @Test
    void sinValidadorDePrivacidadNoRetieneElResumen() {
        var sinValidador = new PropuestasVozService(null);
        assertThat(sinValidador.proponer("operador", 10L, "Texto")).isEmpty();
        assertThat(sinValidador.consultar("operador", 10L)).isEmpty();
    }

    @Test
    void ignoraClienteExternoSinSesionIdentificada() throws Exception {
        String sinCliente = emitir(null);
        for (String token : new String[]{sinCliente, "invalido", ""}) {
            exigirEstado("""
                    {"conversation_id":"c","summary":"Texto","session_token":"%s","clienteId":10}
                    """.formatted(token), "SIN_CLIENTE");
        }
        assertThat(sesiones.resolver(sinCliente)).isEmpty();
        verifyNoInteractions(memoria);
    }

    @Test
    void aceptaResumenYTokenEnLaRaiz() throws Exception {
        String token = emitir(12L);
        enviar("""
                {"conversation_id":"c","summary":"  Otra consulta  ","session_token":"%s"}
                """.formatted(token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROPUESTA_REGISTRADA"))
                .andExpect(jsonPath("$.guardadaEnMemoria").value(false));
        verify(memoria).motivoDeRechazoDelResumen(12L, "Otra consulta");
        assertThat(sesiones.resolver(token)).isEmpty();
        assertThat(propuestas.consultar("operador", 12L)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"  \"", "{}", "123"})
    void cierraSesionSinResumenUtilizable(String resumen) throws Exception {
        String token = emitir(13L);
        exigirEstado("""
                {"conversation_id":"c","session_token":"%s","summary":%s}
                """.formatted(token, resumen), "SIN_RESUMEN");
        assertThat(sesiones.resolver(token)).isEmpty();
        verifyNoInteractions(memoria);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "{\"conversation_id\":\"  \"}", "{\"data\":{\"conversation_id\":1}}"})
    void exigeIdentificadorDeConversacion(String cuerpo) throws Exception {
        enviar(cuerpo).andExpect(status().isBadRequest())
                .andExpect(content().string("{\"error\":\"payload_invalido\"}"));
        verifyNoInteractions(memoria);
    }

    private String emitir(Long clienteId) {
        return sesiones.emitir("operador", clienteId, "interna", Locale.ENGLISH).sessionToken();
    }

    private ResultActions enviar(String evento) throws Exception {
        return mvc.perform(post(RUTA).header("X-ElevenLabs-Secret", "entrada-simulada")
                .contentType(MediaType.APPLICATION_JSON).content(evento));
    }

    private void exigirEstado(String evento, String estado) throws Exception {
        enviar(evento).andExpect(status().isOk())
                .andExpect(content().json("{\"estado\":\"" + estado + "\",\"guardadaEnMemoria\":false}",
                        org.springframework.test.json.JsonCompareMode.STRICT));
    }
}

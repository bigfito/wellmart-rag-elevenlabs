package cloud.bigfito.rag.controller.voz;

import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.conversacion.VistaFrase;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.voz.AlineadorAudioEvidencia;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.KeytermsClienteService;
import cloud.bigfito.rag.service.voz.VozPipelineService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.session.Session;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(VozPipelineController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SeguridadConfig.class, ElevenLabsSeguridadConfig.class, IdiomaConfig.class,
        OperadorAutenticadoService.class, VozPipelineService.class, KeytermsClienteService.class,
        AlineadorAudioEvidencia.class})
class VozPipelineControllerTests {
    private static final String SCRIBE = "/voz/scribe-token";
    private static final String TTS = "/voz/sintetizar";
    private static final String FLASH = "eleven_flash_v2_5";
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    @TestConfiguration
    static class Zona {
        @Bean
        ZoneId zonaHoraria() {
            return ZONA;
        }
    }

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ElevenLabsProperties voz;
    @MockitoBean
    private ElevenLabsApiClient cliente;
    @MockitoBean
    private CopilotoPedidoRepository pedidos;
    @MockitoBean
    private ClienteService clientes;
    @MockitoBean
    private ConversacionMemoriaService memoria;

    @BeforeEach
    void configurar() {
        when(voz.habilitado()).thenReturn(true);
        when(voz.apiKey()).thenReturn("salida-simulada");
        when(voz.webhookSecret()).thenReturn("entrada-simulada");
        when(voz.scribe()).thenReturn(new ElevenLabsProperties.Scribe("scribe_v3_live", "manual"));
        configurarTts(FLASH, "voz-es", "voz-en", "mp3_44100_128");
    }

    private void configurarTts(String modelo, String es, String en, String formato) {
        when(voz.tts()).thenReturn(new ElevenLabsProperties.Tts(modelo, es, en, formato,
                "dic-es", "ver-es", "dic-en", "ver-en"));
    }

    @ParameterizedTest
    @ValueSource(strings = {SCRIBE, TTS})
    void ambasRutasExigenSesionWebYCsrf(String ruta) throws Exception {
        mvc.perform(post(ruta).with(csrf()).header("X-ElevenLabs-Secret", "entrada-simulada"))
                .andExpect(status().isFound()).andExpect(redirectedUrl("/login"));
        mvc.perform(post(ruta).with(user("operador"))).andExpect(status().isForbidden());
        verifyNoInteractions(cliente, clientes, pedidos, memoria);
    }

    @ParameterizedTest
    @CsvSource({"es,Círculo Aura", "en,Aura Circle"})
    void scribeUsaContextoDeServidorSinDatosDeContacto(String idioma, String termino) throws Exception {
        when(clientes.revalidar(16L)).thenReturn(Optional.of(
                new ClientePerfil(16L, "Ana", "López", "ana@example.com", "+525512345678", 1)));
        when(pedidos.pedidosDeCliente(16L)).thenReturn(
                List.of(new PedidoClienteLista("WM-0016", null, null, null, null, null, null)));
        when(pedidos.lineasPorFolio("WM-0016", 16L)).thenReturn(List.of(
                new LineaPedido("WM-CC-2401", "Café", null, null, null, null, null, null),
                new LineaPedido("Ana", "Av. Reforma 123", null, null, null, null, null, null),
                new LineaPedido("ana@example.com", "López", null, null, null, null, null, null),
                new LineaPedido("5512345678", "+525512345678", null, null, null, null, null, null)));
        when(cliente.crearSingleUseToken("realtime_scribe"))
                .thenReturn(new ElevenLabsApiClient.SingleUseTokenRespuesta("efimero-simulado"));

        var bytes = mvc.perform(autenticada(SCRIBE, idioma).sessionAttr(ClienteController.CLIENTE_SESION, 16L)
                        .content("{\"clienteId\":20,\"languageCode\":\"fr\"}"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.token").value("efimero-simulado"))
                .andExpect(jsonPath("$.languageCode").value(idioma))
                .andExpect(jsonPath("$.modelId").value("scribe_v3_live"))
                .andExpect(jsonPath("$.commitStrategy").value("manual"))
                .andExpect(jsonPath("$.keyterms[0]").value("WM-0016"))
                .andExpect(jsonPath("$.keyterms[1]").value("WM-CC-2401"))
                .andReturn().getResponse().getContentAsByteArray();
        var json = JsonMapper.builder().build().readTree(bytes);
        assertThat(json.propertyNames()).containsExactlyInAnyOrder(
                "token", "languageCode", "modelId", "commitStrategy", "keyterms");
        assertThat(json.path("keyterms").toString()).contains(termino).doesNotContain("Ana", "López", "@",
                "5512345678", "Av. Reforma", "salida-simulada", "entrada-simulada");
        verify(cliente).crearSingleUseToken("realtime_scribe");
    }

    @Test
    void scribeSinClienteUsaSoloCatalogoYRedactaElDiagnostico() throws Exception {
        when(cliente.crearSingleUseToken("realtime_scribe"))
                .thenReturn(new ElevenLabsApiClient.SingleUseTokenRespuesta("efimero-simulado"));
        mvc.perform(autenticada(SCRIBE, "es").content("{\"clienteId\":20}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.keyterms[0]").value("Wellmart"));
        verifyNoInteractions(clientes, pedidos);
        var respuesta = new VozPipelineService.AccesoScribe("efimero-simulado", "es", "scribe_v3_live",
                "manual", List.of("WM-0016"));
        assertThat(respuesta.toString()).contains("***").doesNotContain("efimero-simulado", "WM-0016");
    }

    @ParameterizedTest
    @CsvSource({"es,eleven_flash_v2_5,producto:", "en,eleven_v4_turbo,product:"})
    void sintetizaSoloElTurnoAutorizadoConSuVozYDiccionario(String idioma, String modelo, String prefijo)
            throws Exception {
        configurarTts(modelo, "voz-es", "voz-en", "mp3_44100_128");
        autorizar("propia", 16L, List.of(conFuentes(prefijo), mensaje("Otro turno")));
        simularAudio();
        mvc.perform(autenticada(TTS, idioma).sessionAttr(ClienteController.CLIENTE_SESION, 16L)
                        .content("""
                                {"conversacionId":"propia","turnoIndice":1,"clienteId":20,"texto":"no autorizado"}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"audioBase64":"YQ==","mimeType":"audio/mpeg","locale":"%s","modelo":"%s",
                         "duracionTotalMs":1400,"frases":[
                           {"indice":0,"seccion":"directa","texto":"Uno.","claveCita":"POL-DEVO-001-2",
                            "esProducto":false,"inicioMs":0,"finMs":400},
                           {"indice":1,"seccion":"detalles","texto":"Dos.","claveCita":"producto:WM-CC-2401",
                            "esProducto":true,"inicioMs":500,"finMs":900},
                           {"indice":2,"seccion":"condiciones","texto":"Fin.","claveCita":null,
                            "esProducto":false,"inicioMs":1000,"finMs":1400}]}
                        """.formatted(idioma, modelo), org.springframework.test.json.JsonCompareMode.STRICT));
        verify(cliente).sintetizarConTimestamps(new ElevenLabsApiClient.TtsSolicitud(
                "voz-" + idioma, "Uno. Dos. Fin.", modelo, idioma, "mp3_44100_128",
                "dic-" + idioma, "ver-" + idioma));
    }

    @ParameterizedTest
    @CsvSource({"pcm_16000,audio/pcm", "ulaw_8000,audio/basic", "opus_48000_64,audio/ogg",
            "otro,audio/mpeg"})
    void usaUltimoTurnoLegibleDeSesionYResuelveFormato(String formato, String mime) throws Exception {
        configurarTts(FLASH, "voz-es", "voz-en", formato);
        autorizar("activa", null, List.of(mensaje("Anterior"), mensaje("Último"),
                mensaje("pregunta_cancelada"), mensaje(" ")));
        simularAudio();
        mvc.perform(autenticada(TTS, "es").sessionAttr(ConversacionController.CONVERSACION_SESION, "activa")
                        .sessionAttr(ConversacionController.CONVERSACION_FINALIZADA_SESION, "anterior"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mimeType").value(mime))
                .andExpect(jsonPath("$.frases.length()").value(1))
                .andExpect(jsonPath("$.frases[0].seccion").value("mensaje"))
                .andExpect(jsonPath("$.frases[0].texto").value("Último"))
                .andExpect(jsonPath("$.frases[0].esProducto").value(false));
        verify(cliente).sintetizarConTimestamps(new ElevenLabsApiClient.TtsSolicitud(
                "voz-es", "Último", FLASH, "es", formato, "dic-es", "ver-es"));
    }

    @Test
    void admiteConversacionFinalizadaPropiaSinConversacionActiva() throws Exception {
        autorizar("finalizada", 16L, List.of(mensaje("Consulta finalizada")));
        simularAudio();
        mvc.perform(autenticada(TTS, "es").sessionAttr(ClienteController.CLIENTE_SESION, 16L)
                        .sessionAttr(ConversacionController.CONVERSACION_FINALIZADA_SESION, "finalizada")
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frases[0].texto").value("Consulta finalizada"));
        verify(memoria).obtenerConversacionVigentePropia("finalizada", "operador", 16L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"otro-operador", "otro-cliente", "vencida", "inexistente"})
    void deniegaAntesDeLeerTurnosOSintetizarYDescartaIdentidadDelCuerpo(String id) throws Exception {
        when(memoria.obtenerConversacionVigentePropia(id, "operador", 16L)).thenReturn(Optional.empty());
        mvc.perform(autenticada(TTS, "es").sessionAttr(ClienteController.CLIENTE_SESION, 16L)
                        .sessionAttr(ConversacionController.CONVERSACION_SESION, "propia")
                        .content("""
                                {"conversacionId":"%s","clienteId":20,"operador":"otro","texto":"falso"}
                                """.formatted(id)))
                .andExpect(status().isNotFound())
                .andExpect(content().string("{\"error\":\"conversacion_no_encontrada\"}"));
        verify(memoria).obtenerConversacionVigentePropia(id, "operador", 16L);
        verifyNoMoreInteractions(memoria);
        verifyNoInteractions(cliente);
    }

    @Test
    void noAceptaTextoLibreSinConversacion() throws Exception {
        mvc.perform(autenticada(TTS, "es").content("{\"texto\":\"arbitrario\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("{\"error\":\"turno_no_encontrado\"}"));
        verifyNoInteractions(memoria, cliente);
    }

    @ParameterizedTest
    @CsvSource({"-1,turno_no_encontrado", "0,turno_no_encontrado", "2,turno_sin_texto", "3,turno_no_encontrado"})
    void rechazaIndicesFueraDeRangoYCancelacionesSinSustituirTurno(int indice, String error) throws Exception {
        autorizar("activa", null, List.of(mensaje("Anterior"), mensaje("pregunta_cancelada")));
        mvc.perform(autenticada(TTS, "es").sessionAttr(ConversacionController.CONVERSACION_SESION, "activa")
                        .content("{\"turnoIndice\":" + indice + "}"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("{\"error\":\"" + error + "\"}"));
        verifyNoInteractions(cliente);
    }

    @ParameterizedTest
    @ValueSource(strings = {"deshabilitado", "sinClave", "sinVoz"})
    void requiereCredencialesYVozDelIdiomaActivoAntesDeSintetizar(String caso) throws Exception {
        autorizar("activa", null, List.of(mensaje("Aviso")));
        switch (caso) {
            case "deshabilitado" -> when(voz.habilitado()).thenReturn(false);
            case "sinClave" -> when(voz.apiKey()).thenReturn("  ");
            case "sinVoz" -> configurarTts(FLASH, "voz-es", "", "mp3_44100_128");
        }
        mvc.perform(autenticada(TTS, "en").sessionAttr(ConversacionController.CONVERSACION_SESION, "activa"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("{\"error\":\"voz_no_configurada\"}"));
        verifyNoInteractions(cliente);
    }

    @ParameterizedTest
    @ValueSource(strings = {SCRIBE, TTS})
    void traduceConfiguracionAusenteYFalloRemotoSinDetalles(String ruta) throws Exception {
        var remoto = mock(ElevenLabsApiException.class);
        when(remoto.getMessage()).thenReturn("detalle privado");
        var ausente = new ElevenLabsNoConfiguradoException();
        if (SCRIBE.equals(ruta)) {
            when(cliente.crearSingleUseToken("realtime_scribe")).thenThrow(ausente).thenThrow(remoto);
        } else {
            autorizar("activa", null, List.of(mensaje("Aviso")));
            when(cliente.sintetizarConTimestamps(any())).thenThrow(ausente).thenThrow(remoto);
        }
        mvc.perform(autenticada(ruta, "es").sessionAttr(ConversacionController.CONVERSACION_SESION, "activa"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("{\"error\":\"voz_no_configurada\"}"));
        mvc.perform(autenticada(ruta, "es").sessionAttr(ConversacionController.CONVERSACION_SESION, "activa"))
                .andExpect(status().isBadGateway())
                .andExpect(content().string("{\"error\":\"voz_no_disponible\"}"));
    }

    private static MockHttpServletRequestBuilder autenticada(String ruta, String idioma) {
        return post(ruta).with(user("operador")).with(csrf()).cookie(new Cookie("wellmart_lang", idioma))
                .contentType(MediaType.APPLICATION_JSON);
    }

    private void autorizar(String id, Long clienteId, List<VistaTurno> turnos) {
        var sesion = mock(Session.class);
        when(memoria.obtenerConversacionVigentePropia(id, "operador", clienteId)).thenReturn(Optional.of(sesion));
        when(memoria.listarTurnosDeConversacion(id, ZONA)).thenReturn(turnos);
    }

    private void simularAudio() {
        when(cliente.sintetizarConTimestamps(any())).thenAnswer(invocacion -> {
            var solicitud = invocacion.getArgument(0, ElevenLabsApiClient.TtsSolicitud.class);
            var caracteres = solicitud.texto().codePoints().mapToObj(Character::toString).toList();
            var inicios = IntStream.range(0, caracteres.size()).mapToObj(i -> i / 10.0).toList();
            var fines = IntStream.rangeClosed(1, caracteres.size()).mapToObj(i -> i / 10.0).toList();
            return new ElevenLabsApiClient.TtsConAlineacionRespuesta("YQ==",
                    new ElevenLabsApiClient.Alineacion(caracteres, inicios, fines));
        });
    }

    private static VistaTurno conFuentes(String prefijo) {
        var fuente = new VistaFrase(" Uno. ", true, "POL-DEVO-001-2", "POL-DEVO-001", null, false, null);
        var producto = new VistaFrase("Dos.", false, null, prefijo + "WM-CC-2401", null, true, null);
        var vacia = new VistaFrase("  ", false, null, null, null, false, null);
        var condicion = new VistaFrase("Fin.", false, null, null, null, false, null);
        return new VistaTurno(EstadoRespuestaCopiloto.CON_FUENTES, "Pregunta", null, null, null,
                List.of(fuente, vacia), List.of(producto), List.of(condicion), null, null, "Ignorar",
                List.of(), List.of(), List.of(), List.of());
    }

    private static VistaTurno mensaje(String mensaje) {
        return new VistaTurno(EstadoRespuestaCopiloto.SIN_INFORMACION, "Pregunta", null, null, null,
                List.of(), List.of(), List.of(), mensaje, null, null, List.of(), List.of(), List.of(), List.of());
    }
}

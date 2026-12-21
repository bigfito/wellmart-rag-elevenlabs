package cloud.bigfito.rag.service.voz;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient.TtsSolicitud;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException.Categoria;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ElevenLabsApiClientTests {
    private static final String CLAVE = "salida-simulada";
    private static final String FRAGMENTO = """
            {"audio_base64":"YQ==","alignment":{"characters":["¡","A"],
             "character_start_times_seconds":[0,0.125],"character_end_times_seconds":[0.125,0.25]}}
            """.replace("\n", "");
    private static final TtsSolicitud TTS = new TtsSolicitud(
            "voz-es", "¡A!", "eleven_flash_v2_5", "es", "mp3_44100_128", "dic-es", "v1");

    private final AtomicInteger llamadas = new AtomicInteger();
    private HttpServer servidor;
    private String baseUrl;
    private ElevenLabsApiClient cliente;
    private volatile Peticion recibida;

    private record Peticion(String metodo, String ruta, String clave, String cuerpo) {}

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + servidor.getAddress().getPort();
        cliente = cliente(true, CLAVE, Duration.ofSeconds(3));
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private ElevenLabsApiClient cliente(boolean habilitado, String clave, Duration espera) {
        return new ElevenLabsHttpClient(new ElevenLabsProperties(
                habilitado, clave, "", baseUrl, "", espera, null, null, new ElevenLabsProperties.AgenteConversacional(false)));
    }

    private void responder(int estado, String cuerpo) {
        servidor.createContext("/", intercambio -> {
            try (intercambio) {
                registrar(intercambio);
                if (estado == 302) {
                    intercambio.getResponseHeaders().set("Location", baseUrl + "/desvio");
                }
                byte[] datos = cuerpo.getBytes(UTF_8);
                intercambio.getResponseHeaders().set("Content-Type",
                        cuerpo.contains("\n") ? "application/x-ndjson" : "application/json");
                intercambio.sendResponseHeaders(estado, 0);
                intercambio.getResponseBody().write(datos);
            }
        });
        servidor.start();
    }

    private void registrar(HttpExchange intercambio) throws IOException {
        llamadas.incrementAndGet();
        recibida = new Peticion(intercambio.getRequestMethod(), intercambio.getRequestURI().toString(),
                intercambio.getRequestHeaders().getFirst("xi-api-key"),
                new String(intercambio.getRequestBody().readAllBytes(), UTF_8));
    }

    @Test
    void pideUrlFirmadaConQueryCodificada() {
        responder(200, "{\"signed_url\":\"wss://simulado.invalid/voz\"}");
        var respuesta = cliente.obtenerSignedUrl("agente &1");
        assertThat(recibida).isEqualTo(new Peticion("GET",
                "/v1/convai/conversation/get-signed-url?agent_id=agente%20%261", CLAVE, ""));
        assertThat(respuesta.signedUrl()).isEqualTo("wss://simulado.invalid/voz");
        assertThat(respuesta.toString()).doesNotContain(respuesta.signedUrl());
    }

    @Test
    void creaTokenEfimeroPorPost() {
        responder(200, "{\"token\":\"simulado\"}");
        var respuesta = cliente.crearSingleUseToken("realtime_scribe");
        assertThat(recibida).isEqualTo(new Peticion("POST", "/v1/single-use-token/realtime_scribe", CLAVE, ""));
        assertThat(respuesta.token()).isEqualTo("simulado");
        assertThat(respuesta.toString()).doesNotContain(respuesta.token());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\n", "\r\n", ""})
    void combinaFragmentosConRellenoIndependienteYTiemposRelativos(String separador) {
        String segundo = """
                {"audio_base64":"YmM=","alignment":{"characters":["!"],"character_start_times_seconds":[0],
                "character_end_times_seconds":[0.5]}}
                """.replace("\n", "");
        responder(200, FRAGMENTO + separador + segundo);
        var resultado = cliente.sintetizarConTimestamps(TTS);
        assertThat(recibida.metodo()).isEqualTo("POST");
        assertThat(recibida.ruta()).isEqualTo("/v1/text-to-speech/voz-es/stream/with-timestamps?output_format=mp3_44100_128");
        assertThat(recibida.cuerpo()).doesNotContain("output_format");
        assertThat(recibida.clave()).isEqualTo(CLAVE);
        var json = JsonMapper.builder().build();
        assertThat(json.readTree(recibida.cuerpo())).isEqualTo(json.readTree("""
                {"text":"¡A!","model_id":"eleven_flash_v2_5","language_code":"es",
                 "pronunciation_dictionary_locators":[{"pronunciation_dictionary_id":"dic-es","version_id":"v1"}]}
                """));
        assertThat(resultado.audioBase64()).isEqualTo("YWJj");
        assertThat(resultado.alineacion().caracteres()).containsExactly("¡", "A", "!");
        assertThat(resultado.alineacion().iniciosSegundos()).containsExactly(0.0, 0.125, 0.25);
        assertThat(resultado.alineacion().finesSegundos()).containsExactly(0.125, 0.25, 0.75);
    }

    @Test
    void conservaTiemposAbsolutos() {
        responder(200, FRAGMENTO + "\n" + FRAGMENTO.replace("[0,0.125]", "[0.25,0.5]")
                .replace("[0.125,0.25]", "[0.5,0.75]"));
        var resultado = cliente.sintetizarConTimestamps(TTS);
        assertThat(resultado.alineacion().iniciosSegundos()).containsExactly(0.0, 0.125, 0.25, 0.5);
    }

    @Test
    void aceptaObjetoUnicoYOmitidosSinDiccionarioCompleto() {
        responder(200, FRAGMENTO);
        var solicitud = new TtsSolicitud("voz", "¡A", "eleven_v4_turbo", null, "", "dic", null);
        assertThat(cliente.sintetizarConTimestamps(solicitud).audioBase64()).isEqualTo("YQ==");
        assertThat(recibida.ruta()).isEqualTo("/v1/text-to-speech/voz/stream/with-timestamps");
        assertThat(recibida.cuerpo()).doesNotContain("language_code", "output_format", "pronunciation_dictionary");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"audio_base64\":\"\",\"alignment\":null}",
            "{\"audio_base64\":null,\"alignment\":null}",
            "{\"audio_base64\":\"\",\"alignment\":{\"characters\":[],\"character_start_times_seconds\":[],"
                    + "\"character_end_times_seconds\":[]}}"})
    void cierreVacioConservaAudioYMarcas(String cierre) {
        responder(200, FRAGMENTO + "\n" + cierre);
        var resultado = cliente.sintetizarConTimestamps(TTS);
        assertThat(resultado.audioBase64()).isEqualTo("YQ==");
        assertThat(resultado.alineacion().caracteres()).containsExactly("¡", "A");
        assertThat(resultado.alineacion().iniciosSegundos()).containsExactly(0.0, 0.125);
        assertThat(resultado.alineacion().finesSegundos()).containsExactly(0.125, 0.25);
    }

    @Test
    void conservaAudioFinalAunqueNoTengaMarcasNuevas() {
        responder(200, FRAGMENTO + "\n{\"audio_base64\":\"YmM=\",\"alignment\":null}");
        var resultado = cliente.sintetizarConTimestamps(TTS);
        assertThat(resultado.audioBase64()).isEqualTo("YWJj");
        assertThat(resultado.alineacion().caracteres()).containsExactly("¡", "A");
        assertThat(resultado.alineacion().finesSegundos()).containsExactly(0.125, 0.25);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"audio_base64\":\"\",\"alignment\":null}",
            "{\"audio_base64\":\"YQ==\",\"alignment\":null}"})
    void rechazaFlujosSinAlineacion(String flujo) {
        exigirSintesisInvalida(flujo);
    }

    @Test
    void rechazaFlujoConMarcasPeroSinAudio() {
        exigirSintesisInvalida(FRAGMENTO.replace("YQ==", ""));
    }

    @Test
    void noIgnoraBase64CorruptoNiEnElCierreSinMarcas() {
        exigirSintesisInvalida(FRAGMENTO + "\n{\"audio_base64\":\"!@@\",\"alignment\":null}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[-1,0.125]", "[0,0.01]", "[0,0.3]", "[0,1e999]", "[0]"})
    void rechazaMarcasInvalidasAunqueElCierreNoTengaAudio(String inicios) {
        exigirSintesisInvalida(FRAGMENTO + "\n" + FRAGMENTO.replace("YQ==", "").replace("[0,0.125]", inicios));
    }

    private void exigirSintesisInvalida(String flujo) {
        responder(200, flujo);
        assertThatThrownBy(() -> cliente.sintetizarConTimestamps(TTS))
                .isInstanceOfSatisfying(ElevenLabsApiException.class, error ->
                        assertThat(error.categoria()).isEqualTo(Categoria.RESPUESTA_INVALIDA));
    }

    @Test
    void noConectaCuandoFaltaLaClaveOSeDeshabilitaLaVoz() {
        responder(200, "{}");
        for (var sinVoz : new ElevenLabsApiClient[]{cliente(true, "  ", Duration.ofSeconds(1)),
                cliente(true, "", Duration.ofSeconds(1)), cliente(false, CLAVE, Duration.ofSeconds(1))}) {
            assertThatThrownBy(() -> sinVoz.obtenerSignedUrl("agente"))
                    .isInstanceOf(ElevenLabsNoConfiguradoException.class);
            assertThatThrownBy(() -> sinVoz.crearSingleUseToken("realtime_scribe"))
                    .isInstanceOf(ElevenLabsNoConfiguradoException.class);
            assertThatThrownBy(() -> sinVoz.sintetizarConTimestamps(TTS))
                    .isInstanceOf(ElevenLabsNoConfiguradoException.class);
        }
        assertThat(llamadas).hasValue(0);
    }

    @ParameterizedTest
    @CsvSource({"401,NO_AUTORIZADO", "403,PROHIBIDO", "429,LIMITE_EXCEDIDO", "500,SERVIDOR",
            "503,SERVIDOR", "302,HTTP"})
    void clasificaErroresSinFiltrarCuerpoNiSeguirRedirecciones(int estado, Categoria categoria) {
        responder(estado, "privado " + CLAVE);
        assertThatThrownBy(() -> cliente.obtenerSignedUrl("agente"))
                .isInstanceOfSatisfying(ElevenLabsApiException.class, error -> {
                    assertThat(error.statusCode()).isEqualTo(estado);
                    assertThat(error.categoria()).isEqualTo(categoria);
                    assertThat(error).hasNoCause().hasMessageNotContaining(CLAVE).hasMessageNotContaining("privado");
                });
        assertThat(llamadas).hasValue(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "null", "{privado", "{\"token\":42}", "{\"token\":\"x\"} basura"})
    void rechazaJsonInvalidoOCampoAusente(String cuerpo) {
        responder(200, cuerpo);
        assertThatThrownBy(() -> cliente.crearSingleUseToken("realtime_scribe"))
                .isInstanceOfSatisfying(ElevenLabsApiException.class, error -> {
                    assertThat(error.categoria()).isEqualTo(Categoria.RESPUESTA_INVALIDA);
                    assertThat(error).hasNoCause().hasMessageNotContaining(CLAVE).hasMessageNotContaining("privado");
                });
    }

    @Test
    void descartaTodaLaSintesisSiFallaUnFragmento() {
        responder(200, FRAGMENTO + "\n" + FRAGMENTO.replace("[0,0.125]", "[0]"));
        assertThatThrownBy(() -> cliente.sintetizarConTimestamps(TTS))
                .isInstanceOfSatisfying(ElevenLabsApiException.class, error ->
                        assertThat(error.categoria()).isEqualTo(Categoria.RESPUESTA_INVALIDA));
    }

    @Test
    void agotaElTiempoDeLectura() {
        servidor.createContext("/", intercambio -> {
            try (intercambio) {
                registrar(intercambio);
                Thread.sleep(600);
            } catch (InterruptedException interrumpido) {
                Thread.currentThread().interrupt();
            }
        });
        servidor.start();
        var rapido = cliente(true, CLAVE, Duration.ofMillis(100));
        assertThatThrownBy(() -> rapido.obtenerSignedUrl("agente"))
                .isInstanceOfSatisfying(ElevenLabsApiException.class, error -> {
                    assertThat(error.categoria()).isEqualTo(Categoria.TIEMPO_AGOTADO);
                    assertThat(error).hasNoCause().hasMessageNotContaining(CLAVE);
                });
        assertThat(llamadas).hasValue(1);
    }
}

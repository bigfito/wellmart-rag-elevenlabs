package cloud.bigfito.rag.service.voz;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException.Categoria;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Adaptador HTTP sin reenvío de credenciales a destinos de redirección. */
@Service
final class ElevenLabsHttpClient implements ElevenLabsApiClient {

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private final ElevenLabsProperties voz;
    private final RestClient http;

    ElevenLabsHttpClient(ElevenLabsProperties voz) {
        this.voz = voz;
        var factory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection conexion, String metodo) throws IOException {
                super.prepareConnection(conexion, metodo);
                conexion.setInstanceFollowRedirects(false);
            }
        };
        factory.setConnectTimeout(voz.tiempoMaximo());
        factory.setReadTimeout(voz.tiempoMaximo());
        http = RestClient.builder().baseUrl(voz.baseUrl()).requestFactory(factory).build();
    }

    @Override
    public SignedUrlRespuesta obtenerSignedUrl(String agentId) {
        var solicitud = http.get().uri("/v1/convai/conversation/get-signed-url?agent_id={id}", agentId);
        return ejecutar(solicitud, entrada -> new SignedUrlRespuesta(campo(entrada, "signed_url")));
    }

    @Override
    public SingleUseTokenRespuesta crearSingleUseToken(String tipoToken) {
        var solicitud = http.post().uri("/v1/single-use-token/{tipo}", tipoToken);
        return ejecutar(solicitud, entrada -> new SingleUseTokenRespuesta(campo(entrada, "token")));
    }

    @Override
    public TtsConAlineacionRespuesta sintetizarConTimestamps(TtsSolicitud solicitud) {
        String ruta = "/v1/text-to-speech/{voz}/stream/with-timestamps";
        var peticion = StringUtils.hasText(solicitud.formatoSalida())
                ? http.post().uri(ruta + "?output_format={formato}", solicitud.voiceId(), solicitud.formatoSalida())
                : http.post().uri(ruta, solicitud.voiceId());
        peticion.contentType(MediaType.APPLICATION_JSON).body(cuerpo(solicitud));
        return ejecutar(peticion, LectorTts::leer);
    }

    private static Map<String, Object> cuerpo(TtsSolicitud solicitud) {
        Map<String, Object> json = new TreeMap<>();
        json.put("text", solicitud.texto());
        json.put("model_id", solicitud.modelo());
        if (StringUtils.hasText(solicitud.codigoIdioma())) {
            json.put("language_code", solicitud.codigoIdioma());
        }
        if (StringUtils.hasText(solicitud.pronunciationDictionaryId())
                && StringUtils.hasText(solicitud.pronunciationDictionaryVersion())) {
            json.put("pronunciation_dictionary_locators", List.of(Map.of(
                    "pronunciation_dictionary_id", solicitud.pronunciationDictionaryId(),
                    "version_id", solicitud.pronunciationDictionaryVersion())));
        }
        return json;
    }

    private static String campo(InputStream entrada, String nombre) {
        var valor = JSON.readTree(entrada).path(nombre);
        if (!valor.isString() || valor.stringValue().isBlank()) {
            throw new IllegalArgumentException("Campo de respuesta ausente o inválido");
        }
        return valor.stringValue();
    }

    private <T> T ejecutar(RestClient.RequestHeadersSpec<?> peticion, Function<InputStream, T> lector) {
        if (!voz.habilitado() || !StringUtils.hasText(voz.apiKey())) {
            throw new ElevenLabsNoConfiguradoException();
        }
        // No propagar las causas originales: pueden contener cabeceras, URL o fragmentos del cuerpo.
        try {
            return peticion.header("xi-api-key", voz.apiKey()).exchange((request, response) -> {
                int estado = response.getStatusCode().value();
                if (!response.getStatusCode().is2xxSuccessful()) {
                    throw ElevenLabsApiException.deEstado(estado);
                }
                try {
                    return lector.apply(response.getBody());
                } catch (JacksonException | IllegalArgumentException ex) {
                    throw new ElevenLabsApiException(estado, esTimeout(ex)
                            ? Categoria.TIEMPO_AGOTADO : Categoria.RESPUESTA_INVALIDA);
                }
            });
        } catch (RestClientException | IllegalArgumentException ex) {
            throw new ElevenLabsApiException(0, esTimeout(ex) ? Categoria.TIEMPO_AGOTADO : Categoria.RED);
        }
    }

    private static boolean esTimeout(Throwable error) {
        return NestedExceptionUtils.getMostSpecificCause(error) instanceof SocketTimeoutException;
    }
}

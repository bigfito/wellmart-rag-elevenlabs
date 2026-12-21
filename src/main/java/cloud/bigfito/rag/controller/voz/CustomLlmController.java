package cloud.bigfito.rag.controller.voz;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.voz.IdiomaVoz;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/** Adapta el turno verificado del copiloto a Chat Completions para ElevenAgents. */
@RestController
public class CustomLlmController {
    private static final Logger LOG = LoggerFactory.getLogger(CustomLlmController.class);
    private static final JsonMapper JSON_SSE = JsonMapper.builder().build();

    private final CopilotoService copiloto;
    private final RegistroSesionVoz sesiones;

    public CustomLlmController(CopilotoService copiloto, RegistroSesionVoz sesiones) {
        this.copiloto = copiloto;
        this.sesiones = sesiones;
    }

    /** Solo el registro del servidor puede aportar el cliente y la conversación del turno. */
    @PostMapping("/api/elevenlabs/v1/chat/completions")
    public @Nullable ResponseEntity<?> completar(
            @RequestBody(required = false) @Nullable Solicitud solicitud,
            @RequestHeader(name = "X-Wellmart-Session-Token", required = false) @Nullable String token,
            @RequestHeader(name = "X-Wellmart-Locale", required = false) @Nullable String idioma,
            HttpServletResponse salida) throws IOException {
        String consulta = solicitud == null ? "" : solicitud.ultimaConsulta();
        if (consulta.isBlank()) {
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(Map.of(
                    "error", Map.of("message", "user_message_required", "type", "invalid_request_error")));
        }

        var sesion = sesiones.resolver(solicitud.dato("session_token", token));
        String localeTurno = solicitud.dato("locale", idioma);
        Locale locale = localeTurno == null
                ? sesion.map(SesionVozActiva::locale).orElse(Locale.forLanguageTag("es"))
                : IdiomaVoz.normalizar(localeTurno);
        var respuesta = copiloto.responder(consulta, TipoBusqueda.HIBRIDA,
                sesion.map(SesionVozActiva::clienteId).orElse(null),
                sesion.map(SesionVozActiva::conversacionId).orElse(null), locale);
        List<String> frases = frasesVerificadas(respuesta, locale);
        var turno = new Turno("chatcmpl-" + UUID.randomUUID(), Instant.now().getEpochSecond(),
                solicitud.model() == null || solicitud.model().isBlank() ? "wellmart-roc" : solicitud.model());
        LOG.debug("Turno de voz verificado, estado={}, idioma={}, segmentos={}", respuesta.estado(), locale, frases.size());

        if (Boolean.FALSE.equals(solicitud.stream())) {
            var mensaje = Map.of("role", "assistant", "content", String.join(" ", frases));
            var opcion = Map.of("index", 0, "message", mensaje, "finish_reason", "stop");
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                    .body(turno.respuesta("chat.completion", opcion));
        }
        emitir(salida, turno, frases);
        return null;
    }

    private static List<String> frasesVerificadas(RespuestaCopiloto respuesta, Locale locale) {
        var frases = Stream.of(respuesta.respuestaDirecta(), respuesta.detalles(), respuesta.condiciones())
                .flatMap(List::stream)
                .map(FraseRespuesta::texto)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(texto -> !texto.isEmpty())
                .toList();
        if (!frases.isEmpty()) {
            return frases;
        }
        String aviso = switch (respuesta.estado()) {
            case SIN_INFORMACION -> respuesta.mensaje();
            case FALLO_MODELO -> respuesta.avisoFalloModelo();
            case CON_FUENTES -> null;
        };
        return List.of(aviso != null && !aviso.isBlank() ? aviso.strip()
                : Mensajes.conIdioma(locale, () -> Mensajes.texto("aviso.sinInformacion")));
    }

    private static void emitir(HttpServletResponse salida, Turno turno, List<String> frases) throws IOException {
        salida.setContentType("text/event-stream; charset=UTF-8");
        salida.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        salida.setHeader("X-Accel-Buffering", "no");
        var flujo = salida.getOutputStream();
        for (int i = 0; i < frases.size(); i++) {
            var delta = i == 0 ? Map.of("role", "assistant", "content", frases.get(i))
                    : Map.of("content", " " + frases.get(i));
            turno.emitirChunk(flujo, new Opcion(0, delta, null));
        }
        turno.emitirChunk(flujo, new Opcion(0, Map.of(), "stop"));
        flujo.write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
        flujo.flush();
    }

    private record Opcion(int index, Map<String, String> delta, @JsonProperty("finish_reason") @Nullable String fin) {}

    private record Turno(String id, long created, String model) {
        Map<String, Object> respuesta(String objeto, Object opcion) {
            return Map.of("id", id, "created", created, "model", model, "object", objeto, "choices", List.of(opcion));
        }

        void emitirChunk(OutputStream flujo, Opcion opcion) throws IOException {
            String json = JSON_SSE.writeValueAsString(respuesta("chat.completion.chunk", opcion));
            flujo.write(("data: " + json + "\n\n").getBytes(StandardCharsets.UTF_8));
            flujo.flush();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Solicitud(String model, Boolean stream, List<MensajeOpenAi> messages,
                     @JsonProperty("elevenlabs_extra_body") Map<String, Object> elevenlabs,
                     @JsonProperty("extra_body") Map<String, Object> extra) {
        String ultimaConsulta() {
            if (messages == null) {
                return "";
            }
            return messages.reversed().stream().filter(Objects::nonNull)
                    .filter(m -> "user".equals(m.role())).map(MensajeOpenAi::texto)
                    .filter(texto -> !texto.isBlank()).findFirst().orElse("");
        }

        @Nullable String dato(String clave, @Nullable String cabecera) {
            return Stream.of(elevenlabs, extra).filter(Objects::nonNull)
                    .map(datos -> datos.get(clave)).filter(String.class::isInstance).map(String.class::cast)
                    .filter(valor -> !valor.isBlank()).findFirst().orElse(cabecera);
        }

        @Override
        public String toString() {
            return "Solicitud[messages=***, elevenlabs_extra_body=***, extra_body=***]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MensajeOpenAi(String role, Object content) {
        String texto() {
            if (content instanceof String texto) {
                return texto.strip();
            }
            if (!(content instanceof List<?> partes)) {
                return "";
            }
            return partes.stream()
                    .filter(parte -> parte instanceof Map<?, ?> mapa && "text".equals(mapa.get("type")))
                    .map(parte -> ((Map<?, ?>) parte).get("text"))
                    .filter(String.class::isInstance).map(String.class::cast).map(String::strip)
                    .filter(texto -> !texto.isEmpty()).collect(Collectors.joining(" "));
        }
    }
}

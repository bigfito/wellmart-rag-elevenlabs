package cloud.bigfito.rag.controller.voz;

import java.util.Map;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.VozPipelineService;
import jakarta.servlet.http.HttpSession;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Operaciones de voz del operador, protegidas por la sesión web y CSRF. */
@RestController
@RequestMapping(path = "/voz", produces = MediaType.APPLICATION_JSON_VALUE)
public class VozPipelineController {
    private final OperadorAutenticadoService operadores;
    private final VozPipelineService voz;

    public VozPipelineController(OperadorAutenticadoService operadores, VozPipelineService voz) {
        this.operadores = operadores;
        this.voz = voz;
    }

    @PostMapping("/scribe-token")
    public ResponseEntity<?> scribe(HttpSession session) {
        if (operadores.obtenerUsernameActual().isEmpty()) {
            return error(401, "unauthorized");
        }
        return ResponseEntity.ok(voz.scribe(clienteId(session)));
    }

    record SolicitudLectura(@Nullable String conversacionId, @Nullable Integer turnoIndice) {}

    @PostMapping("/sintetizar")
    public ResponseEntity<?> sintetizar(HttpSession session, @RequestBody(required = false) @Nullable SolicitudLectura solicitud) {
        var operador = operadores.obtenerUsernameActual();
        if (operador.isEmpty()) {
            return error(401, "unauthorized");
        }
        String id = solicitud == null ? null : solicitud.conversacionId();
        if (id == null) {
            id = conversacionDeSesion(session);
        }
        return ResponseEntity.ok(voz.sintetizar(operador.get(), clienteId(session), id,
                solicitud == null ? null : solicitud.turnoIndice()));
    }

    private static @Nullable Long clienteId(HttpSession session) {
        return session.getAttribute(ClienteController.CLIENTE_SESION) instanceof Long id ? id : null;
    }

    private static @Nullable String conversacionDeSesion(HttpSession session) {
        if (session.getAttribute(ConversacionController.CONVERSACION_SESION) instanceof String activa
                && StringUtils.hasText(activa)) {
            return activa;
        }
        return session.getAttribute(ConversacionController.CONVERSACION_FINALIZADA_SESION)
                instanceof String finalizada ? finalizada : null;
    }

    @ExceptionHandler(VozPipelineService.LecturaNoDisponible.class)
    ResponseEntity<?> lecturaNoDisponible(VozPipelineService.LecturaNoDisponible ex) {
        return error(404, ex.getMessage());
    }

    @ExceptionHandler(ElevenLabsNoConfiguradoException.class)
    ResponseEntity<?> sinConfiguracion() {
        return error(503, "voz_no_configurada");
    }

    @ExceptionHandler(ElevenLabsApiException.class)
    ResponseEntity<?> falloRemoto() {
        return error(502, "voz_no_disponible");
    }

    private static ResponseEntity<?> error(int estado, String codigo) {
        return ResponseEntity.status(estado).body(Map.of("error", codigo));
    }
}

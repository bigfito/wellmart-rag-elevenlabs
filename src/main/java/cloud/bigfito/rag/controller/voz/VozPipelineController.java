package cloud.bigfito.rag.controller.voz;

import java.util.Map;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.voz.ElevenLabsApiException;
import cloud.bigfito.rag.service.voz.ElevenLabsNoConfiguradoException;
import cloud.bigfito.rag.service.voz.VozPipelineService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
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
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public VozPipelineController(OperadorAutenticadoService operadores, VozPipelineService voz) {
        this.operadores = operadores;
        this.voz = voz;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @PostMapping("/scribe-token")
    public ResponseEntity<?> scribe(HttpSession session) {
        if (operadores.obtenerUsernameActual().isEmpty()) {
            auditarFallo(EventoAuditoria.VOZ_SCRIBE_TOKEN, ResultadoAuditoria.RECHAZADO, "unauthorized");
            return error(401, "unauthorized");
        }
        var acceso = voz.scribe(clienteId(session));
        auditoria.registrar(EventoAuditoria.VOZ_SCRIBE_TOKEN, ResultadoAuditoria.OK, Map.of(
                "idioma", acceso.languageCode(), "modelo", acceso.modelId(), "cantidad", acceso.keyterms().size()));
        return ResponseEntity.ok(acceso);
    }

    record SolicitudLectura(@Nullable String conversacionId, @Nullable Integer turnoIndice) {}

    @PostMapping("/sintetizar")
    public ResponseEntity<?> sintetizar(HttpSession session, @RequestBody(required = false) @Nullable SolicitudLectura solicitud) {
        var operador = operadores.obtenerUsernameActual();
        if (operador.isEmpty()) {
            auditarFallo(EventoAuditoria.VOZ_TTS_SINTETIZADO, ResultadoAuditoria.RECHAZADO, "unauthorized");
            return error(401, "unauthorized");
        }
        String id = solicitud == null ? null : solicitud.conversacionId();
        if (id == null) {
            id = conversacionDeSesion(session);
        }
        var sintesis = voz.sintetizar(operador.get(), clienteId(session), id,
                solicitud == null ? null : solicitud.turnoIndice());
        Map<String, Object> atributos = new java.util.LinkedHashMap<>();
        atributos.put("idioma", sintesis.locale());
        atributos.put("modelo", sintesis.modelo());
        atributos.put("turnoIndice", solicitud == null ? null : solicitud.turnoIndice());
        atributos.put("duracionMs", sintesis.duracionTotalMs());
        atributos.put("frases", sintesis.frases().size());
        auditoria.registrar(EventoAuditoria.VOZ_TTS_SINTETIZADO, ResultadoAuditoria.OK, atributos);
        return ResponseEntity.ok(sintesis);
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
        auditarFallo(EventoAuditoria.VOZ_TTS_SINTETIZADO, ResultadoAuditoria.RECHAZADO, ex.getMessage());
        return error(404, ex.getMessage());
    }

    @ExceptionHandler(ElevenLabsNoConfiguradoException.class)
    ResponseEntity<?> sinConfiguracion(HttpServletRequest solicitud) {
        auditarFallo(eventoDeRuta(solicitud), ResultadoAuditoria.ERROR, "voz_no_configurada");
        return error(503, "voz_no_configurada");
    }

    @ExceptionHandler(ElevenLabsApiException.class)
    ResponseEntity<?> falloRemoto(HttpServletRequest solicitud) {
        auditarFallo(eventoDeRuta(solicitud), ResultadoAuditoria.ERROR, "voz_no_disponible");
        return error(502, "voz_no_disponible");
    }

    private static EventoAuditoria eventoDeRuta(HttpServletRequest solicitud) {
        return solicitud.getRequestURI().endsWith("/sintetizar")
                ? EventoAuditoria.VOZ_TTS_SINTETIZADO
                : EventoAuditoria.VOZ_SCRIBE_TOKEN;
    }

    private void auditarFallo(EventoAuditoria evento, ResultadoAuditoria resultado, String motivo) {
        auditoria.registrar(evento, resultado, Map.of("motivo", motivo));
    }

    private static ResponseEntity<?> error(int estado, String codigo) {
        return ResponseEntity.status(estado).body(Map.of("error", codigo));
    }
}

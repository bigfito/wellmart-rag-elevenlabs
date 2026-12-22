package cloud.bigfito.rag.controller.voz;

import java.util.Map;

import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.voz.PropuestasVozService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import com.fasterxml.jackson.annotation.JsonCreator;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Cierra la sesión una sola vez y somete el resumen a revisión. */
@RestController
public class ElevenLabsWebhookController {
    private final RegistroSesionVoz sesiones;
    private final PropuestasVozService propuestas;
    private AuditoriaOperativaService auditoria = new AuditoriaOperativaService();

    public ElevenLabsWebhookController(RegistroSesionVoz sesiones, PropuestasVozService propuestas) {
        this.sesiones = sesiones;
        this.propuestas = propuestas;
    }

    /** Mantiene los constructores existentes y las pruebas de rebanada sin un bean de auditoría. */
    @Autowired
    void configurarAuditoria(ObjectProvider<AuditoriaOperativaService> proveedor) {
        auditoria = proveedor.getIfAvailable(AuditoriaOperativaService::new);
    }

    @PostMapping("/api/elevenlabs/webhooks/post-call")
    public ResponseEntity<?> postCall(@RequestBody(required = false) @Nullable Evento evento) {
        try {
            if (evento == null || evento.texto("/data/conversation_id", "/conversation_id") == null) {
                auditar(ResultadoAuditoria.RECHAZADO, "PAYLOAD_INVALIDO");
                return ResponseEntity.badRequest().body(Map.of("error", "payload_invalido"));
            }

            String token = evento.texto("/data/conversation_initiation_client_data/dynamic_variables/session_token",
                    "/dynamic_variables/session_token", "/session_token");
            var sesion = sesiones.consumir(token).orElse(null);
            if (sesion == null || sesion.clienteId() == null) {
                return estado("SIN_CLIENTE");
            }
            String resumen = evento.texto("/data/analysis/transcript_summary", "/analysis/transcript_summary", "/summary");
            if (resumen == null) {
                return estado("SIN_RESUMEN");
            }
            var propuesta = propuestas.proponer(sesion.operador(), sesion.clienteId(), resumen);
            if (propuesta.isEmpty()) {
                return estado("DESCARTADA_PRIVACIDAD");
            }
            auditar(ResultadoAuditoria.OK, "PROPUESTA_REGISTRADA");
            return ResponseEntity.ok(Map.of("estado", "PROPUESTA_REGISTRADA", "guardadaEnMemoria", false,
                    "propuestaId", propuesta.get().id()));
        } catch (RuntimeException ex) {
            auditar(ResultadoAuditoria.ERROR, "ERROR");
            return ResponseEntity.status(503).body(Map.of("estado", "ERROR", "guardadaEnMemoria", false));
        }
    }

    private ResponseEntity<?> estado(String estado) {
        auditar(ResultadoAuditoria.RECHAZADO, estado);
        return ResponseEntity.ok(Map.of("estado", estado, "guardadaEnMemoria", false));
    }

    private void auditar(ResultadoAuditoria resultado, String estado) {
        auditoria.registrar(EventoAuditoria.VOZ_WEBHOOK_PROCESADO, resultado,
                Map.of("estado", estado, "guardadaEnMemoria", false));
    }

    record Evento(JsonNode cuerpo) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        Evento {}

        @Nullable String texto(String... rutas) {
            for (String ruta : rutas) {
                JsonNode valor = cuerpo.at(ruta);
                if (valor.isString() && !valor.stringValue().isBlank()) {
                    return valor.stringValue();
                }
            }
            return null;
        }

        @Override
        public String toString() {
            return "Evento[cuerpo=***]";
        }
    }
}

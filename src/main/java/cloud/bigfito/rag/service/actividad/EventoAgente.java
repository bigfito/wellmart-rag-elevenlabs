package cloud.bigfito.rag.service.actividad;

import java.time.Instant;

import cloud.bigfito.rag.model.Mensajes;

/** Evento en vivo. Sin consulta, folio, texto de respuesta ni datos de herramientas. */
public record EventoAgente(
        String eventId,
        String executionId,
        String conversationId,
        String eventType,
        String activityId,
        String activityType,
        String status,
        String message,
        Instant timestamp
) {
    public String json() {
        StringBuilder json = new StringBuilder(256);
        json.append('{');
        campo(json, "eventId", eventId, true);
        campo(json, "executionId", executionId, true);
        campo(json, "conversationId", conversationId, true);
        campo(json, "eventType", eventType, true);
        if (activityId != null) {
            campo(json, "activityId", activityId, true);
            campo(json, "activityType", activityType, true);
            campo(json, "status", status, true);
        }
        if (message != null) {
            String fase = "PENDING".equals(status) ? "RUNNING" : status;
            String clave = "AGENT_FAILED".equals(eventType) ? "evento.errorTurno"
                    : "CANCELLED".equals(fase) ? "evento.CANCELLED" : "evento." + activityType + "." + fase;
            String visible = Mensajes.fuente().getMessage(clave, null, message, Mensajes.idioma());
            campo(json, "message", visible, true);
        }
        campo(json, "timestamp", timestamp.toString(), false);
        json.append('}');
        return json.toString();
    }

    private static void campo(StringBuilder json, String nombre, String valor, boolean coma) {
        json.append('"').append(nombre).append("\":\"").append(escapar(valor)).append('"');
        if (coma) {
            json.append(',');
        }
    }

    private static String escapar(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

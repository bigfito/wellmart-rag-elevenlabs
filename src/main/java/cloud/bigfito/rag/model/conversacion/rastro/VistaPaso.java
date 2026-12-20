package cloud.bigfito.rag.model.conversacion.rastro;

import java.time.Instant;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Un paso observable del turno. El detalle ya sale ofuscado.
 *
 * @param paso    nombre del paso, por ejemplo {@code knowledge_search}
 * @param hora    instante del paso
 * @param estado  ok, empty o error
 * @param detalle texto para el operador, sin datos personales completos
 */
public record VistaPaso(String paso, Instant hora, EstadoPaso estado, String detalle) {

    public VistaPaso {
        detalle = OfuscadorRastro.limpiar(detalle);
        if (detalle != null) {
            // Los eventos históricos guardan el detalle, no la clave de interfaz.
            for (String clave : new String[]{"rastro.rechazo", "rastro.verificadas", "rastro.errorMemoria",
                    "rastro.sinCoincidencia", "rastro.sinMemoria", "rastro.model_error", "rastro.refusal",
                    "rastro.truncated", "rastro.timeout"}) {
                if (Mensajes.es(clave).equals(detalle)) {
                    detalle = Mensajes.texto(clave);
                    break;
                }
            }
        }
        if ("order_tool".equals(paso) && detalle != null) {
            detalle = detalle
                    .replace(Mensajes.es("rastro.herramientas"), Mensajes.texto("rastro.herramientas"))
                    .replace("pedidos_cliente", Mensajes.texto("paso.pedidos"))
                    .replace("detalle_pedido", Mensajes.texto("paso.detalle"))
                    .replace("precio_producto", Mensajes.texto("paso.precio"))
                    .replace("catalogo_productos", Mensajes.texto("paso.catalogo"));
        }
    }

    /**
     * Nombre que ve el operador. Un paso desconocido se deja tal cual.
     */
    public String nombreVisible() {
        if (paso == null || paso.isBlank()) {
            return "";
        }
        return switch (paso) {
            case "short_term_memory" -> Mensajes.texto("paso.corto");
            case "long_term_memory" -> Mensajes.texto("paso.largo");
            case "knowledge_search" -> Mensajes.texto("paso.buscar");
            case "order_tool" -> Mensajes.texto("paso.pedido");
            case "validity_check" -> Mensajes.texto("paso.vigencia");
            case "answer" -> Mensajes.texto("faq.respuesta");
            default -> paso;
        };
    }

    /** Falso cuando el paso no está en el catálogo y debe verse con estilo neutro. */
    public boolean nombreConocido() {
        return switch (paso) {
            case "short_term_memory", "long_term_memory", "knowledge_search",
                    "order_tool", "validity_check", "answer" -> true;
            case null, default -> false;
        };
    }
}

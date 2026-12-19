package cloud.bigfito.rag.model.conversacion.rastro;

import java.time.Instant;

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
        if ("order_tool".equals(paso) && detalle != null) {
            detalle = detalle
                    .replace("pedidos_cliente", "pedidos del cliente")
                    .replace("detalle_pedido", "detalle del pedido")
                    .replace("precio_producto", "precio del producto")
                    .replace("catalogo_productos", "catálogo de productos");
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
            case "short_term_memory" -> "Memoria de corto plazo";
            case "long_term_memory" -> "Memoria de largo plazo";
            case "knowledge_search" -> "Búsqueda de conocimiento";
            case "order_tool" -> "Consulta de pedido";
            case "validity_check" -> "Comprobación de vigencia";
            case "answer" -> "Respuesta";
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

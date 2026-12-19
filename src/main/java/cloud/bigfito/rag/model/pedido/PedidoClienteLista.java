package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Pedido resumido para la lista que una herramienta devuelve al modelo. */
public record PedidoClienteLista(
        String numeroOrden,
        String estado,
        String canal,
        String tipoEntrega,
        OffsetDateTime fechaOrden,
        String moneda,
        BigDecimal total
) {
}

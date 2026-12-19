package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Devolución de una línea de pedido. */
public record DevolucionPedido(
        Long devolucionId,
        String numeroOrden,
        String sku,
        String producto,
        Integer cantidad,
        String motivo,
        String estado,
        BigDecimal montoReembolsado,
        OffsetDateTime fechaSolicitud,
        OffsetDateTime fechaResolucion
) {
}

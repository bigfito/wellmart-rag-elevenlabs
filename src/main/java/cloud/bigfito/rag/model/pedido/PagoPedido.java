package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Cobro de un pedido, sin datos de tarjeta. */
public record PagoPedido(
        String formaPago,
        String estado,
        BigDecimal monto,
        String referencia,
        OffsetDateTime pagadoEn
) {
}

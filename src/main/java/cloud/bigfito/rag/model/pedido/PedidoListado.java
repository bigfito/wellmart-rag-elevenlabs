package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Fila de la lista de pedidos de un cliente. */
public record PedidoListado(
        String numeroOrden,
        String estado,
        String canal,
        String tipoEntrega,
        OffsetDateTime fechaOrden,
        String moneda,
        BigDecimal total,
        Long unidadesDevueltas,
        Long unidadesEnDevolucion
) {
}

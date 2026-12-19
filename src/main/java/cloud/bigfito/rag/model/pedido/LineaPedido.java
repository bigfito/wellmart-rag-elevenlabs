package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;

/** Línea de producto dentro de un pedido. */
public record LineaPedido(
        String sku,
        String nombre,
        String linea,
        String tamano,
        Integer cantidad,
        BigDecimal precioUnitario,
        BigDecimal descuento,
        BigDecimal importe
) {
}

package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;

/** Producto del catálogo de un país. */
public record ProductoCatalogo(
        String sku,
        String nombre,
        String linea,
        String tamano,
        Integer pesoGramos,
        String categoria,
        String moneda,
        BigDecimal precioLista
) {
}

package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;

/** Precio de lista vigente de un producto en un país. */
public record ProductoPrecio(
        String sku,
        String nombre,
        String linea,
        String tamano,
        Integer pesoGramos,
        String categoria,
        String pais,
        String moneda,
        BigDecimal precioLista
) {
}

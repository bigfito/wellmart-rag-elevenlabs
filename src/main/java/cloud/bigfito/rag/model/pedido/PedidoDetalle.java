package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Detalle de un pedido que una herramienta puede devolver al modelo, sin contacto. */
public record PedidoDetalle(
        String numeroOrden,
        Long clienteId,
        String estado,
        String canal,
        String pais,
        String moneda,
        String tipoEntrega,
        OffsetDateTime fechaOrden,
        String tiendaCodigo,
        String tiendaNombre,
        String tiendaCiudad,
        BigDecimal subtotal,
        BigDecimal descuento,
        BigDecimal costoEnvio,
        BigDecimal total,
        String codigoPromocion,
        String pagos,
        String paqueteria,
        String numeroGuia,
        LocalDate fechaEnvio,
        LocalDate fechaEntregaEstimada,
        LocalDate fechaEntrega,
        Long unidadesDevueltas,
        Long unidadesEnDevolucion,
        BigDecimal montoReembolsado
) {
}

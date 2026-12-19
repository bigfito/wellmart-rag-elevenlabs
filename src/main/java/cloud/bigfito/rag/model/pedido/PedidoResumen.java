package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Resumen completo de un pedido para la pantalla. */
public record PedidoResumen(
        String numeroOrden,
        String estado,
        String canal,
        String pais,
        String moneda,
        String tipoEntrega,
        OffsetDateTime fechaOrden,
        Long clienteId,
        String nombre,
        String apellido,
        String correo,
        String telefono,
        String tiendaCodigo,
        String tiendaNombre,
        String tiendaCiudad,
        String envioLinea1,
        String envioLinea2,
        String envioCiudad,
        String envioRegion,
        String envioCodigoPostal,
        String envioPais,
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

    public String nombreCliente() {
        return (nombre + " " + apellido).trim();
    }
}

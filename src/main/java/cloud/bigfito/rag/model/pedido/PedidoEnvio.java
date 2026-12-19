package cloud.bigfito.rag.model.pedido;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Datos logísticos de un pedido que una herramienta puede devolver al modelo. */
public record PedidoEnvio(
        String numeroOrden,
        String estado,
        String tipoEntrega,
        String paqueteria,
        String numeroGuia,
        OffsetDateTime fechaOrden,
        LocalDate fechaEnvio,
        LocalDate fechaEntregaEstimada,
        LocalDate fechaEntrega,
        BigDecimal costoEnvio,
        String tiendaNombre,
        String tiendaCiudad
) {
}

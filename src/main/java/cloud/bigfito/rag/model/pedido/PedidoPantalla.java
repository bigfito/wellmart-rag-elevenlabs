package cloud.bigfito.rag.model.pedido;

import java.util.List;

/** Agregado de solo lectura para la pantalla de detalle de un pedido. */
public record PedidoPantalla(
        PedidoResumen resumen,
        List<LineaPedido> lineas,
        List<PagoPedido> pagos,
        PedidoEnvio envio,
        List<DevolucionPedido> devoluciones
) {

    public PedidoPantalla {
        lineas = List.copyOf(lineas);
        pagos = List.copyOf(pagos);
        devoluciones = List.copyOf(devoluciones);
    }
}

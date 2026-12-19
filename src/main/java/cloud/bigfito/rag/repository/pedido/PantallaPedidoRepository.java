package cloud.bigfito.rag.repository.pedido;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.DevolucionPedido;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PagoPedido;
import cloud.bigfito.rag.model.pedido.PedidoEnvio;
import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.repository.jdbc.CronometroJdbc;
import cloud.bigfito.rag.repository.jdbc.MapeoJdbc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consultas pan_* y cop_* necesarias para listas y resúmenes en pantalla. */
@Repository
public class PantallaPedidoRepository {

    private static final Logger log = LoggerFactory.getLogger(PantallaPedidoRepository.class);

    private static final String LISTA = """
            SELECT numero_orden, estado, canal, tipo_entrega, fecha_orden, moneda, total,
                   unidades_devueltas, unidades_en_devolucion
              FROM retail.v_orden_resumen
             WHERE cliente_id = :clienteId
             ORDER BY fecha_orden DESC
            """;

    private static final String RESUMEN = """
            SELECT numero_orden, estado, canal, pais, moneda, tipo_entrega, fecha_orden,
                   cliente_id, nombre, apellido, correo, telefono,
                   tienda_codigo, tienda_nombre, tienda_ciudad,
                   envio_linea1, envio_linea2, envio_ciudad, envio_region, envio_codigo_postal, envio_pais,
                   subtotal, descuento, costo_envio, total, codigo_promocion, pagos,
                   paqueteria, numero_guia, fecha_envio, fecha_entrega_estimada, fecha_entrega,
                   unidades_devueltas, unidades_en_devolucion, monto_reembolsado
              FROM retail.v_orden_resumen
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
            """;

    private static final String ENVIO = """
            SELECT numero_orden, estado, tipo_entrega, paqueteria, numero_guia,
                   fecha_orden, fecha_envio, fecha_entrega_estimada, fecha_entrega, costo_envio,
                   tienda_nombre, tienda_ciudad
              FROM retail.v_orden_resumen
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
            """;

    private static final String LINEAS = """
            SELECT sku, nombre, linea, tamano, cantidad, precio_unitario, descuento, importe
              FROM retail.v_detalle_orden
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
             ORDER BY detalle_orden_id
            """;

    private static final String PAGOS = """
            SELECT forma_pago, estado, monto, referencia, pagado_en
              FROM retail.v_pago
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
             ORDER BY pago_id
            """;

    private static final String DEVOLUCIONES = """
            SELECT devolucion_id, numero_orden, sku, producto, cantidad, motivo, estado,
                   monto_reembolsado, fecha_solicitud, fecha_resolucion
              FROM retail.v_devolucion
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
             ORDER BY fecha_solicitud
            """;

    private final JdbcClient jdbcClient;

    public PantallaPedidoRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<PedidoListado> listarDeCliente(long clienteId) {
        return CronometroJdbc.medir(log, "pan_pedidos_de_cliente", () -> jdbcClient.sql(LISTA)
                .param("clienteId", clienteId).query(MapeoJdbc.PEDIDO_LISTADO).list());
    }

    public Optional<PedidoResumen> resumenDeCliente(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "pan_resumen_de_pedido", () -> jdbcClient.sql(RESUMEN)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.PEDIDO_RESUMEN).optional());
    }

    public Optional<PedidoEnvio> envioDeCliente(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_envio", () -> jdbcClient.sql(ENVIO)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.PEDIDO_ENVIO).optional());
    }

    public List<LineaPedido> lineasDeCliente(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_lineas", () -> jdbcClient.sql(LINEAS)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.LINEA_PEDIDO).list());
    }

    public List<PagoPedido> pagosDeCliente(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_pagos", () -> jdbcClient.sql(PAGOS)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.PAGO_PEDIDO).list());
    }

    public List<DevolucionPedido> devolucionesDeCliente(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_devolucion", () -> jdbcClient.sql(DEVOLUCIONES)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.DEVOLUCION_PEDIDO).list());
    }
}

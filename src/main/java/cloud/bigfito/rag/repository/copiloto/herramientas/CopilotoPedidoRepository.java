package cloud.bigfito.rag.repository.copiloto.herramientas;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.pedido.DevolucionPedido;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PagoPedido;
import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.model.pedido.PedidoEnvio;
import cloud.bigfito.rag.model.pedido.ProductoCatalogo;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import cloud.bigfito.rag.repository.jdbc.ColumnasIdioma;
import cloud.bigfito.rag.repository.jdbc.CronometroJdbc;
import cloud.bigfito.rag.repository.jdbc.MapeoJdbc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consultas cop_* permitidas para las herramientas del modelo, sin datos de contacto. */
@Repository
public class CopilotoPedidoRepository {

    private static final Logger log = LoggerFactory.getLogger(CopilotoPedidoRepository.class);

    private static String detalleSql() {
        return """
                SELECT numero_orden, cliente_id, estado, canal, %s, moneda, tipo_entrega, fecha_orden,
                       tienda_codigo, tienda_nombre, tienda_ciudad,
                       subtotal, descuento, costo_envio, total, codigo_promocion, pagos,
                       paqueteria, numero_guia, fecha_envio, fecha_entrega_estimada, fecha_entrega,
                       unidades_devueltas, unidades_en_devolucion, monto_reembolsado
                  FROM retail.v_orden_resumen
                 WHERE numero_orden = :numeroOrden
                   AND cliente_id = :clienteId
                """.formatted(ColumnasIdioma.pais());
    }

    private static final String LISTA = """
            SELECT numero_orden, estado, canal, tipo_entrega, fecha_orden, moneda, total
              FROM retail.v_orden_resumen
             WHERE cliente_id = :clienteId
             ORDER BY fecha_orden DESC
             LIMIT 20
            """;

    private static final String ENVIO = """
            SELECT numero_orden, estado, tipo_entrega, paqueteria, numero_guia,
                   fecha_orden, fecha_envio, fecha_entrega_estimada, fecha_entrega, costo_envio,
                   tienda_nombre, tienda_ciudad
              FROM retail.v_orden_resumen
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
            """;

    private static String lineasSql() {
        return """
                SELECT sku, %s, %s, %s, cantidad, precio_unitario, descuento, importe
                  FROM retail.v_detalle_orden
                 WHERE numero_orden = :numeroOrden
                   AND cliente_id = :clienteId
                 ORDER BY detalle_orden_id
                """.formatted(ColumnasIdioma.nombre(), ColumnasIdioma.linea(), ColumnasIdioma.tamano());
    }

    private static String devolucionesSql() {
        return """
                SELECT devolucion_id, numero_orden, sku, %s, cantidad, motivo, estado,
                       monto_reembolsado, fecha_solicitud, fecha_resolucion
                  FROM retail.v_devolucion
                 WHERE numero_orden = :numeroOrden
                   AND cliente_id = :clienteId
                 ORDER BY fecha_solicitud
                """.formatted(ColumnasIdioma.producto());
    }

    private static final String PAGOS = """
            SELECT forma_pago, estado, monto, referencia, pagado_en
              FROM retail.v_pago
             WHERE numero_orden = :numeroOrden
               AND cliente_id = :clienteId
             ORDER BY pago_id
            """;

    private static String precioSql() {
        return """
                SELECT sku, %s, %s, %s, peso_gramos, %s, %s, moneda, precio_lista
                  FROM retail.v_precio_producto
                 WHERE sku = :sku
                   AND pais = :pais
                """.formatted(
                        ColumnasIdioma.nombre(),
                        ColumnasIdioma.linea(),
                        ColumnasIdioma.tamano(),
                        ColumnasIdioma.categoria(),
                        ColumnasIdioma.pais()
                );
    }

    private static String catalogoSql() {
        return """
                SELECT sku, %s, %s, %s, peso_gramos, %s, %s, moneda, precio_lista
                  FROM retail.v_precio_producto
                 WHERE pais = :pais
                 ORDER BY categoria, linea, nombre
                """.formatted(
                        ColumnasIdioma.nombre(),
                        ColumnasIdioma.linea(),
                        ColumnasIdioma.tamano(),
                        ColumnasIdioma.categoria(),
                        ColumnasIdioma.pais()
                );
    }

    private final JdbcClient jdbcClient;

    public CopilotoPedidoRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<PedidoDetalle> pedidoPorFolio(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_por_numero", () -> jdbcClient.sql(detalleSql())
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.PEDIDO_DETALLE).optional());
    }

    public List<PedidoClienteLista> pedidosDeCliente(long clienteId) {
        return CronometroJdbc.medir(log, "cop_pedidos_de_cliente", () -> jdbcClient.sql(LISTA)
                .param("clienteId", clienteId).query(MapeoJdbc.PEDIDO_CLIENTE_LISTA).list());
    }

    public Optional<PedidoEnvio> envioPorFolio(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_envio", () -> jdbcClient.sql(ENVIO)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.PEDIDO_ENVIO).optional());
    }

    public List<LineaPedido> lineasPorFolio(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_lineas", () -> jdbcClient.sql(lineasSql())
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.LINEA_PEDIDO).list());
    }

    public List<DevolucionPedido> devolucionesPorFolio(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_devolucion", () -> jdbcClient.sql(devolucionesSql())
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.DEVOLUCION_PEDIDO).list());
    }

    public List<PagoPedido> pagosPorFolio(String folio, long clienteId) {
        return CronometroJdbc.medir(log, "cop_pagos", () -> jdbcClient.sql(PAGOS)
                .param("numeroOrden", folio).param("clienteId", clienteId)
                .query(MapeoJdbc.PAGO_PEDIDO).list());
    }

    public Optional<ProductoPrecio> precioPorSkuYPais(String sku, String pais) {
        return CronometroJdbc.medir(log, "cop_precio", () -> jdbcClient.sql(precioSql())
                .param("sku", sku).param("pais", pais)
                .query(MapeoJdbc.PRODUCTO_PRECIO).optional());
    }

    public List<ProductoCatalogo> catalogoPorPais(String pais) {
        return CronometroJdbc.medir(log, "cop_catalogo", () -> jdbcClient.sql(catalogoSql())
                .param("pais", pais).query(MapeoJdbc.PRODUCTO_CATALOGO).list());
    }
}

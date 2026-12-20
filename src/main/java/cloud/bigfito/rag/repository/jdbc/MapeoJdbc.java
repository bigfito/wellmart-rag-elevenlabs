package cloud.bigfito.rag.repository.jdbc;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;

import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ClientePorFolio;
import cloud.bigfito.rag.model.pedido.DevolucionPedido;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PagoPedido;
import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.model.pedido.PedidoEnvio;
import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.model.pedido.ProductoCatalogo;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import org.springframework.jdbc.core.RowMapper;

/** Mapeos explícitos de las vistas a registros Java, separados por responsabilidad. */
public final class MapeoJdbc {

    private MapeoJdbc() {
    }

    public static final RowMapper<ClientePerfil> CLIENTE_PERFIL = (rs, rowNum) -> new ClientePerfil(
            rs.getLong("cliente_id"), rs.getString("nombre"), rs.getString("apellido"),
            rs.getString("correo"), rs.getString("telefono"), rs.getLong("pedidos"));

    public static final RowMapper<ClientePorFolio> CLIENTE_POR_FOLIO = (rs, rowNum) -> new ClientePorFolio(
            rs.getLong("cliente_id"), rs.getString("nombre"), rs.getString("apellido"),
            rs.getString("correo"), rs.getString("telefono"), rs.getString("numero_orden"));

    public static final RowMapper<PedidoListado> PEDIDO_LISTADO = (rs, rowNum) -> new PedidoListado(
            rs.getString("numero_orden"), rs.getString("estado"), rs.getString("canal"),
            rs.getString("tipo_entrega"), rs.getObject("fecha_orden", java.time.OffsetDateTime.class),
            rs.getString("moneda"), rs.getBigDecimal("total"),
            nullableLong(rs, "unidades_devueltas"), nullableLong(rs, "unidades_en_devolucion"));

    public static final RowMapper<PedidoResumen> PEDIDO_RESUMEN = (rs, rowNum) -> new PedidoResumen(
            rs.getString("numero_orden"), rs.getString("estado"), rs.getString("canal"),
            rs.getString("pais"), rs.getString("moneda"), rs.getString("tipo_entrega"),
            rs.getObject("fecha_orden", java.time.OffsetDateTime.class), rs.getLong("cliente_id"),
            rs.getString("nombre"), rs.getString("apellido"), rs.getString("correo"), rs.getString("telefono"),
            rs.getString("tienda_codigo"), rs.getString("tienda_nombre"), rs.getString("tienda_ciudad"),
            rs.getString("envio_linea1"), rs.getString("envio_linea2"), rs.getString("envio_ciudad"),
            rs.getString("envio_region"), rs.getString("envio_codigo_postal"), rs.getString("envio_pais"),
            rs.getBigDecimal("subtotal"), rs.getBigDecimal("descuento"), rs.getBigDecimal("costo_envio"),
            rs.getBigDecimal("total"), rs.getString("codigo_promocion"), rs.getString("pagos"),
            rs.getString("paqueteria"), rs.getString("numero_guia"), rs.getObject("fecha_envio", java.time.LocalDate.class),
            rs.getObject("fecha_entrega_estimada", java.time.LocalDate.class),
            rs.getObject("fecha_entrega", java.time.LocalDate.class),
            nullableLong(rs, "unidades_devueltas"), nullableLong(rs, "unidades_en_devolucion"),
            rs.getBigDecimal("monto_reembolsado"));

    public static final RowMapper<PedidoDetalle> PEDIDO_DETALLE = (rs, rowNum) -> new PedidoDetalle(
            rs.getString("numero_orden"), rs.getLong("cliente_id"), rs.getString("estado"),
            rs.getString("canal"), rs.getString("pais"), rs.getString("moneda"), rs.getString("tipo_entrega"),
            rs.getObject("fecha_orden", java.time.OffsetDateTime.class), rs.getString("tienda_codigo"),
            rs.getString("tienda_nombre"), rs.getString("tienda_ciudad"), rs.getBigDecimal("subtotal"),
            rs.getBigDecimal("descuento"), rs.getBigDecimal("costo_envio"), rs.getBigDecimal("total"),
            rs.getString("codigo_promocion"), rs.getString("pagos"), rs.getString("paqueteria"),
            rs.getString("numero_guia"), rs.getObject("fecha_envio", java.time.LocalDate.class),
            rs.getObject("fecha_entrega_estimada", java.time.LocalDate.class),
            rs.getObject("fecha_entrega", java.time.LocalDate.class),
            nullableLong(rs, "unidades_devueltas"), nullableLong(rs, "unidades_en_devolucion"),
            rs.getBigDecimal("monto_reembolsado"));

    public static final RowMapper<PedidoEnvio> PEDIDO_ENVIO = (rs, rowNum) -> new PedidoEnvio(
            rs.getString("numero_orden"), rs.getString("estado"), rs.getString("tipo_entrega"),
            rs.getString("paqueteria"), rs.getString("numero_guia"),
            rs.getObject("fecha_orden", java.time.OffsetDateTime.class),
            rs.getObject("fecha_envio", java.time.LocalDate.class),
            rs.getObject("fecha_entrega_estimada", java.time.LocalDate.class),
            rs.getObject("fecha_entrega", java.time.LocalDate.class), rs.getBigDecimal("costo_envio"),
            rs.getString("tienda_nombre"), rs.getString("tienda_ciudad"));

    public static final RowMapper<PedidoClienteLista> PEDIDO_CLIENTE_LISTA = (rs, rowNum) -> new PedidoClienteLista(
            rs.getString("numero_orden"), rs.getString("estado"), rs.getString("canal"),
            rs.getString("tipo_entrega"), rs.getObject("fecha_orden", java.time.OffsetDateTime.class),
            rs.getString("moneda"), rs.getBigDecimal("total"));

    public static final RowMapper<LineaPedido> LINEA_PEDIDO = (rs, rowNum) -> new LineaPedido(
            rs.getString("sku"), rs.getString("nombre"), rs.getString("linea"), rs.getString("tamano"),
            rs.getInt("cantidad"), rs.getBigDecimal("precio_unitario"), rs.getBigDecimal("descuento"),
            rs.getBigDecimal("importe"));

    public static final RowMapper<PagoPedido> PAGO_PEDIDO = (rs, rowNum) -> new PagoPedido(
            rs.getString("forma_pago"), rs.getString("estado"), rs.getBigDecimal("monto"),
            rs.getString("referencia"), rs.getObject("pagado_en", java.time.OffsetDateTime.class));

    public static final RowMapper<DevolucionPedido> DEVOLUCION_PEDIDO = (rs, rowNum) -> new DevolucionPedido(
            rs.getLong("devolucion_id"), rs.getString("numero_orden"), rs.getString("sku"),
            rs.getString("producto"), rs.getInt("cantidad"), rs.getString("motivo"), rs.getString("estado"),
            rs.getBigDecimal("monto_reembolsado"),
            rs.getObject("fecha_solicitud", java.time.OffsetDateTime.class),
            rs.getObject("fecha_resolucion", java.time.OffsetDateTime.class));

    public static final RowMapper<ProductoPrecio> PRODUCTO_PRECIO = (rs, rowNum) -> new ProductoPrecio(
            rs.getString("sku"), rs.getString("nombre"), rs.getString("linea"), rs.getString("tamano"),
            rs.getInt("peso_gramos"), rs.getString("categoria"), rs.getString("pais"),
            rs.getString("moneda"), rs.getBigDecimal("precio_lista"));

    public static final RowMapper<ProductoCatalogo> PRODUCTO_CATALOGO = (rs, rowNum) -> new ProductoCatalogo(
            rs.getString("sku"), rs.getString("nombre"), rs.getString("linea"), rs.getString("tamano"),
            rs.getInt("peso_gramos"), rs.getString("categoria"), rs.getString("pais"), rs.getString("moneda"),
            rs.getBigDecimal("precio_lista"));

    private static Long nullableLong(ResultSet rs, String columna) throws SQLException {
        long valor = rs.getLong(columna);
        return rs.wasNull() ? null : valor;
    }
}

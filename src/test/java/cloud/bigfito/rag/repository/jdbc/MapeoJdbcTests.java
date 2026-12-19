package cloud.bigfito.rag.repository.jdbc;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.model.pedido.ProductoCatalogo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MapeoJdbcTests {

    private static final OffsetDateTime INSTANTE = OffsetDateTime.parse("2026-12-10T20:35:08Z");
    private static final LocalDate FECHA = LocalDate.parse("2026-12-10");

    @Test
    void mapeaClienteConConteoDePedidos() throws Exception {
        ResultSet rs = resultado(
                "cliente_id", 1L, "nombre", "Ana", "apellido", "Solís",
                "correo", "ana.solis@correo.demo", "telefono", "+525500010001", "pedidos", 6L);

        ClientePerfil cliente = MapeoJdbc.CLIENTE_PERFIL.mapRow(rs, 1);

        assertThat(cliente.clienteId()).isEqualTo(1L);
        assertThat(cliente.nombreCompleto()).isEqualTo("Ana Solís");
        assertThat(cliente.pedidos()).isEqualTo(6L);
    }

    @Test
    void mapeaPedidoDeLista() throws Exception {
        ResultSet rs = resultado(
                "numero_orden", "WM-0010", "estado", "entregada", "canal", "ecommerce",
                "tipo_entrega", "envio", "fecha_orden", INSTANTE, "moneda", "MXN",
                "total", new BigDecimal("538.00"), "unidades_devueltas", 0L, "unidades_en_devolucion", 0L);

        PedidoListado pedido = MapeoJdbc.PEDIDO_LISTADO.mapRow(rs, 1);

        assertThat(pedido.numeroOrden()).isEqualTo("WM-0010");
        assertThat(pedido.fechaOrden()).isEqualTo(INSTANTE);
        assertThat(pedido.total()).isEqualByComparingTo("538.00");
    }

    @Test
    void mapeaDetalleDeHerramientaSinContacto() throws Exception {
        ResultSet rs = resultado(
                "numero_orden", "WM-0010", "cliente_id", 1L, "estado", "entregada", "canal", "ecommerce",
                "pais", "MX", "moneda", "MXN", "tipo_entrega", "envio", "fecha_orden", INSTANTE,
                "tienda_codigo", "WM-MX-REF", "tienda_nombre", "Wellmart Reforma", "tienda_ciudad", "Ciudad de México",
                "subtotal", new BigDecimal("538.00"), "descuento", new BigDecimal("34.90"),
                "costo_envio", new BigDecimal("99.00"), "total", new BigDecimal("602.10"),
                "codigo_promocion", "BIENVENIDA", "pagos", "gift_card 100.00, tarjeta 502.10",
                "paqueteria", "Centro Envíos", "numero_guia", "CE-00042",
                "fecha_envio", FECHA, "fecha_entrega_estimada", FECHA, "fecha_entrega", FECHA,
                "unidades_devueltas", 0L, "unidades_en_devolucion", 0L, "monto_reembolsado", BigDecimal.ZERO);

        PedidoDetalle detalle = MapeoJdbc.PEDIDO_DETALLE.mapRow(rs, 1);

        assertThat(detalle.numeroOrden()).isEqualTo("WM-0010");
        assertThat(detalle.clienteId()).isEqualTo(1L);
        assertThat(detalle.total()).isEqualByComparingTo("602.10");
        assertThat(detalle.numeroGuia()).isEqualTo("CE-00042");
    }

    @Test
    void mapeaResumenDePantallaConDireccionHistorica() throws Exception {
        ResultSet rs = resultado(
                "numero_orden", "WM-0010", "estado", "entregada", "canal", "ecommerce", "pais", "MX",
                "moneda", "MXN", "tipo_entrega", "envio", "fecha_orden", INSTANTE, "cliente_id", 1L,
                "nombre", "Ana", "apellido", "Solís", "correo", "ana.solis@correo.demo", "telefono", "+525500010001",
                "tienda_codigo", "WM-MX-REF", "tienda_nombre", "Wellmart Reforma", "tienda_ciudad", "Ciudad de México",
                "envio_linea1", "Paseo de la Reforma 100", "envio_linea2", "Piso 2", "envio_ciudad", "Ciudad de México",
                "envio_region", "CDMX", "envio_codigo_postal", "01000", "envio_pais", "MX",
                "subtotal", new BigDecimal("538.00"), "descuento", new BigDecimal("34.90"),
                "costo_envio", new BigDecimal("99.00"), "total", new BigDecimal("602.10"),
                "codigo_promocion", "BIENVENIDA", "pagos", "gift_card 100.00, tarjeta 502.10",
                "paqueteria", "Centro Envíos", "numero_guia", "CE-00042", "fecha_envio", FECHA,
                "fecha_entrega_estimada", FECHA, "fecha_entrega", FECHA,
                "unidades_devueltas", 0L, "unidades_en_devolucion", 0L, "monto_reembolsado", BigDecimal.ZERO);

        PedidoResumen resumen = MapeoJdbc.PEDIDO_RESUMEN.mapRow(rs, 1);

        assertThat(resumen.nombreCliente()).isEqualTo("Ana Solís");
        assertThat(resumen.envioLinea1()).isEqualTo("Paseo de la Reforma 100");
        assertThat(resumen.total()).isEqualByComparingTo("602.10");
    }

    @Test
    void mapeaProductoDeCatalogo() throws Exception {
        ResultSet rs = resultado(
                "sku", "WM-CC-2401", "nombre", "Luna de Azahar", "linea", "Crema Corporal Seda",
                "tamano", "240 ml", "peso_gramos", 240, "categoria", "Cuidado corporal",
                "moneda", "MXN", "precio_lista", new BigDecimal("349.00"));

        ProductoCatalogo producto = MapeoJdbc.PRODUCTO_CATALOGO.mapRow(rs, 1);

        assertThat(producto.sku()).isEqualTo("WM-CC-2401");
        assertThat(producto.precioLista()).isEqualByComparingTo("349.00");
    }

    private static ResultSet resultado(Object... pares) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        Map<String, Object> datos = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            datos.put((String) pares[i], pares[i + 1]);
        }
        when(rs.getString(anyString())).thenAnswer(inv -> {
            Object valor = datos.get(inv.getArgument(0));
            return valor == null ? null : String.valueOf(valor);
        });
        when(rs.getLong(anyString())).thenAnswer(inv -> {
            Object valor = datos.get(inv.getArgument(0));
            return valor == null ? 0L : ((Number) valor).longValue();
        });
        when(rs.getInt(anyString())).thenAnswer(inv -> {
            Object valor = datos.get(inv.getArgument(0));
            return valor == null ? 0 : ((Number) valor).intValue();
        });
        when(rs.getBigDecimal(anyString())).thenAnswer(inv -> (BigDecimal) datos.get(inv.getArgument(0)));
        when(rs.getObject(anyString(), any(Class.class))).thenAnswer(inv -> datos.get(inv.getArgument(0)));
        when(rs.wasNull()).thenReturn(false);
        return rs;
    }
}

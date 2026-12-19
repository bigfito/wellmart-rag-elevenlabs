package cloud.bigfito.rag.model.conversacion.rastro;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nombres visibles de las herramientas del rastro (RF-10): lo guardado no cambia.
 */
class VistaPasoTests {

    @Test
    void lasCuatroHerramientasSeTraducenEnElDetalleDeOrderToolSinCambiarLoGuardado() {
        VistaPaso paso = new VistaPaso("order_tool", null, EstadoPaso.OK,
                "Herramientas consultadas: pedidos_cliente, detalle_pedido, precio_producto, catalogo_productos");
        assertThat(paso.detalle()).isEqualTo(
                "Herramientas consultadas: pedidos del cliente, detalle del pedido, "
                + "precio del producto, catálogo de productos");
        assertThat(paso.paso()).isEqualTo("order_tool");
        assertThat(paso.nombreVisible()).isEqualTo("Consulta de pedido");
        assertThat(paso.nombreConocido()).isTrue();
    }

    @Test
    void losNombresDeHerramientasSoloSeTraducenEnElPasoOrderTool() {
        String detalle = "Herramientas consultadas: pedidos_cliente, detalle_pedido, precio_producto, catalogo_productos";
        VistaPaso otroPaso = new VistaPaso("knowledge_search", null, EstadoPaso.OK, detalle);
        assertThat(otroPaso.detalle()).isEqualTo(detalle);
    }

    @Test
    void unaHerramientaDesconocidaConservaSuNombreYNoEsConocida() {
        VistaPaso paso = new VistaPaso("order_tool", null, EstadoPaso.OK,
                "Herramientas consultadas: herramienta_nueva");
        assertThat(paso.detalle()).isEqualTo("Herramientas consultadas: herramienta_nueva");
        assertThat(new VistaPaso("detalle_pedido", null, EstadoPaso.OK, null).nombreConocido()).isFalse();
    }
}
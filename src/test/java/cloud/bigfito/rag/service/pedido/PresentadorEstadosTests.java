package cloud.bigfito.rag.service.pedido;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.pedido.TipoEstado;
import cloud.bigfito.rag.model.pedido.VistaEstado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

class PresentadorEstadosTests {

    private final PresentadorEstados presentador = new PresentadorEstados();

    @ParameterizedTest(name = "{0} / {1} -> {2}")
    @MethodSource("valoresDeLaGuia")
    void cadaValorTieneTextoClaseEIconoDeLaGuia(
            TipoEstado tipo,
            String valor,
            String texto,
            String clase,
            String icono
    ) {
        VistaEstado vista = presentador.presentar(tipo, valor);

        assertThat(vista.texto()).isEqualTo(texto);
        assertThat(vista.clase()).isEqualTo(clase);
        assertThat(vista.icono()).isEqualTo(icono);
        assertThat(vista.conocido()).isTrue();
        if (icono != null) {
            assertThat(Files.exists(Path.of("src/main/resources/static/assets/icons", icono + ".svg"))).isTrue();
        }
    }

    @Test
    void valorNuevoConservaTextoYUsaNeutral() {
        VistaEstado vista = presentador.pedido("estado_futuro");

        assertThat(vista.texto()).isEqualTo("estado_futuro");
        assertThat(vista.clase()).isEqualTo("state-badge state-neutral");
        assertThat(vista.icono()).isEqualTo("info-circle");
        assertThat(vista.conocido()).isFalse();
    }

    @Test
    void perfilUsaElMismoComponente() {
        VistaEstado vista = presentador.identificado();

        assertThat(vista.texto()).isEqualTo("Identificado");
        assertThat(vista.clase()).isEqualTo("state-badge state-success");
        assertThat(vista.icono()).isEqualTo("circle-check");
    }

    private static Stream<Arguments> valoresDeLaGuia() {
        return Stream.of(
                valor(TipoEstado.PEDIDO, "recibida", "Recibida", "state-badge state-info", "inbox"),
                valor(TipoEstado.PEDIDO, "pagada", "Pagada", "state-badge state-success", "credit-card"),
                valor(TipoEstado.PEDIDO, "preparando", "Preparando", "state-badge state-accent", "package"),
                valor(TipoEstado.PEDIDO, "enviada", "Enviada", "state-badge state-primary", "truck-delivery"),
                valor(TipoEstado.PEDIDO, "lista_para_recoger", "Lista para recoger", "state-badge state-secondary", "shopping-bag"),
                valor(TipoEstado.PEDIDO, "entregada", "Entregada", "state-badge state-success", "circle-check"),
                valor(TipoEstado.PEDIDO, "cancelada", "Cancelada", "state-badge state-neutral", "circle-x"),
                valor(TipoEstado.PEDIDO, "parcialmente_devuelta", "Parcialmente devuelta", "state-badge state-warning", "arrow-back-up"),
                valor(TipoEstado.PEDIDO, "devuelta", "Devuelta", "state-badge state-neutral", "rotate-2"),
                valor(TipoEstado.PAGO, "pendiente", "Pendiente", "state-badge state-warning", "clock"),
                valor(TipoEstado.PAGO, "autorizado", "Autorizado", "state-badge state-info", "shield-check"),
                valor(TipoEstado.PAGO, "capturado", "Capturado", "state-badge state-success", "credit-card"),
                valor(TipoEstado.PAGO, "parcialmente_reembolsado", "Parcialmente reembolsado", "state-badge state-accent", "arrow-back-up"),
                valor(TipoEstado.PAGO, "reembolsado", "Reembolsado", "state-badge state-neutral", "rotate-2"),
                valor(TipoEstado.DEVOLUCION, "solicitada", "Solicitada", "state-badge state-info", "file-description"),
                valor(TipoEstado.DEVOLUCION, "aprobada", "Aprobada", "state-badge state-success", "circle-check"),
                valor(TipoEstado.DEVOLUCION, "rechazada", "Rechazada", "state-badge state-error", "circle-x"),
                valor(TipoEstado.DEVOLUCION, "reembolsada", "Reembolsada", "state-badge state-secondary", "cash"),
                valor(TipoEstado.ENTREGA, "envio", "Envío a domicilio", "state-badge state-primary", "truck-delivery"),
                valor(TipoEstado.ENTREGA, "recogida", "Recogida en tienda", "state-badge state-secondary", "shopping-bag"),
                valor(TipoEstado.ENTREGA, "mostrador", "Entrega en mostrador", "state-badge state-accent", "building-store"),
                valor(TipoEstado.CANAL, "ecommerce", "Tienda en línea", "state-badge state-info", "world"),
                valor(TipoEstado.CANAL, "pos", "Tienda física", "state-badge state-neutral", "building-store"),
                valor(TipoEstado.FORMA_PAGO, "tarjeta", "Tarjeta", "state-text", null),
                valor(TipoEstado.FORMA_PAGO, "paypal", "PayPal", "state-text", null),
                valor(TipoEstado.FORMA_PAGO, "gift_card", "Tarjeta de regalo", "state-text", null),
                valor(TipoEstado.FORMA_PAGO, "efectivo_tienda", "Efectivo en tienda", "state-text", null),
                valor(TipoEstado.MOTIVO_DEVOLUCION, "cambio_de_opinion", "Cambio de opinión", "state-text", null),
                valor(TipoEstado.MOTIVO_DEVOLUCION, "producto_defectuoso", "Producto defectuoso", "state-text", null),
                valor(TipoEstado.MOTIVO_DEVOLUCION, "producto_equivocado", "Producto equivocado", "state-text", null),
                valor(TipoEstado.MOTIVO_DEVOLUCION, "dano_en_transito", "Daño en tránsito", "state-text", null)
        );
    }

    private static Arguments valor(TipoEstado tipo, String valor, String texto, String clase, String icono) {
        return Arguments.of(tipo, valor, texto, clase, icono);
    }
}

package cloud.bigfito.rag.service.copiloto.herramientas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.service.copiloto.SalidaModelo;
import cloud.bigfito.rag.service.copiloto.VerificadorRespuesta;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormateadorDatosHerramientaTests {

    @Test
    void fechasDelResultadoUsanLaGuiaYElVerificadorLasAcepta() {
        PedidoDetalle pedido = new PedidoDetalle(
                "WM-0010", 1L, "entregada", "ecommerce", "MX", "MXN", "envio",
                OffsetDateTime.parse("2026-12-04T18:00:00Z"), "STORE-1", "Wellmart Reforma", "CDMX",
                new BigDecimal("697.00"), new BigDecimal("34.90"), new BigDecimal("99.00"),
                new BigDecimal("602.10"), null, "capturado", "Centro Envíos", "CE-1010",
                LocalDate.parse("2026-12-06"), null, LocalDate.parse("2026-12-07"),
                0L, 0L, new BigDecimal("0.00")
        );

        Object convertido = FormateadorDatosHerramienta.paraModelo(pedido);

        assertThat(convertido).isInstanceOf(Map.class);
        Map<?, ?> mapa = (Map<?, ?>) convertido;
        assertThat(mapa.get("fechaOrden")).isEqualTo("4 dic 2026, 12:00:00 CST (UTC−06:00)");
        assertThat(mapa.get("fechaEnvio")).isEqualTo("6 dic 2026");
        assertThat(mapa.get("fechaEntrega")).isEqualTo("7 dic 2026");
        assertThat(mapa.toString()).doesNotContain("2026-12-06");

        SalidaModelo salida = new SalidaModelo(
                true,
                List.of(new SalidaModelo.FraseModelo(
                        "El pedido WM-0010 se envió el 6 dic 2026 y costó 602.10 MXN.",
                        TipoFrase.DATO, "pedido:WM-0010", ""
                )), List.of(), List.of(), ""
        );
        VerificadorRespuesta.Resultado verificacion = new VerificadorRespuesta(3).verificar(
                salida, "pedido", List.of(), Map.of("pedido:WM-0010", mapa.toString()), fuente -> true
        );
        assertThat(verificacion.tieneRespaldo()).isTrue();
    }

    @Test
    void dosOffsetsSiguenLaZonaDelInstante() {
        ZoneId mexico = ZoneId.of("America/Mexico_City");
        Map<String, OffsetDateTime> invierno = Map.of(
                "fechaOrden", OffsetDateTime.parse("2026-12-04T18:00:00Z"));
        Map<String, OffsetDateTime> verano = Map.of(
                "fechaOrden", OffsetDateTime.parse("2022-07-15T18:00:00Z"));

        assertThat(fecha(FormateadorDatosHerramienta.paraModelo(invierno, mexico)))
                .isEqualTo("4 dic 2026, 12:00:00 CST (UTC−06:00)");
        assertThat(fecha(FormateadorDatosHerramienta.paraModelo(verano, mexico)))
                .isEqualTo("15 jul 2022, 13:00:00 CDT (UTC−05:00)");
    }

    private static Object fecha(Object convertido) {
        return ((Map<?, ?>) convertido).get("fechaOrden");
    }
}

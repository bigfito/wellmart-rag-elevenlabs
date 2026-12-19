package cloud.bigfito.rag.service.copiloto;

import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.copiloto.TipoFrase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VerificadorDatoTests {

    private final VerificadorRespuesta verificador = new VerificadorRespuesta(3);

    @Test
    void aceptaDatoConReferenciaYCifrasDelResultadoDelTurno() {
        SalidaModelo salida = salida("El pedido WM-0010 está enviado y totaliza 1,250.00 MXN.", "pedido:WM-0010");

        VerificadorRespuesta.Resultado resultado = verificador.verificar(
                salida, "pedido", List.of(),
                Map.of("pedido:WM-0010", "PedidoDetalle[numeroOrden=WM-0010, estado=enviado, total=1250.00]"),
                fuente -> true
        );

        assertThat(resultado.tieneRespaldo()).isTrue();
        assertThat(resultado.respuestaDirecta()).singleElement().satisfies(frase -> {
            assertThat(frase.esDato()).isTrue();
            assertThat(frase.referenciaDato()).isEqualTo("pedido:WM-0010");
        });
        assertThat(resultado.citas()).isEmpty();
    }

    @Test
    void descartaReferenciaQueNoSalioDeUnaHerramienta() {
        SalidaModelo salida = salida("El pedido WM-0010 está enviado.", "pedido:WM-0010");

        VerificadorRespuesta.Resultado resultado = verificador.verificar(
                salida, "pedido", List.of(), Map.of(), fuente -> true
        );

        assertThat(resultado.tieneRespaldo()).isFalse();
        assertThat(resultado.respuestaDirecta()).isEmpty();
        assertThat(resultado.descartes()).anyMatch(motivo -> motivo.contains("no salió de una herramienta"));
    }

    @Test
    void descartaCifraAunqueExistaEnOtroResultado() {
        SalidaModelo salida = salida("El pedido WM-0010 totaliza 99.00 MXN.", "pedido:WM-0010");

        VerificadorRespuesta.Resultado resultado = verificador.verificar(
                salida, "pedido", List.of(),
                Map.of(
                        "pedido:WM-0010", "PedidoDetalle[numeroOrden=WM-0010, total=1250.00]",
                        "producto:SKU-001", "ProductoPrecio[sku=SKU-001, precioLista=99.00]"
                ),
                fuente -> true
        );

        assertThat(resultado.tieneRespaldo()).isFalse();
        assertThat(resultado.descartes()).anyMatch(motivo -> motivo.contains("cifra ausente"));
    }

    private static SalidaModelo salida(String texto, String referencia) {
        return new SalidaModelo(
                true,
                List.of(new SalidaModelo.FraseModelo(texto, TipoFrase.DATO, referencia, "")),
                List.of(), List.of(), ""
        );
    }
}

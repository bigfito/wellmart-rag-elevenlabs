package cloud.bigfito.rag.service.copiloto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class VerificadorMemoriaRaizTests {

    private static final String MEMORIA = "Prefiere devolver sus compras en la tienda física de su país.";
    private final VerificadorRespuesta verificador = new VerificadorRespuesta(3);

    @ParameterizedTest
    @ValueSource(strings = {
            "Prefieres devolver tus compras en la tienda física de tu país.",
            "Tu preferencia es devolver tus compras en la tienda física de tu país.",
            "Según tu memoria, prefieres devolver tus compras en la tienda física.",
            "El cliente prefiere hacer sus devoluciones en la tienda física de su país.",
            "La preferencia registrada del cliente es devolver sus compras en la tienda física de su país."
    })
    void aceptaFormulacionesConLaMismaRaiz(String frase) {
        VerificadorRespuesta.Resultado resultado = verificar(frase);
        assertThat(resultado.respuestaDirecta()).singleElement()
                .satisfies(f -> assertThat(f.texto()).isEqualTo(frase));
        assertThat(resultado.descartes()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Prefieres devolver tus compras por paquetería.",
            "No prefieres devolver en la tienda física.",
            "Prefieres que te reembolsen en efectivo.",
            "Puedes devolver gratis en la tienda física.",
            "Prefieres devolver tus compras en la tienda física en 30 días.",
            "Prefieres devolver tus compras en la tienda física con tiempo.",
            "Según tus datos guardados, prefieres devolver tus compras en la tienda física de tu país."
    })
    void sustituyeDatosAjenosANegados(String frase) {
        VerificadorRespuesta.Resultado resultado = verificar(frase);
        assertThat(resultado.respuestaDirecta()).singleElement().satisfies(f -> {
            assertThat(f.texto()).isEqualTo(MEMORIA);
            assertThat(f.idMemoria()).isEqualTo("memoria-real");
        });
        assertThat(resultado.tieneRespaldo()).isTrue();
        assertThat(resultado.descartes()).isEmpty();
    }

    private VerificadorRespuesta.Resultado verificar(String texto) {
        MemoriaCliente memoria = new MemoriaCliente(
                "memoria-real", 930041L, TipoMemoria.DATO, "return_preference", MEMORIA,
                "eval-conversacion", "eval.calidad", Instant.EPOCH, Instant.EPOCH, Instant.EPOCH, 0.9);
        SalidaModelo salida = new SalidaModelo(true, List.of(
                new SalidaModelo.FraseModelo(texto, TipoFrase.MEMORIA, "memoria:M1", "")),
                List.of(), List.of(), "");
        return verificador.verificar(salida, "¿Cómo prefiero devolver?", List.of(),
                Map.of(), Map.of("memoria:M1", memoria), fuente -> true);
    }
}

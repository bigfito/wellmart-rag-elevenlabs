package cloud.bigfito.rag.service.voz;

import java.util.List;
import java.util.stream.IntStream;

import cloud.bigfito.rag.service.voz.AlineadorAudioEvidencia.FraseAlineada;
import cloud.bigfito.rag.service.voz.AlineadorAudioEvidencia.FraseParaVoz;
import cloud.bigfito.rag.service.voz.AlineadorAudioEvidencia.ResultadoAlineacion;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient.Alineacion;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.groups.Tuple.tuple;

class AlineadorAudioEvidenciaTests {
    private final AlineadorAudioEvidencia alineador = new AlineadorAudioEvidencia();

    @Test
    void conservaCitasYRangosExactosSinAtribuirLosEspaciosEntreFrases() {
        var frases = List.of(
                new FraseParaVoz(0, "directa", "Sí.", "POL-DEVO-001-2", false),
                new FraseParaVoz(1, "detalles", "En caja.", "FAQ-DEVO-009", false),
                new FraseParaVoz(2, "condiciones", "Café.", "producto:WM-CC-2401", true));

        var resultado = alineador.alinear(frases, marcas("Sí. En caja. Café."));

        assertThat(resultado.duracionTotalMs()).isEqualTo(1800);
        assertThat(resultado.frases()).containsExactly(
                new FraseAlineada(0, "directa", "Sí.", "POL-DEVO-001-2", false, 0, 300),
                new FraseAlineada(1, "detalles", "En caja.", "FAQ-DEVO-009", false, 400, 1200),
                new FraseAlineada(2, "condiciones", "Café.", "producto:WM-CC-2401", true, 1300, 1800));
    }

    @Test
    void reparteDosExpansionesPlsEnProporcionSieteAOchoSinMoverLaSiguienteCita() {
        var frases = List.of(
                new FraseParaVoz(0, "directa", "Listo.", null, false),
                new FraseParaVoz(1, "detalles", "WM-0016", null, false),
                new FraseParaVoz(2, "detalles", "349 MXN.", null, false),
                new FraseParaVoz(3, "condiciones", "Fin.", "FAQ-DEVO-009", false));
        var audio = marcas("Listo. doble u eme guion cero cero uno seis 349 pesos mexicanos. Fin.");

        var resultado = alineador.alinear(frases, audio);

        assertThat(resultado).isEqualTo(alineador.alinear(frases, audio));
        assertThat(resultado.duracionTotalMs()).isEqualTo(6900);
        assertThat(resultado.frases()).extracting(FraseAlineada::inicioMs, FraseAlineada::finMs)
                .containsExactly(tuple(0L, 600L), tuple(600L, 3353L), tuple(3353L, 6500L), tuple(6500L, 6900L));
        long anterior = 0;
        for (var frase : resultado.frases()) {
            assertThat(frase.inicioMs()).isGreaterThanOrEqualTo(anterior);
            assertThat(frase.finMs()).isBetween(frase.inicioMs(), resultado.duracionTotalMs());
            anterior = frase.finMs();
        }
    }

    @Test
    void distribuyeDesdeCeroYHastaElFinalSiTodoElTextoCambio() {
        var frases = List.of(
                new FraseParaVoz(0, "directa", "WM-0016", null, false),
                new FraseParaVoz(1, "detalles", "MXN", null, false));

        var resultado = alineador.alinear(frases, marcas("folio y moneda"));

        assertThat(resultado.frases()).extracting(FraseAlineada::inicioMs, FraseAlineada::finMs)
                .containsExactly(tuple(0L, 980L), tuple(980L, 1400L));
    }

    @Test
    void descartaPrefijosDentroDeUnaPalabraAlBuscarElAnclaEntreDosExpansiones() {
        var frases = List.of(
                new FraseParaVoz(0, "directa", "SKU", null, false),
                new FraseParaVoz(1, "detalles", "Es", null, false),
                new FraseParaVoz(2, "condiciones", "MXN", null, false));

        var resultado = alineador.alinear(frases, marcas("Ese ka u. Es pesos."));

        assertThat(resultado.frases()).extracting(FraseAlineada::inicioMs, FraseAlineada::finMs)
                .containsExactly(tuple(0L, 1000L), tuple(1000L, 1200L), tuple(1200L, 1900L));
    }

    @Test
    void respetaRepeticionesYCaracteresSuplementariosConPuntuacionYEspaciosDistintos() {
        var frases = List.of(
                new FraseParaVoz(0, "directa", "🍎 Sí.", null, false),
                new FraseParaVoz(1, "detalles", "En, caja.", null, false),
                new FraseParaVoz(2, "condiciones", "Sí.", null, false));

        var resultado = alineador.alinear(frases, marcas("🍎 Sí.   EN   CAJA! Sí."));

        assertThat(resultado.frases()).extracting(FraseAlineada::inicioMs, FraseAlineada::finMs)
                .containsExactly(tuple(0L, 500L), tuple(800L, 1700L), tuple(1900L, 2200L));
    }

    @Test
    void redondeaLosTiemposDelMensajeUnicoSinInformacion() {
        var mensaje = new FraseParaVoz(0, "mensaje", "No", null, false);
        var marcas = new Alineacion(List.of("N", "o"), List.of(0.0306, 0.1), List.of(0.1, 0.2754));

        var resultado = alineador.alinear(List.of(mensaje), marcas);

        assertThat(resultado.duracionTotalMs()).isEqualTo(275);
        assertThat(resultado.frases()).containsExactly(new FraseAlineada(0, "mensaje", "No", null, false, 31, 275));
    }

    @Test
    void admiteListasVaciasYRechazaMarcasIncompletas() {
        var vacia = new Alineacion(List.of(), List.of(), List.of());
        var mensaje = new FraseParaVoz(0, "mensaje", "Sin datos.", null, false);
        assertThat(alineador.alinear(List.of(), vacia)).isEqualTo(new ResultadoAlineacion(0, List.of()));
        assertThat(alineador.alinear(List.of(mensaje), vacia).frases())
                .containsExactly(new FraseAlineada(0, "mensaje", "Sin datos.", null, false, 0, 0));
        var incompleta = new Alineacion(List.of("A"), List.of(0.0), List.of());
        assertThatIllegalArgumentException().isThrownBy(() -> alineador.alinear(List.of(mensaje), incompleta));
    }

    private static Alineacion marcas(String texto) {
        var caracteres = texto.codePoints().mapToObj(Character::toString).toList();
        var inicios = IntStream.range(0, caracteres.size()).mapToObj(i -> i / 10.0).toList();
        var fines = IntStream.rangeClosed(1, caracteres.size()).mapToObj(i -> i / 10.0).toList();
        return new Alineacion(caracteres, inicios, fines);
    }
}

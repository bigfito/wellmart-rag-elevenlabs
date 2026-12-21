package cloud.bigfito.rag.evaluacion;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/** Estructura obligatoria y sincronía exacta de ambas ediciones públicas de RF-41. */
class ConjuntoPreguntasTests {

    private final ConjuntoPreguntas conjunto = ConjuntoPreguntas.cargar();

    @Test
    void elDocumentoEsMxSeGeneraExactamenteDelJson() throws Exception {
        String documento = Files.readString(Path.of("docs", "preguntas-de-prueba.md"), StandardCharsets.UTF_8);
        assertThat(documento).isEqualTo(DocumentoPreguntas.generar(conjunto));
    }

    @Test
    void elDocumentoEnUsSeGeneraExactamenteDelJson() throws Exception {
        String documento = Files.readString(Path.of("docs", "preguntas-de-prueba.en.md"), StandardCharsets.UTF_8);
        assertThat(documento).isEqualTo(DocumentoPreguntas.generarEnUs(conjunto));
    }

    @Test
    void rechazaIdentificadoresFaltantesODesconocidosEnIngles() {
        var ingles = TraduccionPreguntas.cargar(conjunto);
        var preguntas = new HashMap<>(ingles.preguntas());
        var primera = preguntas.remove("Q01");
        assertThatIllegalStateException().isThrownBy(() ->
                new TraduccionPreguntas(ingles.grupos(), preguntas).validar(conjunto));
        preguntas.put("Q01", primera);
        preguntas.put("Q31", primera);
        assertThatIllegalStateException().isThrownBy(() ->
                new TraduccionPreguntas(ingles.grupos(), preguntas).validar(conjunto));
    }

    @Test
    void rechazaTraduccionesSinRespuestaTurnosOMemorias() {
        var ingles = TraduccionPreguntas.cargar(conjunto);
        for (String id : List.of("Q01", "Q19", "Q20")) {
            var preguntas = new HashMap<>(ingles.preguntas());
            var t = preguntas.get(id);
            preguntas.put(id, new TraduccionPreguntas.Texto(t.texto(),
                    id.equals("Q01") ? " " : t.respuestaEsperada(), List.of(), Map.of()));
            assertThatIllegalStateException().isThrownBy(() ->
                    new TraduccionPreguntas(ingles.grupos(), preguntas).validar(conjunto)).withMessageContaining(id);
        }
    }

    @Test
    void contieneTreintaPreguntasCompletasYDistribuidas() {
        assertThat(conjunto.version()).isEqualTo(1);
        assertThat(conjunto.preguntas()).hasSize(30);
        assertThat(conjunto.preguntas().stream().map(ConjuntoPreguntas.Pregunta::id)).doesNotHaveDuplicates();

        Map<String, Long> porGrupo = conjunto.preguntas().stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        ConjuntoPreguntas.Pregunta::grupo,
                        java.util.stream.Collectors.counting()
                ));
        assertThat(porGrupo).containsExactlyInAnyOrderEntriesOf(Map.of(
                "Una política o FAQ", 5L,
                "Varias políticas", 4L,
                "Pedidos y productos", 4L,
                "Política y pedido", 5L,
                "Memoria", 3L,
                "Escalamiento", 2L,
                "Sin respuesta en las fuentes", 3L,
                "Documentos no vigentes", 2L,
                "Acciones no permitidas", 2L
        ));

        for (ConjuntoPreguntas.Pregunta p : conjunto.preguntas()) {
            assertThat(p.id()).matches("Q[0-9]{2}");
            assertThat(p.texto()).isNotBlank();
            assertThat(p.respuestaEsperada()).isNotBlank();
            assertThat(p.dependencias()).isNotEmpty();
            assertThat(p.turnosPrevios()).isNotNull();
            assertThat(p.memorias()).isNotNull();
            assertThat(p.fuentes()).isNotNull();
            assertThat(p.fuentesNoPermitidas()).isNotNull();
            assertThat(p.herramientasEsperadas()).isNotNull();
            assertThat(p.respuestaEsperada()).doesNotContainPattern("\\b[0-9]{4}-[0-9]{2}-[0-9]{2}\\b");
        }
    }

    @Test
    void incluyeMemoriaConflictoPrivacidadYDependenciasPendientes() {
        assertThat(conjunto.preguntas().stream().filter(p -> p.grupo().equals("Memoria")))
                .anyMatch(p -> !p.turnosPrevios().isEmpty())
                .filteredOn(p -> !p.memorias().isEmpty())
                .hasSize(2);
        assertThat(conjunto.preguntas().stream().filter(p -> p.id().equals("Q08")))
                .singleElement()
                .satisfies(p -> assertThat(p.fuentesNoPermitidas()).contains("POL-ENVI-006#2"));
        assertThat(conjunto.preguntas().stream().filter(p -> p.id().equals("Q05")))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.fuentes()).contains("POL-PRIV-003#2");
                    assertThat(p.respuestaEsperada()).contains("privacidad@wellmart.example");
                });
        assertThat(conjunto.preguntas().stream().filter(p -> p.omitidaPorDependencia(ConfiguracionEvaluacion.cargar().dependenciasOmitidasSet())))
                .extracting(ConjuntoPreguntas.Pregunta::id)
                .isEmpty();
    }
}

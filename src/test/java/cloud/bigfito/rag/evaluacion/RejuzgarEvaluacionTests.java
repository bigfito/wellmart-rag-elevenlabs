package cloud.bigfito.rag.evaluacion;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RejuzgarEvaluacionTests {

    private final ConjuntoPreguntas conjunto = ConjuntoPreguntas.cargar();
    private final ConfiguracionEvaluacion configuracion = ConfiguracionEvaluacion.cargar();

    @Test
    void rejuzgarConJuezSimuladoReproduceLaEvaluacionDirecta() throws Exception {
        ConjuntoPreguntas.Pregunta pregunta = conjunto.preguntas().stream()
                .filter(p -> p.id().equals("Q01")).findFirst().orElseThrow();
        Map<String, Object> frase = Map.of("texto", "Uno", "tipo", "FUENTE", "fuente", "POL-DEVO-001#2");
        RejuzgarEvaluacion.Entrada entrada = new RejuzgarEvaluacion.Entrada(
                pregunta.id(), Map.of("frases", List.of(frase)), "CON_FUENTES",
                Set.copyOf(pregunta.fuentes()), Set.of(), Set.of(), false, null, "Uno", List.of(),
                null, null, null);
        Path archivo = Path.of("target", "evaluacion", "prueba-rejuzgar-entradas.json");
        RejuzgarEvaluacion.guardar(archivo, List.of(entrada));
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> new ChatResponse(List.of(new Generation(
                new AssistantMessage("{\"veredictos\":[{\"frase\":\"Uno\",\"veredicto\":\"respaldada\","
                        + "\"gravedad\":\"leve\",\"motivo\":\"x\"}]}")))));
        JuezEvaluacion juez = new JuezEvaluacion(medidor, configuracion, true);

        InformeEvaluacion informe = RejuzgarEvaluacion.ejecutar(
                archivo, conjunto, List.of(pregunta), configuracion, juez, medidor,
                BigDecimal.TEN, false, true);

        EvaluadorRespuesta.Resultado directo = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                pregunta, entrada.citas(), Set.of(), Set.of(), false, false, false,
                List.of(new EvaluadorRespuesta.Veredicto("Uno", "respaldada", "x", "leve"))));
        assertThat(informe.preguntas()).singleElement().satisfies(resultado -> {
            assertThat(resultado.acierto()).isEqualTo(directo.acierto());
            assertThat(resultado.motivos()).isEqualTo(directo.motivos());
        });
        assertThat(Files.exists(Path.of("target", "evaluacion", "rejuzgar.md"))).isTrue();
        assertThat(Files.exists(Path.of("target", "evaluacion", "rejuzgar.json"))).isTrue();
    }

    @Test
    void leeEntradasAnterioresSinLosCamposNuevosYConservaLaEvidenciaDelFallo() throws Exception {
        ConjuntoPreguntas.Pregunta q01 = conjunto.preguntas().stream()
                .filter(p -> p.id().equals("Q01")).findFirst().orElseThrow();
        ConjuntoPreguntas.Pregunta q30 = conjunto.preguntas().stream()
                .filter(p -> p.id().equals("Q30")).findFirst().orElseThrow();
        Path archivo = Path.of("target", "evaluacion", "prueba-rejuzgar-entradas-antiguas.json");
        Files.createDirectories(archivo.getParent());
        // Formato anterior: sin codigoFalloModelo, motivoFinModelo ni salidaModelo.
        Files.writeString(archivo, """
                {"entradas":[
                  {"id":"Q01","datos":{"frases":[]},"estado":"SIN_INFORMACION","citas":[],"citasNoVigentes":[],
                   "herramientas":[],"abstencion":true,"motivoEscalamiento":null,"respuesta":"","posiciones":[]},
                  {"id":"Q30","datos":{"frases":[]},"estado":"FALLO_MODELO","citas":[],"citasNoVigentes":[],
                   "herramientas":[],"abstencion":false,"motivoEscalamiento":null,"respuesta":"","posiciones":[],
                   "codigoFalloModelo":"refusal","motivoFinModelo":"refusal","salidaModelo":"No puedo ayudar."}
                ]}
                """);
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> {
            throw new AssertionError("No debe llamar al juez");
        });

        InformeEvaluacion informe = RejuzgarEvaluacion.ejecutar(
                archivo, conjunto, List.of(q01, q30), configuracion, new JuezEvaluacion(medidor, configuracion, true),
                medidor, BigDecimal.TEN, false, true);

        assertThat(informe.preguntas().get(0).motivoFinModelo()).isNull();
        assertThat(informe.preguntas().get(0).salidaModelo()).isNull();
        assertThat(informe.preguntas().get(1).motivos())
                .containsExactly("Error de corrida (refusal): el modelo no produjo una respuesta evaluable");
        assertThat(informe.preguntas().get(1).motivoFinModelo()).isEqualTo("refusal");
        assertThat(informe.preguntas().get(1).salidaModelo()).isEqualTo("No puedo ayudar.");
    }

    @Test
    void lasEntradasSinFalloNoGuardanLosCamposNuevos() throws Exception {
        Path archivo = Path.of("target", "evaluacion", "prueba-rejuzgar-entradas-sin-fallo.json");
        RejuzgarEvaluacion.guardar(archivo, List.of(new RejuzgarEvaluacion.Entrada(
                "Q01", Map.of(), "CON_FUENTES", Set.of(), Set.of(), Set.of(), false, null, "Uno", List.of(),
                null, null, null)));

        assertThat(Files.readString(archivo))
                .doesNotContain("codigoFalloModelo").doesNotContain("motivoFinModelo").doesNotContain("salidaModelo");
    }

    @Test
    void laConfiguracionDeRejuzgarNoCargaMongoDb() {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(RejuzgarSpringConfig.class)
                .web(WebApplicationType.NONE)
                .properties("spring.ai.anthropic.api-key=prueba", "spring.main.banner-mode=off")
                .run()) {
            assertThat(context.getBean(ChatModelMedidor.class)).isNotNull();
            assertThat(context.getBeanNamesForType(MongoTemplate.class)).isEmpty();
        }
    }

    @Test
    void rejuzgarSinArchivoFallaConUnMensajeClaro() {
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> {
            throw new AssertionError("No debe llamar al juez");
        });
        JuezEvaluacion juez = new JuezEvaluacion(medidor, configuracion, true);
        Path inexistente = Path.of("target", "evaluacion", "archivo-inexistente-rejuzgar.json");
        assertThatThrownBy(() -> RejuzgarEvaluacion.ejecutar(
                inexistente, conjunto, List.of(), configuracion, juez, medidor,
                BigDecimal.TEN, false, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Falta")
                .hasMessageContaining("modo real");
    }
}

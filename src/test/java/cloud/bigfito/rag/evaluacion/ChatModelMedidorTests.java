package cloud.bigfito.rag.evaluacion;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El medidor recuerda la salida de la última llamada sin llamar a ningún modelo real. */
class ChatModelMedidorTests {

    @Test
    void recuerdaElMotivoDeFinYRecortaElTexto() {
        String largo = "x".repeat(800);
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> respuesta(largo, "refusal"));
        ChatModelMedidor.Tokens antes = medidor.snapshot();

        medidor.call(new Prompt("pregunta"));

        ChatModelMedidor.Salida salida = medidor.ultimaSalidaDesde(antes);
        assertThat(salida.motivoFin()).isEqualTo("refusal");
        assertThat(salida.texto()).hasSize(ChatModelMedidor.MAXIMO_TEXTO_SALIDA).endsWith("…");
        assertThat(medidor.entre(antes).llamadas()).isEqualTo(1);
    }

    @Test
    void unTextoCortoSeConservaCompleto() {
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> respuesta("No puedo ayudar con eso.", "refusal"));
        ChatModelMedidor.Tokens antes = medidor.snapshot();

        medidor.call(new Prompt("pregunta"));

        assertThat(medidor.ultimaSalidaDesde(antes))
                .isEqualTo(new ChatModelMedidor.Salida("refusal", "No puedo ayudar con eso."));
    }

    @Test
    void toleraRespuestaNulaSinResultadosOSinMetadatos() {
        assertThat(ChatModelMedidor.salida(null)).isEqualTo(new ChatModelMedidor.Salida(null, null));
        assertThat(ChatModelMedidor.salida(new ChatResponse(List.of())))
                .isEqualTo(new ChatModelMedidor.Salida(null, null));
        assertThat(ChatModelMedidor.salida(new ChatResponse(List.of(new Generation(new AssistantMessage("Hola"))))))
                .isEqualTo(new ChatModelMedidor.Salida(null, "Hola"));
        assertThat(ChatModelMedidor.salida(new ChatResponse(List.of(new Generation(
                new AssistantMessage(" "), ChatGenerationMetadata.builder().finishReason("end_turn").build())))))
                .isEqualTo(new ChatModelMedidor.Salida("end_turn", null));

        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> null);
        ChatModelMedidor.Tokens antes = medidor.snapshot();
        assertThat(medidor.call(new Prompt("pregunta"))).isNull();
        assertThat(medidor.ultimaSalidaDesde(antes)).isEqualTo(new ChatModelMedidor.Salida(null, null));
    }

    @Test
    void sinLlamadasDesdeElInicioDelCasoNoDevuelveLaSalidaDeOtroCaso() {
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> respuesta("caso anterior", "end_turn"));
        medidor.call(new Prompt("pregunta anterior"));
        ChatModelMedidor.Tokens antes = medidor.snapshot();

        assertThat(medidor.ultimaSalidaDesde(antes)).isNull();
    }

    @Test
    void unaLlamadaQueFallaNoDejaLaSalidaAnterior() {
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> {
            if (prompt.getContents().contains("falla")) {
                throw new IllegalStateException("sin conexión");
            }
            return respuesta("anterior", "end_turn");
        });
        medidor.call(new Prompt("bien"));
        ChatModelMedidor.Tokens antes = medidor.snapshot();

        assertThatThrownBy(() -> medidor.call(new Prompt("falla"))).isInstanceOf(IllegalStateException.class);

        assertThat(medidor.ultimaSalidaDesde(antes)).isEqualTo(new ChatModelMedidor.Salida(null, null));
    }

    @Test
    void leerAntesDelJuezConservaLaSalidaDelCopiloto() {
        Deque<ChatResponse> respuestas = new ArrayDeque<>(List.of(
                respuesta("", "refusal"), respuesta("{\"veredictos\":[]}", "end_turn")));
        ChatModelMedidor medidor = new ChatModelMedidor(prompt -> respuestas.pop());
        ChatModelMedidor.Tokens antes = medidor.snapshot();

        medidor.call(new Prompt("copiloto"));
        ChatModelMedidor.Salida copiloto = medidor.ultimaSalidaDesde(antes);
        medidor.call(new Prompt("juez"));

        assertThat(copiloto).isEqualTo(new ChatModelMedidor.Salida("refusal", null));
        assertThat(medidor.ultimaSalidaDesde(antes).motivoFin()).isEqualTo("end_turn");
    }

    private static ChatResponse respuesta(String texto, String motivoFin) {
        return new ChatResponse(List.of(new Generation(
                new AssistantMessage(texto), ChatGenerationMetadata.builder().finishReason(motivoFin).build())));
    }
}

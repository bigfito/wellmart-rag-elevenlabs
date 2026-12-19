package cloud.bigfito.rag.service.copiloto;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import cloud.bigfito.rag.config.copiloto.CopilotoAiConfig;
import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.model.copiloto.MotivoEscalamiento;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import com.anthropic.models.messages.OutputConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.tool.annotation.Tool;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EsquemaRespuestaTests {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void elEsquemaEsPlanoCerradoYContieneLosEnums() {
        assertThat(EsquemaRespuesta.JSON).doesNotContain("$ref", "$defs");
        JsonNode raiz = json.readTree(EsquemaRespuesta.JSON);
        validarObjetos(raiz);

        Set<String> tipos = valoresTexto(raiz.at("/properties/respuestaDirecta/items/properties/tipo/enum"));
        for (TipoFrase tipo : TipoFrase.values()) {
            assertThat(tipos).contains(tipo.name());
        }
        JsonNode motivos = raiz.at("/properties/motivoEscalamiento/anyOf/0/enum");
        Set<String> codigos = valoresTexto(motivos);
        for (MotivoEscalamiento motivo : MotivoEscalamiento.values()) {
            assertThat(codigos).contains(motivo.codigo());
        }
        assertThat(motivos).noneMatch(JsonNode::isNull);
    }

    @Test
    void elEsquemaSoloSeAgregaAlCopilotoYConservaLasOpciones() {
        AnthropicChatOptions iniciales = AnthropicChatOptions.builder()
                .model("claude-opus-5-5").maxTokens(321).build();
        ChatModel modelo = mock(ChatModel.class);
        when(modelo.getOptions()).thenReturn(iniciales);
        when(modelo.call(any(Prompt.class))).thenReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage("{}")))));
        ChatClient cliente = cliente(modelo, 4);
        AnthropicChatOptions opcionesTurno =
                CopilotoService.opcionesParaEsquema(iniciales, propiedades());

        ChatClient.ChatClientRequestSpec solicitud = cliente.prompt()
                .user("Consulta" + CopilotoService.formatoDeSalida(opcionesTurno != null, "FORMATO"))
                .tools(new HerramientaPrueba());
        CopilotoService.configurarEsquema(solicitud, opcionesTurno);
        solicitud.call().chatResponse();
        cliente.prompt().user("Resume").call().chatResponse();

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        org.mockito.Mockito.verify(modelo, org.mockito.Mockito.times(2)).call(captor.capture());
        AnthropicChatOptions opciones = (AnthropicChatOptions) captor.getAllValues().getFirst().getOptions();
        assertThat(json.readTree(opciones.getOutputSchema())).isEqualTo(json.readTree(EsquemaRespuesta.JSON));
        assertThat(opciones.getOutputConfig().effort()).contains(OutputConfig.Effort.LOW);
        assertThat(opciones.getTimeout()).isEqualTo(Duration.ofSeconds(17));
        assertThat(opciones.getModel()).isEqualTo("claude-opus-5-5");
        assertThat(opciones.getMaxTokens()).isEqualTo(321);
        assertThat(opciones.getToolCallbacks()).hasSize(1);
        assertThat(captor.getAllValues().getFirst().getUserMessage().getText())
                .isEqualTo("Consulta")
                .doesNotContain("FORMATO");
        AnthropicChatOptions opcionesResumen =
                (AnthropicChatOptions) captor.getAllValues().get(1).getOptions();
        assertThat(opcionesResumen.getOutputSchema()).isNull();
    }

    @Test
    void unModeloNoAnthropicConservaElFormatoYNoRecibeEsquema() {
        ChatModel modelo = mock(ChatModel.class);
        org.springframework.ai.chat.prompt.ChatOptions iniciales =
                org.springframework.ai.chat.prompt.ChatOptions.builder().build();
        when(modelo.getOptions()).thenReturn(iniciales);
        when(modelo.call(any(Prompt.class))).thenReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage("{}")))));
        ChatClient cliente = cliente(modelo, 4);

        ChatClient.ChatClientRequestSpec solicitud = cliente.prompt()
                .user("Consulta" + CopilotoService.formatoDeSalida(false, "FORMATO"));
        CopilotoService.configurarEsquema(
                solicitud, CopilotoService.opcionesParaEsquema(iniciales, propiedades()));
        solicitud.call().chatResponse();

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        org.mockito.Mockito.verify(modelo).call(captor.capture());
        assertThat(captor.getValue().getOptions()).isNotInstanceOf(AnthropicChatOptions.class);
        assertThat(captor.getValue().getUserMessage().getText()).endsWith("FORMATO");
    }

    @Test
    void elEsquemaPorPeticionConservaElTopeDeHerramientas() {
        AnthropicChatOptions iniciales = AnthropicChatOptions.builder().build();
        AtomicInteger llamadas = new AtomicInteger();
        ChatModel modelo = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                AssistantMessage.ToolCall llamada = new AssistantMessage.ToolCall(
                        "llamada-" + llamadas.incrementAndGet(), "function", "consultar", "{}");
                ChatGenerationMetadata metadata = ChatGenerationMetadata.builder()
                        .finishReason("tool_calls").finishReasonCategory(FinishReasonCategory.COMPLETED).build();
                return new ChatResponse(List.of(new Generation(
                        AssistantMessage.builder().content("").toolCalls(List.of(llamada)).build(), metadata)));
            }

            @Override
            public org.springframework.ai.chat.prompt.ChatOptions getOptions() {
                return iniciales;
            }
        };
        ChatClient cliente = cliente(modelo, 4);
        ChatClient.ChatClientRequestSpec solicitud = cliente.prompt().user("Consulta")
                .tools(new HerramientaPrueba());
        CopilotoService.configurarEsquema(
                solicitud, CopilotoService.opcionesParaEsquema(iniciales, propiedades()));

        ChatResponse respuesta = solicitud.call().chatResponse();

        assertThat(respuesta.getResult().getMetadata().getFinishReason())
                .isEqualTo(org.springframework.ai.model.tool.ToolCallLimitExceededException.FINISH_REASON);
        assertThat(llamadas).hasValueLessThanOrEqualTo(5);
    }

    private static ChatClient cliente(ChatModel modelo, int tope) {
        return new CopilotoAiConfig().copilotoChatClient(modelo, propiedades(), tope);
    }

    private static CopilotoProperties propiedades() {
        CopilotoProperties properties = mock(CopilotoProperties.class);
        when(properties.esfuerzo()).thenReturn("low");
        when(properties.tiempoMaximo()).thenReturn(Duration.ofSeconds(17));
        return properties;
    }

    @Test
    void unJsonQueCumpleElEsquemaSeConvierte() {
        String texto = """
                {"informacionSuficiente":true,"respuestaDirecta":[{
                "texto":"Prefieres la tienda.","tipo":"MEMORIA","fuenteId":"memoria:M1","citaTextual":null}],
                "detalles":[],"condiciones":[],"explicacion":null,"propuestaMemoria":null,
                "motivoEscalamiento":"cargo_desconocido"}
                """;
        SalidaModelo salida = new BeanOutputConverter<>(SalidaModelo.class).convert(texto);
        assertThat(salida.respuestaDirecta()).singleElement().satisfies(frase -> {
            assertThat(frase.tipo()).isEqualTo(TipoFrase.MEMORIA);
            assertThat(frase.citaTextual()).isNull();
        });
        assertThat(salida.motivoEscalamiento()).isEqualTo("cargo_desconocido");
    }

    @Test
    void unJsonConFraseConversacionSeConvierte() {
        String texto = """
                {"informacionSuficiente":true,"respuestaDirecta":[{
                "texto":"Me preguntaste por el plazo de devolución.","tipo":"CONVERSACION","fuenteId":null,"citaTextual":null}],
                "detalles":[],"condiciones":[],"explicacion":null,"propuestaMemoria":null,
                "motivoEscalamiento":null}
                """;
        SalidaModelo salida = new BeanOutputConverter<>(SalidaModelo.class).convert(texto);
        assertThat(salida.respuestaDirecta()).singleElement().satisfies(frase -> {
            assertThat(frase.tipo()).isEqualTo(TipoFrase.CONVERSACION);
            assertThat(frase.fuenteId()).isNull();
            assertThat(frase.citaTextual()).isNull();
        });
    }

    private void validarObjetos(JsonNode nodo) {
        if (nodo.has("enum")) {
            assertThat(nodo.path("type").isArray()).isFalse();
        }
        if (esObjeto(nodo)) {
            assertThat(nodo.path("additionalProperties").asBoolean()).isFalse();
            Set<String> campos = new HashSet<>();
            nodo.path("properties").properties().forEach(entrada -> campos.add(entrada.getKey()));
            Set<String> requeridos = new HashSet<>();
            nodo.path("required").forEach(campo -> requeridos.add(campo.asString()));
            assertThat(requeridos).isEqualTo(campos);
        }
        nodo.properties().forEach(entrada -> validarObjetos(entrada.getValue()));
        if (nodo.isArray()) {
            nodo.forEach(this::validarObjetos);
        }
    }

    private static boolean esObjeto(JsonNode nodo) {
        JsonNode tipo = nodo.path("type");
        if (tipo.isArray()) {
            for (JsonNode valor : tipo) {
                if ("object".equals(valor.asString())) {
                    return true;
                }
            }
        }
        return tipo.isTextual() && "object".equals(tipo.asString());
    }

    private static Set<String> valoresTexto(JsonNode valores) {
        Set<String> resultado = new HashSet<>();
        valores.forEach(valor -> {
            if (valor.isTextual()) {
                resultado.add(valor.asString());
            }
        });
        return resultado;
    }

    static class HerramientaPrueba {
        @Tool(name = "consultar", description = "Consulta de prueba")
        public String consultar() {
            return "ok";
        }
    }
}

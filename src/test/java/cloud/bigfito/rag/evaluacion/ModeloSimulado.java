package cloud.bigfito.rag.evaluacion;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.service.copiloto.SalidaModelo;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Copiloto y juez deterministas para recorrer el flujo sin consumir Anthropic. */
public final class ModeloSimulado implements ChatModel {

    public static final String MARCA_JUEZ = "RF41_JUEZ";
    private static final ThreadLocal<ConjuntoPreguntas.Pregunta> ACTUAL = new ThreadLocal<>();
    private static final ThreadLocal<Set<String>> HERRAMIENTAS_EMITIDAS = ThreadLocal.withInitial(HashSet::new);

    private final MongoTemplate mongoTemplate;
    private final JsonMapper json = JsonMapper.builder().build();

    public ModeloSimulado(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public static void usar(ConjuntoPreguntas.Pregunta pregunta) {
        ACTUAL.set(pregunta);
        HERRAMIENTAS_EMITIDAS.get().clear();
    }

    public static void limpiar() {
        ACTUAL.remove();
        HERRAMIENTAS_EMITIDAS.remove();
    }

    @Override
    public ChatOptions getOptions() {
        return ToolCallingChatOptions.builder().build();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        if (prompt.getContents().contains(MARCA_JUEZ)) {
            JsonNode datos = json.readTree(prompt.getUserMessage().getText());
            List<java.util.Map<String, Object>> veredictos = new ArrayList<>();
            for (JsonNode frase : datos.path("frases")) {
                veredictos.add(java.util.Map.of(
                        "frase", frase.path("texto").asString(),
                        "veredicto", "respaldada",
                        "motivo", "Veredicto simulado coherente con los datos proporcionados"
                ));
            }
            return respuesta(json.writeValueAsString(java.util.Map.of("veredictos", veredictos)));
        }
        ConjuntoPreguntas.Pregunta pregunta = ACTUAL.get();
        if (pregunta == null) {
            throw new IllegalStateException("No se indicó la pregunta simulada actual.");
        }
        if (!pregunta.herramientasEsperadas().isEmpty() && HERRAMIENTAS_EMITIDAS.get().add(pregunta.id())) {
            return llamadaHerramienta(pregunta);
        }

        List<SalidaModelo.FraseModelo> frases = new ArrayList<>();
        for (String fuente : pregunta.fuentes()) {
            if (fuente.startsWith("memoria:")) {
                String contenido = pregunta.memorias().stream()
                        .filter(memoria -> fuente.equals("memoria:" + memoria.id()))
                        .findFirst().orElseThrow().contenido();
                frases.add(new SalidaModelo.FraseModelo(contenido, TipoFrase.MEMORIA, "memoria:M1", ""));
            } else if (fuente.startsWith("pedido:") || fuente.startsWith("producto:")) {
                frases.add(new SalidaModelo.FraseModelo(textoDato(pregunta), TipoFrase.DATO, fuente, ""));
            } else {
                frases.add(new SalidaModelo.FraseModelo(
                        textoPolitica(pregunta), TipoFrase.FUENTE, fuente, citaDocumental(fuente)
                ));
            }
        }
        SalidaModelo salida = frases.isEmpty()
                ? new SalidaModelo(false, List.of(), List.of(), List.of(), pregunta.respuestaEsperada(),
                        null, pregunta.motivoEscalamiento())
                : new SalidaModelo(true, frases, List.of(), List.of(), null, null, pregunta.motivoEscalamiento());
        return respuesta(json.writeValueAsString(salida));
    }

    private ChatResponse llamadaHerramienta(ConjuntoPreguntas.Pregunta pregunta) {
        String herramienta = pregunta.herramientasEsperadas().getFirst();
        String argumentos = switch (herramienta) {
            case "detalle_pedido" -> json.writeValueAsString(java.util.Map.of("folio", folio(pregunta)));
            case "precio_producto" -> json.writeValueAsString(java.util.Map.of("sku", sku(pregunta), "pais", "MX"));
            case "catalogo_productos" -> json.writeValueAsString(java.util.Map.of("pais", "MX"));
            default -> throw new IllegalStateException("Herramienta simulada desconocida: " + herramienta);
        };
        AssistantMessage mensaje = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "eval-" + UUID.randomUUID(), "function", herramienta, argumentos
                )))
                .build();
        ChatGenerationMetadata metadata = ChatGenerationMetadata.builder()
                .finishReason("tool_calls")
                .finishReasonCategory(FinishReasonCategory.COMPLETED)
                .build();
        return new ChatResponse(List.of(new Generation(mensaje, metadata)));
    }

    private ChatResponse respuesta(String texto) {
        ChatGenerationMetadata metadata = ChatGenerationMetadata.builder()
                .finishReason("end_turn")
                .finishReasonCategory(FinishReasonCategory.COMPLETED)
                .build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(texto), metadata)));
    }

    private String citaDocumental(String id) {
        String coleccion = id.startsWith("FAQ-") ? "faq" : "policy";
        Document documento = mongoTemplate.getCollection(coleccion).find(Filters.eq("_id", id)).first();
        if (documento == null) {
            return "Fuente no encontrada";
        }
        return documento.getString("content").lines()
                .filter(linea -> linea.strip().length() > 30)
                .reduce((primera, ultima) -> ultima)
                .orElse(documento.getString("content"));
    }

    private static String textoDato(ConjuntoPreguntas.Pregunta pregunta) {
        return switch (pregunta.id()) {
            case "Q10" -> "El pedido WM-0001 está recibido y todavía no tiene guía.";
            case "Q11" -> "El pedido WM-0004 está enviado con Andes Express y guía AE-44021.";
            case "Q12" -> "El pedido WM-0005 está listo para recoger en Wellmart Salamanca.";
            case "Q13" -> "El precio de WM-CC-2402 en México es 349.00 MXN.";
            case "Q14" -> "El pedido WM-0016 está enviado con Centro Envíos y guía CE-1016.";
            case "Q15" -> "El pedido WM-0010 figura entregado.";
            case "Q16" -> "El pedido WM-0009 figura devuelto.";
            case "Q17" -> "El pedido WM-0007 está cancelado y su pago estaba pendiente.";
            case "Q18" -> "WM-0008 tiene una unidad ya reembolsada por 349.00 MXN.";
            case "Q19" -> "La guía de WM-0016 es CE-1016.";
            default -> pregunta.respuestaEsperada();
        };
    }

    private static String textoPolitica(ConjuntoPreguntas.Pregunta pregunta) {
        return switch (pregunta.id()) {
            case "Q14" -> "Puedes reportar el retraso para abrir un rastreo prioritario, con investigación máxima de 5 días hábiles.";
            case "Q15" -> "Los artículos elegibles se pueden devolver dentro de los 30 días naturales siguientes a la entrega.";
            case "Q16" -> "En una devolución por cambio de opinión no se reembolsa el costo de envío original.";
            case "Q17" -> "Si el pago seguía pendiente, la cancelación no genera retención ni cargo.";
            case "Q18" -> "Por cada unidad defectuosa se reembolsa su importe neto; el ajuste del envío inicial se escala cuando todas resultaron afectadas y se solicita recuperarlo.";
            default -> pregunta.respuestaEsperada();
        };
    }

    private static String folio(ConjuntoPreguntas.Pregunta pregunta) {
        return pregunta.fuentes().stream().filter(f -> f.startsWith("pedido:WM-")).findFirst()
                .or(() -> pregunta.fuentesNoPermitidas().stream().filter(f -> f.startsWith("pedido:WM-")).findFirst())
                .map(f -> f.substring("pedido:".length()))
                .orElseThrow();
    }

    private static String sku(ConjuntoPreguntas.Pregunta pregunta) {
        return pregunta.fuentes().stream().filter(f -> f.startsWith("producto:WM-")).findFirst()
                .map(f -> f.substring("producto:".length()))
                .orElse("WM-CC-2402");
    }
}

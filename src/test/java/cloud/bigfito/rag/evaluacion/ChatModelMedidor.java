package cloud.bigfito.rag.evaluacion;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Envuelve el ChatModel de prueba, suma los tokens reales informados por el proveedor y recuerda
 * el motivo de fin y el texto de la última llamada como evidencia de los fallos del modelo.
 */
public final class ChatModelMedidor implements ChatModel {

    static final int MAXIMO_TEXTO_SALIDA = 500;

    public record Tokens(long entrada, long salida, long llamadas) {
        public Tokens sumar(Tokens otro) {
            return new Tokens(entrada + otro.entrada, salida + otro.salida, llamadas + otro.llamadas);
        }
    }

    /** Motivo de fin y texto recortado de una llamada; cualquiera de los dos puede ser nulo. */
    public record Salida(String motivoFin, String texto) {
    }

    private final ChatModel delegate;
    private final ChatOptions options;
    private long entrada;
    private long salida;
    private long llamadas;
    private Salida ultimaSalida;

    public ChatModelMedidor(ChatModel delegate) {
        this(delegate, delegate.getOptions());
    }

    public ChatModelMedidor(ChatModel delegate, ChatOptions options) {
        this.delegate = delegate;
        this.options = options;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        llamadas++;
        ultimaSalida = new Salida(null, null);
        ChatResponse respuesta = delegate.call(prompt);
        if (respuesta != null && respuesta.getMetadata() != null) {
            Usage uso = respuesta.getMetadata().getUsage();
            if (uso != null) {
                entrada += uso.getPromptTokens() == null ? 0 : uso.getPromptTokens();
                salida += uso.getCompletionTokens() == null ? 0 : uso.getCompletionTokens();
            }
        }
        ultimaSalida = salida(respuesta);
        return respuesta;
    }

    @Override
    public ChatOptions getOptions() {
        return options;
    }

    public Tokens snapshot() {
        return new Tokens(entrada, salida, llamadas);
    }

    public Tokens entre(Tokens inicio) {
        return new Tokens(entrada - inicio.entrada, salida - inicio.salida, llamadas - inicio.llamadas);
    }

    /** Salida de la última llamada hecha después de {@code inicio}, o nulo si no hubo ninguna. */
    public Salida ultimaSalidaDesde(Tokens inicio) {
        return llamadas > inicio.llamadas ? ultimaSalida : null;
    }

    static Salida salida(ChatResponse respuesta) {
        Generation resultado = respuesta == null ? null : respuesta.getResult();
        if (resultado == null) {
            return new Salida(null, null);
        }
        String motivoFin = resultado.getMetadata() == null ? null : resultado.getMetadata().getFinishReason();
        String texto = resultado.getOutput() == null ? null : resultado.getOutput().getText();
        return new Salida(vacioComoNulo(motivoFin), recortar(vacioComoNulo(texto)));
    }

    private static String vacioComoNulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    private static String recortar(String texto) {
        return texto == null || texto.length() <= MAXIMO_TEXTO_SALIDA
                ? texto : texto.substring(0, MAXIMO_TEXTO_SALIDA - 1) + "…";
    }
}

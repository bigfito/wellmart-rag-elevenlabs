package cloud.bigfito.rag.service.copiloto;

import java.util.LinkedHashSet;
import java.util.List;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.memoriacliente.FiltroPrivacidadMemoria;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * RF-52 y RF-53. Convierte la salida de conexión y los eventos antiguos en texto para el operador.
 * Solo las frases de enlace son admisibles fuera de un turno verificado.
 */
public enum MensajeConexion {

    SALUDO(5, "Hola, soy Copiloto ROC, el agente de IA de Wellmart. ¿En qué puedo ayudarte?"),
    DESPEDIDA(3, "Gracias por la conversación. La sesión del agente termina aquí.");

    private static final Logger log = LoggerFactory.getLogger(MensajeConexion.class);
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .build();
    private static final Pattern BLOQUE = Pattern.compile(
            "(?is)(```|~~~)(json|text|plaintext)?\\s*(.*?)\\s*\\1");
    private static final Pattern TECNICO = Pattern.compile(
            "(?iu)[{}\\[\\]`~<>_\\\\\"@#*=\\p{N}\\p{Sc}]|\\b(?:json|respuestaDirecta|fuenteId|citaTextual|"
            + "informacionSuficiente|propuestaMemoria|motivoEscalamiento|system|assistant|tool|"
            + "instrucciones|true|false|null)\\b|\\b(?:tipo|texto|detalles|condiciones|explicacion|herramientas?)\\s*:");
    private static final Pattern FIN_FRASE = Pattern.compile("[.?!…]+(?:\\s+|$)");

    private final int maxFrases;
    private final String respaldo;

    MensajeConexion(int maxFrases, String respaldo) {
        this.maxFrases = maxFrases;
        this.respaldo = respaldo;
    }

    /** Mensaje local sin datos de la conversación ni suposiciones sobre el cliente. */
    public String respaldo() {
        return respaldo(Mensajes.idioma());
    }

    public String respaldo(Locale locale) {
        if (locale == null || !"en".equals(locale.getLanguage())) return respaldo;
        return this == SALUDO
                ? "Hello, I’m Copiloto ROC, Wellmart’s AI agent. How can I help you?"
                : "Thank you for the conversation. This session is now ending.";
    }

    /** Un saludo inválido permite reintentar la conexión. La despedida nunca impide cerrar. */
    public String validar(@Nullable String salida) {
        return validar(salida, Mensajes.idioma());
    }

    public String validar(@Nullable String salida, Locale locale) {
        if (this == DESPEDIDA) {
            return normalizar(salida).orElseGet(() -> respaldo(locale));
        }
        return normalizar(salida).orElseThrow(
                () -> new IllegalStateException("El modelo no devolvió un saludo utilizable."));
    }

    /** Una conversación existente conserva su estado aunque el mensaje antiguo sea irrecuperable. */
    public String leer(@Nullable String salida) {
        return normalizar(salida).orElseGet(this::respaldo);
    }

    private Optional<String> normalizar(@Nullable String salida) {
        if (salida == null || salida.isBlank()) {
            return Optional.empty();
        }
        String texto = salida.strip();
        var bloque = BLOQUE.matcher(texto);
        if (bloque.matches()) {
            texto = bloque.group(3).strip();
            if ("json".equalsIgnoreCase(bloque.group(2)) && !texto.startsWith("{")) {
                return Optional.empty();
            }
        }
        if (texto.startsWith("{")) {
            try {
                texto = extraerEnlaces(JSON.readTree(texto));
            } catch (JacksonException ex) {
                log.debug("Formato ilegible en mensaje de conexión ({}).", ex.getClass().getSimpleName());
                return Optional.empty();
            }
        }
        if (texto.codePoints().noneMatch(Character::isLetter)
                || TECNICO.matcher(texto).find()
                || FIN_FRASE.matcher(texto).results().count() > maxFrases
                || (this == DESPEDIDA && (texto.contains("¿") || texto.contains("?")))
                || FiltroPrivacidadMemoria.motivoDeRechazo(texto, List.of()).isPresent()) {
            return Optional.empty();
        }
        return Optional.of(texto);
    }

    private static String extraerEnlaces(JsonNode raiz) {
        if (!raiz.path("respuestaDirecta").isArray() || raiz.path("respuestaDirecta").isEmpty()) {
            return "";
        }
        var frases = new LinkedHashSet<String>();
        for (String campo : List.of("respuestaDirecta", "detalles", "condiciones")) {
            JsonNode lista = raiz.path(campo);
            if (lista.isMissingNode()) {
                continue;
            }
            if (!lista.isArray()) {
                return "";
            }
            for (JsonNode frase : lista) {
                JsonNode texto = frase.path("texto");
                JsonNode tipo = frase.path("tipo");
                if (!tipo.isTextual() || !"ENLACE".equals(tipo.asString())
                        || !texto.isTextual() || texto.asString().isBlank()) {
                    return "";
                }
                frases.add(texto.asString().strip());
            }
        }
        return String.join(" ", frases);
    }
}

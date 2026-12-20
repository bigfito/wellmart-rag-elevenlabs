package cloud.bigfito.rag.service.memoria;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.memoriacliente.FiltroPrivacidadMemoria;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionSummarizer;
import org.springframework.ai.session.compaction.SummaryRequest;

/**
 * Resumen local de los turnos que la compactación de ventana cubre (RF-55): se construye en
 * código, sin llamadas al modelo, sin búsqueda ni vectores sobre los mensajes y sin tocar los
 * eventos originales. Conserva la primera pregunta en su posición real —con su respuesta
 * verificada, o la nota de que no la tuvo— y una lista acotada de los turnos cubiertos más
 * recientes, sin datos personales (tampoco el nombre del cliente). Si la construcción
 * falla, devuelve vacío: la compactación no escribe nada y la conversación continúa con los
 * mensajes recientes. No mezcla memorias del cliente: solo lee preguntas y respuestas de la
 * conversación activa.
 */
public class ResumenLocalConversacion implements CompactionSummarizer {

    static final int MAX_CARACTERES_RESUMEN = 1800;
    static final int MAX_PARES_RECIENTES = 8;
    static final int MAX_CARACTERES_POR_TEXTO = 160;

    private static boolean ingles() {
        return java.util.Locale.ENGLISH.equals(Mensajes.idioma());
    }

    private static final String PRIMERA_EN = "First operator question: ";
    private static final String PAR_EN = "- Operator: ";
    private static final String PREFIJO_PRIMERA = "Primera pregunta del operador: ";
    private static final String PREFIJO_PAR = "- Operador: ";
    /**
     * Rótulo de identidad por su significado: una palabra de identidad (nombre, cliente, titular,
     * usuario…) con calificadores opcionales (completo, y apellidos, del cliente, identificado…)
     * seguida de separador y valor. El valor puede empezar por cualquier carácter, con comillas
     * y espacios («Nombre completo: X», «Nombre y apellidos: X», «Cliente: “X”»). Los rótulos de
     * producto («nombre del producto: …») no son de identidad y se conservan.
     */
    private static final java.util.regex.Pattern ROTULO_IDENTIDAD = java.util.regex.Pattern.compile(
            "\\b(?:nombres?|apellidos?|client[ea]s?|titular(?:es)?|usuari[oa]s?"
            + "|operador(?:es|as?)?|comprador(?:es|as?)?|personas?|se[nñ]or(?:es|as?)?|sr\\.?|sra\\.?)\\b"
            + "(?:\\s+(?:complet[oa]s?|y|apellidos?|del|de|la|el|los|las|client[ea]s?|identificad[oa]s?"
            + "|registrad[oa]s?|titular(?:es)?|nombres?|legal(?:es)?|real(?:es)?|patern[oa]s?|matern[oa]s?))*"
            + "\\s*[:=|\\p{Pd}−∣│]+\\s*\\S",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE
                    | java.util.regex.Pattern.UNICODE_CHARACTER_CLASS);
    /**
     * Introducciones de nombre con sujeto personal o fórmula propia, con puntuación y comillas
     * opcionales y cualquier escritura («El cliente es X», «se llama: x», «me llamo X»,
     * «a nombre de X», «soy X» salvo la identidad del agente). Las preguntas inocuas sobre
     * productos («¿cómo se llama el producto?») no son introducciones de identidad.
     */
    private static final java.util.regex.Pattern NOMBRE_INTRODUCIDO = java.util.regex.Pattern.compile(
            // «El nombre del cliente es X», con cualquier escritura.
            "\\bnombre\\s+(?:del|de\\s+la|de\\s+el)\\s+(?:cliente|clienta|operador|operadora|usuario|usuaria|titular)\\s+es\\b"
            // Sujeto personal + cópula o introducción, con puntuación y comillas opcionales.
            + "|\\b(?:el|la|un|una|este|esta|ese|esa|mi|tu|su|nuestro|nuestra)\\s+"
            + "(?:cliente|clienta|operador|operadora|usuario|usuaria|persona|se[nñ]or|se[nñ]ora|sr\\.?|sra\\.?|titular|comprador|compradora)\\s*[:;,\\-\u2013\u2014]?\\s*"
            + "(?:es|se\\s+llama|se\\s+apellida|llamad[oa]|de\\s+nombre)\\s*[:;,\\-\u2013\u2014]?\\s*[\"'\u00ab\u00bb\u201c\u201d\u2018\u2019]?\\s*\\S"
            // Fórmulas de nombre propio; «soy» excluye la identidad del agente.
            + "|\\b(?:me\\s+llamo|mi\\s+nombre\\s+es|su\\s+nombre\\s+es|a\\s+nombre\\s+de)\\s*[:;,\\-\u2013\u2014]?\\s*[\"'\u00ab\u00bb\u201c\u201d\u2018\u2019]?\\s*\\S"
            + "|\\bsoy\\s+(?!(?i:copiloto|el\\s+agente|la\\s+agente|una?\\s+(?:ia|inteligencia|agente)))[\"'\u00ab\u00bb\u201c\u201d\u2018\u2019]?\\s*\\S"
            // «se llama: X» con dos puntos es un rótulo: cualquier escritura.
            + "|\\bse\\s+llama\\s*[:=\\-\u2013\u2014]\\s*[\"'\u00ab\u00bb\u201c\u201d\u2018\u2019]?\\s*\\S",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE
                    | java.util.regex.Pattern.UNICODE_CHARACTER_CLASS);
    /** Tras «se llama»/«soy» sin sujeto ni rótulo, solo un nombre con mayúscula inicial cuenta. */
    private static final java.util.regex.Pattern NOMBRE_TRAS_SE_LLAMA = java.util.regex.Pattern.compile(
            "(?i:\\b(?:se\\s+llama|el\\s+nombre\\s+(?:del|de\\s+la)\\s+"
            + "(?:cliente|clienta|operador|operadora)\\s+es))\\s*[:;,\\-\u2013\u2014]?\\s*"
            + "[\"'\u00ab\u00bb\u201c\u201d\u2018\u2019]?\\s*(?:el\\s+|la\\s+)?[A-ZÁÉÍÓÚÑ][\\p{L}]+(?:\\s+[A-ZÁÉÍÓÚÑ][\\p{L}]+)*"
            + "|\\bsoy\\s+(?!(?i:copiloto|el\\s+agente|la\\s+agente|una?\\s+(?:ia|inteligencia|agente)))"
            + "[\"'\u00ab\u00bb\u201c\u201d\u2018\u2019]?\\s*[A-ZÁÉÍÓÚÑ][\\p{L}]+(?:\\s+[A-ZÁÉÍÓÚÑ][\\p{L}]+)*",
            java.util.regex.Pattern.UNICODE_CHARACTER_CLASS);
    private static final String ENCABEZADO =
            "Resumen local de los turnos anteriores de esta conversación, sin datos personales. "
            + "No sustituye a las fuentes vigentes: las reglas, plazos, importes y el estado actual "
            + "se responden con las fuentes o herramientas de este turno.";

    private static final Logger log = LoggerFactory.getLogger(ResumenLocalConversacion.class);

    /** Nombres del cliente para el filtro de privacidad; vacío si no se pudieron leer. */
    private final Function<Long, Optional<List<String>>> nombresDelCliente;

    public ResumenLocalConversacion() {
        this(id -> Optional.of(List.of()));
    }

    public ResumenLocalConversacion(Function<Long, Optional<List<String>>> nombresDelCliente) {
        this.nombresDelCliente = nombresDelCliente;
    }

    @Override
    public List<Message> summarize(SummaryRequest request) {
        try {
            return construir(request);
        } catch (RuntimeException ex) {
            log.warn("No se pudo construir el resumen local de la conversación {}; se continúa con los mensajes recientes: {}",
                    request.session().id(), ex.getMessage());
            return List.of();
        }
    }

    /** Construcción del resumen; separada para poder probar su fallo sin tocar la compactación. */
    protected List<Message> construir(SummaryRequest request) {
        Long clienteId = ConversacionMemoriaService.extraerClienteId(request.session());
        List<String> nombres = List.of();
        if (clienteId != null) {
            Optional<List<String>> leidos = nombresDelCliente.apply(clienteId);
            if (leidos.isEmpty()) {
                log.warn("No se pudieron leer los nombres del cliente para el resumen local de la conversación {}; "
                        + "se omite el resumen.", request.session().id());
                return List.of();
            }
            nombres = leidos.get();
        }

        String primeraLinea = primeraLineaPrevia(request.priorSummary());
        List<String> pares = new ArrayList<>(paresPrevios(request.priorSummary()));
        boolean hayResumenPrevio = !lineasDelResumenPrevio(request.priorSummary()).isEmpty();

        // La primera pregunta solo se deriva de los eventos cubiertos en la primera compactación:
        // con un resumen previo, su primera línea (u omisión) ya fijó la posición real y ninguna
        // pregunta posterior puede presentarse como primera.
        if (primeraLinea == null && !hayResumenPrevio) {
            primeraLinea = primeraLineaDeCubiertos(request.covered(), nombres);
        }
        for (String[] par : paresCubiertos(request.covered())) {
            if (sinDatosPersonales(par[0], nombres) && sinDatosPersonales(par[1], nombres)) {
                pares.add(lineaPar(par[0], par[1]));
            }
        }
        if (primeraLinea == null && pares.isEmpty()) {
            return List.of();
        }
        while (pares.size() > MAX_PARES_RECIENTES) {
            pares.removeFirst();
        }

        StringBuilder sb = new StringBuilder(ingles()
                ? "Earlier turns without personal data. Use only current sources and tools to verify rules, time frames, amounts and status."
                : ENCABEZADO);
        if (primeraLinea != null) {
            sb.append('\n').append(primeraLinea);
        }
        if (!pares.isEmpty()) {
            sb.append('\n').append(ingles() ? "Earlier turns:" : "Turnos anteriores:");
            for (String par : pares) {
                if (sb.length() + par.length() + 1 > MAX_CARACTERES_RESUMEN) {
                    break;
                }
                sb.append('\n').append(par);
            }
        }
        String texto = sb.toString();
        if (texto.length() > MAX_CARACTERES_RESUMEN) {
            texto = texto.substring(0, MAX_CARACTERES_RESUMEN);
        }
        return List.of(
                new UserMessage(ingles() ? "What was discussed in earlier turns?" : "¿Qué se habló en los turnos anteriores de esta conversación?"),
                new AssistantMessage(texto));
    }

    /** Preguntas del operador con su respuesta verificada, en orden, de los eventos cubiertos. */
    private static List<String[]> paresCubiertos(List<SessionEvent> covered) {
        List<String[]> pares = new ArrayList<>();
        String pregunta = null;
        for (SessionEvent ev : covered) {
            if (ev.isSynthetic() || !ev.hasMessage() || ev.hasToolCalls()) {
                continue;
            }
            String texto = ev.getMessage().getText();
            if (texto == null || texto.isBlank()) {
                continue;
            }
            if (ev.getMessageType() == MessageType.USER) {
                pregunta = texto.trim();
            } else if (ev.getMessageType() == MessageType.ASSISTANT && pregunta != null
                    && esRespuestaVerificada(ev)) {
                pares.add(new String[] { pregunta, texto.trim() });
                pregunta = null;
            }
        }
        return pares;
    }

    /** Solo las respuestas con fuentes verificadas entran al resumen; los avisos no son recuerdos. */
    private static boolean esRespuestaVerificada(SessionEvent ev) {
        Object ui = ev.getMetadata().get(ConversacionMemoriaService.METADATA_UI_TURN);
        if (ui instanceof String uiJson) {
            return uiJson.contains("\"estado\":\"CON_FUENTES\"");
        }
        return true;
    }

    /**
     * Primera pregunta real de los eventos cubiertos, con su posición conservada aunque su
     * respuesta no esté verificada (p. ej. SIN_INFORMACION) o se descarte por privacidad.
     * Si la pregunta lleva datos personales se omite la línea: nunca se sustituye por otra.
     */
    private static @Nullable String primeraLineaDeCubiertos(List<SessionEvent> covered, List<String> nombres) {
        for (int i = 0; i < covered.size(); i++) {
            SessionEvent ev = covered.get(i);
            if (ev.isSynthetic() || !ev.hasMessage() || ev.hasToolCalls()
                    || ev.getMessageType() != MessageType.USER) {
                continue;
            }
            String texto = ev.getMessage().getText();
            if (texto == null || texto.isBlank()) {
                continue;
            }
            String pregunta = texto.trim();
            if (!sinDatosPersonales(pregunta, nombres)) {
                return null;
            }
            String respuesta = respuestaVerificadaDePrimera(i, covered, nombres);
            if (respuesta != null) {
                return lineaPrimeraPregunta(pregunta, respuesta);
            }
            if (ingles()) return PRIMERA_EN + "“" + recortar(pregunta) + "”. No verified reply in that turn.";
            return PREFIJO_PRIMERA + "«" + recortar(pregunta) + "». Sin respuesta verificada en ese turno.";
        }
        return null;
    }

    /** Respuesta verificada y sin datos personales de la primera pregunta, o {@code null}. */
    private static @Nullable String respuestaVerificadaDePrimera(int indicePregunta, List<SessionEvent> covered, List<String> nombres) {
        for (int i = indicePregunta + 1; i < covered.size(); i++) {
            SessionEvent ev = covered.get(i);
            if (ev.isSynthetic() || !ev.hasMessage() || ev.hasToolCalls()) {
                continue;
            }
            if (ev.getMessageType() == MessageType.USER) {
                return null;
            }
            if (ev.getMessageType() == MessageType.ASSISTANT) {
                String texto = ev.getMessage().getText();
                if (texto == null || texto.isBlank()) {
                    continue;
                }
                return esRespuestaVerificada(ev) && sinDatosPersonales(texto, nombres) ? texto.trim() : null;
            }
        }
        return null;
    }

    private static boolean sinDatosPersonales(String texto, List<String> nombresDelCliente) {
        // La forma de detección nunca se escribe en los eventos ni en el resumen.
        String deteccion = Normalizer.normalize(texto, Normalizer.Form.NFKC)
                .replaceAll("\\p{Cf}+", "")
                .replaceAll("(?U)\\s+", " ")
                .replaceAll("(?iu)(?<=\\p{L}) *\\( *(?:s|es|[ao]s?) *\\)", "");
        if (ROTULO_IDENTIDAD.matcher(deteccion).find()
                || NOMBRE_INTRODUCIDO.matcher(deteccion).find()
                || NOMBRE_TRAS_SE_LLAMA.matcher(deteccion).find()) {
            return false;
        }
        return FiltroPrivacidadMemoria.motivoDeRechazo(deteccion, nombresDelCliente).isEmpty();
    }

    private static String primeraLineaPrevia(List<SessionEvent> priorSummary) {
        for (String linea : lineasDelResumenPrevio(priorSummary)) {
            if (linea.startsWith(PREFIJO_PRIMERA) || linea.startsWith(PRIMERA_EN)) {
                return linea;
            }
        }
        return null;
    }

    private static List<String> paresPrevios(List<SessionEvent> priorSummary) {
        List<String> pares = new ArrayList<>();
        for (String linea : lineasDelResumenPrevio(priorSummary)) {
            if (linea.startsWith(PREFIJO_PAR) || linea.startsWith(PAR_EN)) {
                pares.add(linea);
            }
        }
        return pares;
    }

    private static List<String> lineasDelResumenPrevio(List<SessionEvent> priorSummary) {
        List<String> lineas = new ArrayList<>();
        for (SessionEvent ev : priorSummary) {
            if (ev.hasMessage() && ev.getMessageType() == MessageType.ASSISTANT
                    && ev.getMessage().getText() != null) {
                for (String linea : ev.getMessage().getText().split("\n")) {
                    if (!linea.isBlank()) {
                        lineas.add(linea.strip());
                    }
                }
            }
        }
        return lineas;
    }

    private static String lineaPrimeraPregunta(String pregunta, String respuesta) {
        if (ingles()) return PRIMERA_EN + "“" + recortar(pregunta) + "”. Copilot reply: “" + recortar(respuesta) + "”.";
        return PREFIJO_PRIMERA + "«" + recortar(pregunta) + "». Respuesta del copiloto: «" + recortar(respuesta) + "».";
    }

    private static String lineaPar(String pregunta, String respuesta) {
        if (ingles()) return PAR_EN + "“" + recortar(pregunta) + "”. Copilot: “" + recortar(respuesta) + "”.";
        return PREFIJO_PAR + "«" + recortar(pregunta) + "». Copiloto: «" + recortar(respuesta) + "».";
    }

    private static String recortar(String texto) {
        String limpio = texto.replaceAll("\\s+", " ").strip();
        if (limpio.length() <= MAX_CARACTERES_POR_TEXTO) {
            return limpio;
        }
        return limpio.substring(0, MAX_CARACTERES_POR_TEXTO).strip() + "…";
    }
}

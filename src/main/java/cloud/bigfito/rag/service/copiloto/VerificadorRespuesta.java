package cloud.bigfito.rag.service.copiloto;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.actividad.ActividadTurno;
import cloud.bigfito.rag.service.actividad.NotificadorActividad;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.SessionEvent;

/**
 * Comprueba en código, sin otra llamada al modelo, cada frase de una respuesta (RF-04 y RF-08).
 * <ul>
 *   <li>Una frase de fuente cita una fuente que se envió al modelo en este turno, que sigue
 *       vigente, y copia de ella una frase que de verdad está en su texto. Si no, se quita.</li>
 *   <li>Una frase de memoria cita una memoria del cliente entregada en este turno
 *       ({@code memoria:M1}), conserva solo palabras respaldadas por esa memoria (salvo
 *       conectores breves), no introduce negaciones ajenas, conserva la negación de la
 *       oración de la memoria que la respalda, toda cifra suya está en esa
 *       memoria y no afirma reglas, permisos, obligaciones, costos, plazos ni derechos.
 *       Si no, se quita.</li>
 *   <li>Una frase de enlace no puede llevar cifras. Si las lleva, se quita.</li>
 *   <li>Una frase de recuerdo ({@code CONVERSACION}, RF-56) se comprueba contra los eventos
 *       originales de turnos anteriores de la conversación activa: frase, autor, orden, negación
 *       y cifras. Ni el resumen ni el modelo bastan como prueba, y la pregunta del turno en curso
 *       no cuenta. Una cita histórica explícita puede reportar reglas o plazos dichos antes; los
 *       importes y el estado actual siempre exigen respaldo de este turno. Sus cifras no se
 *       amplían a las demás frases.</li>
 *   <li>Cada cifra que queda en la respuesta aparece en la pregunta o en una fuente citada.
 *       Si una no aparece, la respuesta completa no se muestra.</li>
 * </ul>
 * No comprueba que la frase diga lo mismo que su cita: eso lo mide el juez de RF-41.
 */
public class VerificadorRespuesta {

    /** Números escritos con dígitos, con separadores de miles o decimales: 30, 1,250.00, 2.5. */
    private static final Pattern NUMERO = Pattern.compile("\\d+(?:[.,]\\d+)*");
    private static final Pattern DIGITO = Pattern.compile("\\d");
    /**
     * Fórmulas con las que una frase ENLACE corrige o rectifica una respuesta anterior. Una
     * corrección es un dato y requiere cita.
     */
    private static final Pattern CORRECCION_EXPLICITA = Pattern.compile(
            "^(?:correcci[oó]n|rectificaci[oó]n|fe\\s+de\\s+erratas)\\s*[:\\-]"
            + "|\\b(?:correcci[oó]n|rectificaci[oó]n|fe\\s+de\\s+erratas)\\b.*?"
            + "\\b(?:respuesta|turno|anterior|previa|dicho|indicado)\\b"
            + "|\\b(?:corrijo|rectifico|desmiento|cabe\\s+corregir|debo\\s+corregir)\\b"
            + "|\\b(?:contrario|opuesto)\\s+a\\s+lo\\s+(?:dicho|indicado|mencionado|afirmado)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );

    /** La frase habla de algo que el copiloto dijo en un turno anterior. */
    private static final Pattern REFERENCIA_A_RESPUESTA_ANTERIOR = Pattern.compile(
            "\\b(?:respuesta|afirmaci[oó]n|turno|mensaje)\\s+(?:anterior|previ[oa])\\b"
            + "|\\blo\\s+(?:dicho|indicado|afirmado|mencionado)\\s+(?:antes|anteriormente)\\b"
            + "|\\b(?:dije|indiqu[eé]|mencion[eé]|afirm[eé])\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );

    /**
     * La frase niega un dato. Sola es legítima: «El plazo para otros países no aparece en las
     * fuentes» le avisa al operador que falta información. Solo se descarta junto con
     * {@link #REFERENCIA_A_RESPUESTA_ANTERIOR}.
     */
    private static final Pattern DESMENTIDO = Pattern.compile(
            "\\bno\\s+(?:consta|aparece|figura|se\\s+menciona|est[aá]\\s+respaldad[oa]|es\\s+correct[oa]|era\\s+correct[oa])\\b"
            + "|\\b(?:incorrect[oa]|equivocad[oa]|err[oó]ne[oa]|error)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );
    // Una contracción o un compuesto con guion es una palabra. Los signos aislados no cuentan.
    private static final Pattern PALABRA_CITA = Pattern.compile("(?U)(?<!\\S)\\S*[\\p{L}\\p{N}]\\S*");
    private static final Pattern FOLIO_EN = Pattern.compile(
            "(?:please )?(?:(?:can|could|would) you (?:please )?)?(?:provide|share|confirm|give me|send me) "
            + "(?:the |your |that )?order number(?: please)?|what(?:'s| is) (?:the|your) order number");
    private static final Pattern RECTIFICACION_EN = Pattern.compile(
            "\\b(?:i (?:was wrong|made a mistake|stand corrected)|correction|let me correct|i need to correct"
            + "|(?:previous|earlier|last) (?:answer|reply|response).{0,80}(?:wrong|incorrect|inaccurate|unsupported|false))\\b");
    private static final Pattern PALABRA = Pattern.compile("\\p{L}+",
            Pattern.UNICODE_CHARACTER_CLASS);
    /**
     * Una frase de memoria que nombra una política o una FAQ está afirmando una regla: eso es
     * una frase de fuente, con su cita.
     */
    private static final Pattern REGLA_DE_POLITICA = Pattern.compile(
            "\\b(?:polic(?:y|ies)|faqs?|pol-[a-z]{3,4}-\\d{3}|faq-[a-z]{3,4}-\\d{3}|pol[ií]ticas?|preguntas?\\s+frecuentes?)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );
    /**
     * Permisos, obligaciones, costos, plazos o derechos que una frase {@code MEMORIA} no puede
     * afirmar aunque aparezcan en un resumen: la política pudo cambiar y eso se responde con
     * {@code FUENTE}.
     */
    private static final Pattern AFIRMACION_DE_REGLA_EN_MEMORIA = Pattern.compile(
            "\\b(?:rules?|requirements?|conditions?|exceptions?|can|may|must|should|allowed|permitted|prohibited"
            + "|eligible|eligibility|entitled|entitlements?|mandatory|rights?|obligations?|requires?|required"
            + "|free|costs?|charges?|fees?|refunds?|refundable|guarantees?|deadlines?|time limits?|return window"
            + "|prices?|amounts?|hours?|days?|weeks?|months?|immediately|expires?|accepts?|covers?|receipts?"
            + "|reglas?|normas?|requisitos?|condici[oó]n|condiciones|excepci[oó]n|excepciones"
            + "|pued(?:e|en|es|o)|podr[aáeé][ns]?|podr[ií]a[ns]?|permite[ns]?|permitid[oa]s?"
            + "|admitid[oa]s?|autorizad[oa]s?|elegibles?|elegibilidad|prohibid[oa]s?|proh[ií]be[ns]?"
            + "|deb(?:e|en|es)|deber[aá][ns]?|deber[ií]a[ns]?|tien(?:e|en|es)\\s+que|hay\\s+que"
            + "|obligatori[oa]s?|obligaci[oó]n(?:es)?|exige[ns]?|requiere[ns]?"
            + "|sin\\s+costos?|sin\\s+cargos?|gratis|gratuit[oa]s?|costos?|cargos?|tarifas?|comisi[oó]n(?:es)?|recargos?"
            + "|plazos?|\\d+\\s+(?:d[ií]as?|horas?|semanas?|meses)|d[ií]as?\\s+(?:naturales|h[aá]biles|calendario)"
            + "|horas?\\s+h[aá]biles|inmediat[oa]s?|inmediatamente|vigencia|vencimiento|vence[ns]?"
            + "|derechos?|garant[ií]as?|reembolsables?|reembolso|reembolsos|reembolsar"
            + "|acepta|aceptan|aceptar|cubre|cubren|cubrir"
            + "|necesita|necesitan|necesitar|ticket|tickets)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS
    );
    /** Un recuerdo atribuye la pregunta o la frase al operador: solo un evento USER puede respaldarlo. */
    private static final Pattern AUTOR_OPERADOR = Pattern.compile(
            "\\b(?:you (?:asked|told|said)(?: me)?|the operator (?:asked|said)|me\\s+preguntaste|preguntaste|el\\s+operador\\s+(?:pregunt[oó]|dijo))\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** Un recuerdo atribuye la respuesta al copiloto: solo un evento ASSISTANT puede respaldarlo. */
    private static final Pattern AUTOR_COPILOTO = Pattern.compile(
            "\\b(?:i (?:told you|said|answered|replied|asked(?: you)?)|the copilot (?:said|answered|asked)|me\\s+(?:dijiste|indicaste|respondiste)|te\\s+(?:dije|indiqu[eé]|respond[ií]|coment[eé]|pregunt[eé])"
            + "|respond[ií]|dije|indiqu[eé]|coment[eé]|contest[eé]|pregunt[eé]|yo\\s+pregunt[eé]"
            + "|el\\s+(?:copiloto|agente)\\s+(?:dijo|respondi[oó]|pregunt[oó])|tu\\s+respuesta)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** Sin signos hacen falta interrogativos o una pregunta explícitamente rotulada. */
    private static final Pattern INICIO_INTERROGATIVO = Pattern.compile(
            "^(?:what|when|which|who|where|why|how|can|could|do|does|did|is|are|was|were|que|cuales|cual|como|cuando|cuantos?|cuantas?|donde|por que|quienes|quien|pregunta)\\b");
    /**
     * Un recuerdo tampoco afirma importes, montos ni precios —ni con verbo («cuesta 950 pesos»)
     * ni con cifra y moneda—: exigen fuente o herramienta de este turno, aunque la pregunta
     * original los haya mencionado.
     */
    private static final Pattern IMPORTE_EN_RECUERDO = Pattern.compile(
            "\\b(?:amounts?|prices?|costs?|dollars?|importes?|montos?|precios?|cuesta[ns]?|cost[oó]|costaba[ns]?|vale[ns]?|val[ií]a[ns]?)\\b"
            + "|\\b\\d[\\d.,]*\\s*(?:pesos?|mxn|d[oó]lares?|usd|euros?)\\b"
            + "|\\$\\s*\\d",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** El recuerdo afirma que algo fue lo primero: solo el primer evento de ese autor puede respaldarlo. */
    private static final Pattern PRIMERA_EN_RECUERDO = Pattern.compile(
            "\\b(?:first|at the beginning|lo\\s+primero|lo\\s+primer|la\\s+primera|mi\\s+primera|primera\\s+pregunta|primer\\s+pregunta"
            + "|al\\s+(?:inicio|comienzo|principio))\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /**
     * Separación estructural en cláusulas: puntuación de oración (con o sin espacio siguiente),
     * comas, dos puntos, punto y coma y nexos coordinantes o causales. Cada cláusula se valida
     * por separado; la atribución de una no cubre la aseveración de otra.
     */
    private static final Pattern SEPARADOR_DE_CLAUSULAS = Pattern.compile(
            "[.!?…]+|[,;:]|\\b(?:and|or|but|because|although|then|y|e|o|u|pero|sino|aunque|porque|pues|entonces)\\b"
            + "|\\b(?:ya|dado|as[ií])\\s+que\\b|\\bpor\\s+lo\\s+que\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** «Te pregunté» / «pregunté»: el agente pregunta; solo una pregunta suya puede respaldarlo. */
    private static final Pattern PREGUNTA_DEL_AGENTE = Pattern.compile(
            "\\b(?:i asked|the copilot asked|te\\s+pregunt[eé]|yo\\s+pregunt[eé]|pregunt[eé]|el\\s+(?:copiloto|agente)\\s+pregunt[oó])\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** «El operador dijo…»: el operador afirma; solo una afirmación suya puede respaldarlo. */
    private static final Pattern OPERADOR_AFIRMA = Pattern.compile(
            "\\b(?:you (?:told|said)|the operator said|el\\s+operador\\s+dijo)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /**
     * Gramática completa de la petición del folio (texto normalizado y sin acentos): forma de
     * petición permitida, el folio, complemento opcional del pedido y cortesía final opcional,
     * sin texto residual. Ni un signo de interrogación ni un verbo inicial más «folio» bastan:
     * «¿Se perdió el folio de tu pedido?» o «Necesito el folio del envío que se perdió» no
     * encajan y no se admiten.
     */
    private static final String INFINITIVO_PETICION =
            "(?:compartir|indicar|facilitar|enviar|pasar|proporcionar|confirmar|regalar|dar|decir)";
    private static final String PETICION_MODAL =
            "(?:(?:me|nos) )?(?:puedes|podrias|puede|podria) " + INFINITIVO_PETICION + "(?:me|nos)?";
    private static final String PETICION_DIRECTA =
            "(?:(?:me|nos) )?(?:compartes|compartirias|indicas|indicarias|facilitas|facilitarias"
            + "|envias|enviarias|pasas|pasarias|proporcionas|proporcionarias|confirmas|confirmarias"
            + "|regalas|regalarias|das|darias|dices|dirias)";
    private static final String IMPERATIVO =
            "(?:comparte|comparta|indica|indique|facilita|facilite|envia|envie|pasa|pase|proporciona"
            + "|proporcione|confirma|confirme|regala|regale|da|di|diga)(?:me|nos)?|de(?:me|nos)";
    private static final Pattern PETICION_FOLIO_COMPLETA = Pattern.compile(
            "^(?:" + PETICION_MODAL + "|" + PETICION_DIRECTA + "|" + IMPERATIVO
            + "|necesito|necesitaria|requiero|cual es|cual seria)"
            + " (?:el |tu |su |un )?folio"
            + "(?:\\s+(?:del|de\\s+tu|de\\s+el|de\\s+la|de\\s+mi|de\\s+su|de\\s+un|de\\s+una)\\s+"
            + "(?:pedido|orden|compra))?"
            + "(?:\\s+(?:por\\s+favor|con\\s+gusto|gracias|si\\s+eres\\s+amable))?"
            + "$");
    /**
     * Vocabulario cerrado de cortesía y andamiaje: una oración de enlace que no pide el folio solo
     * se admite si todas sus palabras son de cortesía. Cualquier palabra de contenido (pedido,
     * envío, producto, gratis…) queda fuera y exige respaldo de este turno.
     */
    private static final Set<String> PALABRAS_CORTESIA = Set.of(
            "hola", "buenas", "buenos", "dias", "días", "tardes", "noches", "gracias",
            "con", "gusto", "por", "favor", "claro", "adelante", "encantado", "encantada",
            "bienvenido", "bienvenida", "como", "cómo", "estas", "estás", "que", "qué", "tal",
            "puedo", "ayudarte", "ayudar", "ayudo", "te", "en", "algo", "mas", "más",
            "necesitas", "revisar", "supuesto", "seguro", "bien", "y", "o", "u", "e",
            "el", "la", "los", "las", "un", "una", "me", "mi", "si", "sí", "no",
            "hay", "problema", "ningun", "ningún", "duda", "consulta", "pregunta", "dato",
            "faltante", "para", "continuar", "avanzar", "seguir", "revisarlo", "consultarlo", "verificarlo"
    );
    /** El estado actual de un pedido, producto o trámite no se afirma desde un recuerdo (RF-56). */
    private static final Pattern ESTADO_ACTUAL_EN_RECUERDO = Pattern.compile(
            "\\b(?:current status|currently|right now|today|in stock|out of stock|available|in transit"
            + "|delivered|cancelled|canceled|shipped|pending|refunded|arrives?|estado\\s+actual|actualmente|al\\s+momento|ahora\\s+mismo|en\\s+este\\s+momento|se\\s+encuentra"
            + "|sigue|contin[uú]a|est[aá]\\s+(?:entregad[oa]|cancelad[oa]|enviad[oa]|en\\s+tr[aá]nsito|en\\s+camino"
            + "|pendiente|list[oa]|activ[oa]|vigente|reembolsad[oa])"
            + "|est[aá]n\\s+(?:entregad[oa]s|cancelad[oa]s|enviad[oa]s|pendientes|list[oa]s|activ[oa]s|vigentes)"
            + "|(?:fue|ha\\s+sido|ser[aá])\\s+(?:entregad[oa]|cancelad[oa]|enviad[oa]|reembolsad[oa])"
            + "|ya\\s+(?:sali[oó]|salieron|lleg[oó]|llegaron|fue\\s+enviad[oa])"
            + "|sali[oó]\\s+(?:del?\\s+)?(?:almac[eé]n|bodega|centro\\s+de\\s+distribuci[oó]n)"
            + "|est[aá]\\s+disponible|est[aá]n\\s+disponibles|disponibles?|agotad[oa]s?"
            + "|(?:llega|llegan|llegar[aá]|llegar[aá]n|entrega|entregan|entregar[aá]|entregar[aá]n"
            + "|env[ií]a|env[ií]an|enviar[aá]|enviar[aá]n)\\s+(?:mañana|hoy|pasado\\s+mañana|pronto|en\\s+\\d|el\\s+\\d"
            + "|el\\s+(?:lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)))\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** Andamiaje de un recuerdo («lo primero que me preguntaste fue…») que no exige respaldo palabra por palabra. */
    private static final Set<String> CONECTORES_CONVERSACION = Set.of(
            "primero", "primera", "primer", "pregunta", "preguntas", "pregunté", "pregunte", "preguntaste", "preguntó", "pregunto",
            "dije", "dijiste", "indiqué", "indique", "indicaste", "respondí", "respondi", "respondiste",
            "recuerdo", "recuerdas", "acuerdas", "hablamos", "conversación", "conversacion",
            "turno", "turnos", "anterior", "anteriores", "antes", "inicio", "comienzo",
            "operador", "copiloto", "agente", "fue", "era", "son", "tema", "sobre", "dicho", "indicado",
            "me", "mi", "mis", "nos", "te", "yo", "les",
            "si", "cuando", "donde", "como", "cual", "cuales", "quien", "quienes", "porque", "pues",
            "ya", "aun", "aún", "también", "tambien", "solo", "sólo", "muy", "más", "mas", "menos",
            "tan", "tanto", "tanta", "tantos", "tantas"
    );
    private static final Set<String> NEGACIONES_MEMORIA = Set.of(
            "no", "ni", "nunca", "jamás", "jamas", "tampoco",
            "ningún", "ningun", "ninguno", "ninguna", "ningunos", "ningunas",
            "nada", "nadie", "sin", "not", "never", "without", "neither", "nor", "cannot", "none"
    );
    private static final Set<String> FUNCIONALES_MEMORIA = Set.of(
            "in", "an", "was", "to", "for", "by",
            "el", "la", "los", "las", "un", "una", "unos", "unas", "al", "del", "lo",
            "a", "con", "de", "en", "para", "por", "sobre",
            "y", "e", "o", "u", "que", "se", "le", "les", "su", "sus", "tu", "tus", "te", "es", "fue"
    );
    private static final Set<String> CONECTORES_MEMORIA = Set.of(
            "earlier", "conversation", "told",
            "customer", "prefers", "preference", "the", "cliente", "clienta", "prefiere", "prefieres", "preferencia",
            "según", "memoria", "registrada", "guardada", "hacer", "realizar",
            "conversación", "conversacion", "anterior", "anteriormente",
            "indicó", "indico", "informó", "informo",
            "mencionó", "menciono", "comentó", "comento", "consultó", "consulto"
    );

    private static final Logger log = LoggerFactory.getLogger(VerificadorRespuesta.class);

    private final int palabrasMinimasCita;

    public VerificadorRespuesta(int palabrasMinimasCita) {
        this.palabrasMinimasCita = palabrasMinimasCita;
    }

    /**
     * Resultado de la comprobación.
     *
     * @param respuestaDirecta frases de la conclusión que pasaron
     * @param detalles         frases de detalles que pasaron
     * @param condiciones      frases de condiciones que pasaron
     * @param citas            fuentes que respaldan alguna frase que pasó, en orden y sin repetir
     * @param descartes        motivo de cada frase quitada, sin el texto de la frase
     * @param cifraSinRespaldo la primera cifra que no aparece en la pregunta ni en las fuentes
     *                         citadas, o {@code null} si todas aparecen
     */
    public record Resultado(
            List<FraseRespuesta> respuestaDirecta,
            List<FraseRespuesta> detalles,
            List<FraseRespuesta> condiciones,
            List<ResultadoFuente> citas,
            List<String> descartes,
            String cifraSinRespaldo
    ) {

        /**
         * Hay al menos una frase documental, transaccional, de memoria o de recuerdo verificado en
         * la conclusión, o la respuesta es una aclaración que solo pide el folio (RF-56), sin
         * afirmaciones de estado actual ni cifras.
         */
        public boolean tieneRespaldo() {
            if (cifraSinRespaldo != null) {
                return false;
            }
            if (respuestaDirecta.stream().anyMatch(frase ->
                    frase.esFuente() || frase.esDato() || frase.esMemoria() || frase.esConversacion())) {
                return true;
            }
            return esAclaracionDeFolio();
        }

        /**
         * La excepción de aclaración cubre únicamente la petición del folio: cada oración de cada
         * frase de enlace (directa, detalles y condiciones) pide el folio o es cortesía cerrada, y
         * la conclusión contiene al menos una petición. Una aseveración añadida en el mismo texto
         * («¿Cuál es el folio? Tu envío se perdió.») o en otra sección exige fuente de este turno.
         */
        private boolean esAclaracionDeFolio() {
            if (respuestaDirecta.isEmpty()) {
                return false;
            }
            boolean peticionEnDirecta = false;
            List<List<FraseRespuesta>> secciones = List.of(respuestaDirecta, detalles, condiciones);
            for (int s = 0; s < secciones.size(); s++) {
                for (FraseRespuesta frase : secciones.get(s)) {
                    if (frase.tipo() != TipoFrase.ENLACE) {
                        return false;
                    }
                    String limpio = normalizar(frase.texto());
                    if (ESTADO_ACTUAL_EN_RECUERDO.matcher(limpio).find()) {
                        return false;
                    }
                    // Los modales se permiten únicamente dentro de la gramática de petición o cortesía.
                    String sinPeticion = limpio.replaceAll("\\b(?:can|could|would|puedes?|puedo|podr[ií]as?|necesito)\\b", " ");
                    if (REGLA_DE_POLITICA.matcher(sinPeticion).find()
                            || AFIRMACION_DE_REGLA_EN_MEMORIA.matcher(sinPeticion).find()) {
                        return false;
                    }
                    for (String clausula : dividirClausulas(frase.texto())) {
                        if (esPeticionDeFolio(clausula)) {
                            peticionEnDirecta |= s == 0;
                        } else if (!esCortesia(normalizar(clausula))) {
                            return false;
                        }
                    }
                }
            }
            return peticionEnDirecta;
        }

        /** Una oración es cortesía si todas sus palabras son del vocabulario cerrado de cortesía. */
        private static boolean esCortesia(String oracionNormalizada) {
            for (String palabra : palabras(oracionNormalizada)) {
                if (!PALABRAS_CORTESIA.contains(palabra)) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Cláusula que pide el folio: encaja por completo en una forma permitida de petición,
         * con cortesía opcional y sin texto residual. La presencia de palabras clave
         * («folio», «¿?», un verbo inicial) no basta.
         */
        private static boolean esPeticionDeFolio(String clausula) {
            String texto = quitarAcentos(normalizar(clausula));
            return PETICION_FOLIO_COMPLETA.matcher(texto).matches() || FOLIO_EN.matcher(texto).matches();
        }
    }

    public Resultado verificar(
            SalidaModelo salida,
            String consulta,
            List<ResultadoFuente> fuentesEnviadas,
            Predicate<ResultadoFuente> esVigente
    ) {
        return verificar(salida, consulta, fuentesEnviadas, Map.of(), esVigente);
    }

    public Resultado verificar(
            SalidaModelo salida,
            String consulta,
            List<ResultadoFuente> fuentesEnviadas,
            Map<String, String> resultadosHerramientas,
            Predicate<ResultadoFuente> esVigente
    ) {
        return verificar(salida, consulta, fuentesEnviadas, resultadosHerramientas, Map.of(), esVigente);
    }

    /**
     * Comprueba la respuesta con las fuentes, los resultados de herramientas y las memorias del
     * cliente entregadas en este turno.
     *
     * @param memoriasEntregadas memorias por su {@code fuenteId} ({@code memoria:M1})
     */
    public Resultado verificar(
            SalidaModelo salida,
            String consulta,
            List<ResultadoFuente> fuentesEnviadas,
            Map<String, String> resultadosHerramientas,
            Map<String, MemoriaCliente> memoriasEntregadas,
            Predicate<ResultadoFuente> esVigente
    ) {
        return verificar(salida, consulta, fuentesEnviadas, resultadosHerramientas, memoriasEntregadas,
                List.of(), esVigente);
    }

    /**
     * Comprueba la respuesta con las fuentes, herramientas y memorias de este turno y con los
     * eventos originales de la conversación activa del operador (RF-56). Solo esos eventos
     * prueban un recuerdo: ni el resumen compactado ni el texto del modelo bastan.
     *
     * @param eventosConversacion eventos originales (preguntas y respuestas) de la conversación activa
     */
    public Resultado verificar(
            SalidaModelo salida,
            String consulta,
            List<ResultadoFuente> fuentesEnviadas,
            Map<String, String> resultadosHerramientas,
            Map<String, MemoriaCliente> memoriasEntregadas,
            List<SessionEvent> eventosConversacion,
            Predicate<ResultadoFuente> esVigente
    ) {
        NotificadorActividad actividad = ActividadTurno.actual();
        if (actividad.cancelado()) {
            return new Resultado(List.of(), List.of(), List.of(), List.of(), List.of(), null);
        }
        actividad.iniciar("validity_check", "Comprobando la respuesta");
        Map<String, ResultadoFuente> enviadas = new LinkedHashMap<>();
        for (ResultadoFuente fuente : fuentesEnviadas) {
            if (Mensajes.idioma().getLanguage().equals(fuente.idioma())) {
                enviadas.put(fuente.id(), fuente);
            }
        }

        List<String> descartes = new ArrayList<>();
        Map<String, ResultadoFuente> citas = new LinkedHashMap<>();
        Map<String, String> datosCitados = new LinkedHashMap<>();
        Set<String> memoriasMostradas = new HashSet<>();
        Entregas entregas = new Entregas(enviadas, resultadosHerramientas, memoriasEntregadas,
                eventosConversacion, esVigente);
        List<FraseRespuesta> directa = revisarSeccion(salida.respuestaDirecta(), "respuesta", entregas,
                citas, datosCitados, descartes, memoriasMostradas);
        List<FraseRespuesta> detalles = revisarSeccion(salida.detalles(), "detalles", entregas,
                citas, datosCitados, descartes, memoriasMostradas);
        List<FraseRespuesta> condiciones = revisarSeccion(salida.condiciones(), "condiciones", entregas,
                citas, datosCitados, descartes, memoriasMostradas);

        String cifraSinRespaldo = buscarCifraSinRespaldo(
                consulta, citas.values(), datosCitados.values(), directa, detalles, condiciones
        );
        if (cifraSinRespaldo != null) {
            descartes.add("cifra sin respaldo en la pregunta, las fuentes, las herramientas o las memorias citadas");
        }

        Resultado resultado = new Resultado(directa, detalles, condiciones, List.copyOf(citas.values()), List.copyOf(descartes), cifraSinRespaldo);
        if (resultado.tieneRespaldo()) {
            actividad.completar("validity_check", "Respuesta comprobada");
        } else {
            actividad.fallar("validity_check", "La respuesta no pasó la comprobación");
        }
        return resultado;
    }

    /** Lo que se entregó al modelo en este turno y que una frase puede citar. */
    private record Entregas(
            Map<String, ResultadoFuente> fuentes,
            Map<String, String> resultadosHerramientas,
            Map<String, MemoriaCliente> memorias,
            List<SessionEvent> eventosConversacion,
            Predicate<ResultadoFuente> esVigente
    ) {
    }

    private List<FraseRespuesta> revisarSeccion(
            List<SalidaModelo.FraseModelo> frases,
            String seccion,
            Entregas entregas,
            Map<String, ResultadoFuente> citas,
            Map<String, String> datosCitados,
            List<String> descartes,
            Set<String> memoriasMostradas
    ) {
        Map<String, ResultadoFuente> enviadas = entregas.fuentes();
        Map<String, String> resultadosHerramientas = entregas.resultadosHerramientas();
        Predicate<ResultadoFuente> esVigente = entregas.esVigente();
        if (frases == null || frases.isEmpty()) {
            return List.of();
        }
        List<FraseRespuesta> aprobadas = new ArrayList<>();
        int numero = 0;
        for (SalidaModelo.FraseModelo frase : frases) {
            numero++;
            if (frase == null || frase.texto() == null || frase.texto().isBlank()) {
                continue;
            }
            String texto = frase.texto().trim();
            String donde = seccion + " #" + numero;
            TipoFrase tipo = frase.tipo() != null
                    ? frase.tipo()
                    : (frase.fuenteId() != null && !frase.fuenteId().isBlank() ? TipoFrase.FUENTE : TipoFrase.ENLACE);

            if (tipo == TipoFrase.ENLACE) {
                if (DIGITO.matcher(texto).find()) {
                    descartes.add(donde + ": frase de enlace con cifras");
                    continue;
                }
                if (esCorreccionDeRespuestaAnterior(texto)) {
                    descartes.add(donde + ": frase de enlace que corrige o desmiente sin cita");
                    continue;
                }
                aprobadas.add(FraseRespuesta.enlace(texto));
                continue;
            }

            String fuenteId = frase.fuenteId() == null ? "" : frase.fuenteId().trim();
            if (tipo == TipoFrase.MEMORIA) {
                MemoriaCliente memoria = entregas.memorias().get(fuenteId);
                if (memoria == null) {
                    descartes.add(donde + ": referencia de memoria " + (fuenteId.isEmpty() ? "ausente" : fuenteId)
                            + " no se entregó en este turno");
                    continue;
                }
                String motivoDescarte = null;
                if (REGLA_DE_POLITICA.matcher(texto).find()) {
                    motivoDescarte = donde + ": frase de memoria que afirma reglas de una política";
                } else if (!cifras(memoria.contenidoParaAgente()).containsAll(cifras(texto))) {
                    motivoDescarte = donde + ": cifra ausente en la memoria " + fuenteId;
                } else if (AFIRMACION_DE_REGLA_EN_MEMORIA.matcher(texto).find()) {
                    motivoDescarte = donde + ": frase de memoria que afirma reglas de una política";
                } else if (tieneNegacionAjena(texto, memoria.contenidoParaAgente())) {
                    motivoDescarte = donde + ": negación ausente en la memoria " + fuenteId;
                } else if (pierdeNegacionDeLaOracionQueLaRespalda(texto, memoria.contenidoParaAgente())) {
                    motivoDescarte = donde + ": la frase no conserva la negación de la memoria " + fuenteId;
                } else if (!palabrasRespaldadasEnMemoria(texto, memoria.contenidoParaAgente())) {
                    motivoDescarte = donde + ": palabras sin respaldo en la memoria " + fuenteId;
                }
                if (motivoDescarte != null) {
                    if (REGLA_DE_POLITICA.matcher(memoria.contenidoParaAgente()).find()
                            || AFIRMACION_DE_REGLA_EN_MEMORIA.matcher(memoria.contenidoParaAgente()).find()) {
                        descartes.add(motivoDescarte);
                        continue;
                    }
                    log.info("Frase de memoria sustituida por el contenido aprobado en {}.", donde);
                    texto = memoria.contenidoParaAgente();
                }
                if (!memoriasMostradas.add(memoria.id() + "\n" + normalizar(texto))) {
                    continue;
                }
                // La memoria cuenta como respaldo de sus cifras: se agrega a los datos citados.
                datosCitados.put(fuenteId, memoria.contenidoParaAgente());
                aprobadas.add(FraseRespuesta.memoria(texto, memoria.id()));
                continue;
            }
            if (tipo == TipoFrase.CONVERSACION) {
                String motivoDescarte = revisarRecuerdo(texto, entregas.eventosConversacion());
                if (motivoDescarte != null) {
                    descartes.add(donde + ": " + motivoDescarte);
                    continue;
                }
                // El recuerdo no aporta cifras al resto de la respuesta ni cuenta como cita documental.
                aprobadas.add(FraseRespuesta.conversacion(texto));
                continue;
            }
            if (tipo == TipoFrase.DATO) {
                String resultado = resultadosHerramientas.get(fuenteId);
                if (resultado == null) {
                    descartes.add(donde + ": referencia DATO " + (fuenteId.isEmpty() ? "ausente" : fuenteId)
                            + " no salió de una herramienta en este turno");
                    continue;
                }
                Set<String> cifrasHerramienta = cifras(resultado);
                if (!cifrasHerramienta.containsAll(cifras(texto))) {
                    descartes.add(donde + ": cifra ausente en el resultado de " + fuenteId);
                    continue;
                }
                datosCitados.put(fuenteId, resultado);
                aprobadas.add(FraseRespuesta.dato(texto, fuenteId));
                continue;
            }

            if (tipo != TipoFrase.FUENTE) {
                descartes.add(donde + ": tipo de frase no admitido");
                continue;
            }
            ResultadoFuente fuente = enviadas.get(fuenteId);
            if (fuente == null) {
                descartes.add(donde + ": cita " + (fuenteId.isEmpty() ? "ausente" : fuenteId) + " no se envió en este turno");
                continue;
            }
            if (!esVigente.test(fuente)) {
                descartes.add(donde + ": cita " + fuenteId + " no está vigente");
                continue;
            }
            String cita = frase.citaTextual() == null ? "" : frase.citaTextual().trim();
            String citaNormalizada = normalizar(cita);
            if (contarPalabras(citaNormalizada) < palabrasMinimasCita) {
                descartes.add(donde + ": la frase copiada de " + fuenteId + " es demasiado corta");
                continue;
            }
            if (!contieneCita(fuente, citaNormalizada)) {
                descartes.add(donde + ": la frase copiada no está en " + fuenteId);
                continue;
            }
            citas.putIfAbsent(fuente.id(), fuente);
            aprobadas.add(new FraseRespuesta(texto, TipoFrase.FUENTE, fuente, cita));
        }
        return List.copyOf(aprobadas);
    }

    @SafeVarargs
    private String buscarCifraSinRespaldo(
            String consulta,
            Iterable<ResultadoFuente> fuentesCitadas,
            Iterable<String> datosCitados,
            List<FraseRespuesta>... secciones
    ) {
        Set<String> permitidas = new HashSet<>(cifras(consulta));
        for (ResultadoFuente fuente : fuentesCitadas) {
            permitidas.addAll(cifras(textoDeFuente(fuente)));
        }
        for (String dato : datosCitados) {
            permitidas.addAll(cifras(dato));
        }
        for (List<FraseRespuesta> seccion : secciones) {
            for (FraseRespuesta frase : seccion) {
                // Las cifras de un recuerdo ya se comprobaron contra su evento original;
                // no se amplían a las demás frases de la respuesta.
                if (frase.esConversacion()) {
                    continue;
                }
                for (String cifra : cifras(frase.texto())) {
                    if (!permitidas.contains(cifra)) {
                        return cifra;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Una enumeración se conserva si consta entera en un fragmento de su autor. Si no consta,
     * se comprueba cada coordinada por separado, sin propagar la atribución a otra aseveración.
     */
    private static @Nullable String revisarRecuerdo(String texto, List<SessionEvent> eventos) {
        if (eventos == null || eventos.isEmpty()) {
            return "no hay eventos de esta conversación que la respalden";
        }
        String motivo = revisarProposiciones(texto, eventos, false);
        if (motivo != null && COORDINACION.matcher(texto).find()) {
            return revisarProposiciones(texto, eventos, true);
        }
        return motivo;
    }

    private static @Nullable String revisarProposiciones(String texto, List<SessionEvent> eventos,
            boolean separarCoordinadas) {
        StringBuilder andamiaje = new StringBuilder();
        List<String> proposiciones = new ArrayList<>();
        for (String fragmento : dividirProposiciones(texto, separarCoordinadas)) {
            if (esAndamiajeDeAtribucion(fragmento)) {
                andamiaje.append(fragmento).append(' ');
            } else {
                proposiciones.add(andamiaje.append(fragmento).toString().strip());
                andamiaje.setLength(0);
            }
        }
        if (!andamiaje.isEmpty()) {
            proposiciones.add(andamiaje.toString().strip());
        }
        for (String proposicion : proposiciones) {
            String motivo = revisarProposicion(proposicion, eventos);
            if (motivo != null) {
                return motivo;
            }
        }
        return proposiciones.isEmpty() ? "no consta ninguna proposición" : null;
    }

    private static final Set<String> NEXOS_CAUSALES = Set.of("but", "because", "although", "then", "pero", "sino", "aunque", "porque", "pues", "entonces");
    private static final Pattern COORDINACION = Pattern.compile("(?iu)\\b(?:and|or|y|e|o|u)\\b");

    /** Divide el recuerdo en fragmentos de proposición protegiendo las citas literales. */
    private static List<String> dividirProposiciones(String texto, boolean separarCoordinadas) {
        List<String> fragmentos = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean enCita = false;
        boolean enInterrogacion = false;
        char cierreCita = 0;
        int i = 0;
        while (i < texto.length()) {
            char c = texto.charAt(i);
            if (enCita) {
                actual.append(c);
                if (c == cierreCita) {
                    enCita = false;
                }
                i++;
                continue;
            }
            if (c == '«' || c == '“') {
                enCita = true;
                cierreCita = c == '«' ? '»' : '”';
                actual.append(c);
                i++;
                continue;
            }
            if (c == '¿') {
                enInterrogacion = true;
                actual.append(c);
                i++;
                continue;
            }
            if (c == '?') {
                enInterrogacion = false;
                actual.append(c);
                cerrarFragmento(fragmentos, actual);
                i++;
                continue;
            }
            if (enInterrogacion) {
                actual.append(c);
                i++;
                continue;
            }
            if ((c == '.' || c == ',') && i > 0 && i + 1 < texto.length()
                    && Character.isDigit(texto.charAt(i - 1)) && Character.isDigit(texto.charAt(i + 1))) {
                actual.append(c);
                i++;
                continue;
            }
            if (c == '.' || c == '!' || c == '…' || c == ':' || c == ';' || c == ',') {
                actual.append(c);
                cerrarFragmento(fragmentos, actual);
                i++;
                continue;
            }
            if (c == '(' || c == '[') {
                cerrarFragmento(fragmentos, actual);
                actual.append(c);
                i++;
                continue;
            }
            if (c == ')' || c == ']') {
                cerrarFragmento(fragmentos, actual);
                actual.append(c);
                cerrarFragmento(fragmentos, actual);
                i++;
                continue;
            }
            if ((c == '—' || c == '–' || c == '‒' || c == '−' || c == '-') && i > 0 && texto.charAt(i - 1) == ' ') {
                cerrarFragmento(fragmentos, actual);
                i++;
                continue;
            }
            if (c == ' ') {
                String nexo = siguientePalabra(texto, i + 1);
                if (NEXOS_CAUSALES.contains(nexo) || (separarCoordinadas && COORDINACION.matcher(nexo).matches())) {
                    cerrarFragmento(fragmentos, actual);
                    i += 1 + nexo.length();
                    continue;
                }
            }
            actual.append(c);
            i++;
        }
        cerrarFragmento(fragmentos, actual);
        return fragmentos;
    }

    private static void cerrarFragmento(List<String> fragmentos, StringBuilder actual) {
        String texto = actual.toString().strip();
        if (!texto.isEmpty() && texto.chars().anyMatch(Character::isLetterOrDigit)) {
            fragmentos.add(texto);
        }
        actual.setLength(0);
    }

    private static String siguientePalabra(String texto, int desde) {
        int fin = desde;
        while (fin < texto.length() && Character.isLetter(texto.charAt(fin))) {
            fin++;
        }
        return quitarAcentos(texto.substring(desde, fin).toLowerCase(Locale.ROOT));
    }

    private static List<String> dividirClausulas(String texto) {
        List<String> clausulas = new ArrayList<>();
        for (String parte : SEPARADOR_DE_CLAUSULAS.split(texto)) {
            if (!parte.isBlank()) {
                clausulas.add(parte.strip());
            }
        }
        return clausulas;
    }

    /** Un segmento es andamiaje si todas sus palabras son funcionales o de atribución y no lleva cifras. */
    private static boolean esAndamiajeDeAtribucion(String clausula) {
        if (!cifras(clausula).isEmpty()) {
            return false;
        }
        for (String palabra : palabras(clausula)) {
            if (!ANDAMIAJE_DE_ATRIBUCION.contains(palabra)) {
                return false;
            }
        }
        return true;
    }

    private static final Set<String> ANDAMIAJE_DE_ATRIBUCION;
    static {
        Set<String> union = new HashSet<>(CONECTORES_CONVERSACION);
        union.addAll(FUNCIONALES_MEMORIA);
        ANDAMIAJE_DE_ATRIBUCION = Set.copyOf(union);
    }

    private static String quitarAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static @Nullable String revisarProposicion(String texto, List<SessionEvent> eventos) {
        String limpio = normalizar(texto);
        boolean autorOperador = AUTOR_OPERADOR.matcher(limpio).find();
        boolean autorCopiloto = AUTOR_COPILOTO.matcher(limpio).find();
        boolean agentePregunta = PREGUNTA_DEL_AGENTE.matcher(limpio).find();
        boolean operadorAfirmacion = OPERADOR_AFIRMA.matcher(limpio).find();
        // Una cita histórica explícita («me dijiste que el plazo era de 30 días») reporta lo dicho
        // en un turno anterior y puede nombrar reglas o plazos si el evento lo respalda. Los
        // importes y el estado actual siguen exigiendo fuente o herramienta de este turno.
        boolean citaHistorica = autorOperador || autorCopiloto;
        if (IMPORTE_EN_RECUERDO.matcher(limpio).find()
                || ESTADO_ACTUAL_EN_RECUERDO.matcher(limpio).find()
                || (!citaHistorica && (REGLA_DE_POLITICA.matcher(limpio).find()
                        || AFIRMACION_DE_REGLA_EN_MEMORIA.matcher(limpio).find()))) {
            return "recuerdo que afirma política, producto, plazo o estado actual: exige respaldo de este turno";
        }
        boolean afirmaPrimera = PRIMERA_EN_RECUERDO.matcher(limpio).find();
        MessageType autorPrimera = autorCopiloto && !autorOperador ? MessageType.ASSISTANT : MessageType.USER;
        int primeraPosicion = primeraPosicionDe(eventos, autorPrimera);
        List<String> contenido = contenidoDelRecuerdo(limpio);
        boolean respaldoOperador = false;
        boolean respaldoCopiloto = false;
        int posicion = -1;
        for (SessionEvent ev : eventos) {
            if (ev.isSynthetic() || !ev.hasMessage() || ev.hasToolCalls()) {
                continue;
            }
            MessageType autor = ev.getMessageType();
            if (autor != MessageType.USER && autor != MessageType.ASSISTANT) {
                continue;
            }
            posicion++;
            if (autorOperador && !autorCopiloto && autor != MessageType.USER) {
                continue;
            }
            if (autorCopiloto && !autorOperador && autor != MessageType.ASSISTANT) {
                continue;
            }
            // «Lo primero que…» solo puede respaldarlo el primer evento de ese autor: la segunda
            // pregunta nunca puede presentarse como primera.
            if (afirmaPrimera && (autor != autorPrimera || posicion != primeraPosicion)) {
                continue;
            }
            String textoEvento = ev.getMessage().getText();
            if (textoEvento == null || textoEvento.isBlank()) {
                continue;
            }
            // Se contrasta con cada fragmento original del evento cuya naturaleza encaje con la
            // atribución: una respuesta mixta («Tienes 30 días. ¿Necesitas ayuda?») acredita el
            // plazo como respuesta y la ayuda como pregunta, nunca al revés.
            for (String fragmento : fragmentosDe(textoEvento)) {
                if (!naturalezaCompatible(fragmento, autor, autorOperador, autorCopiloto,
                        operadorAfirmacion, agentePregunta)) {
                    continue;
                }
                if (!cifras(fragmento).containsAll(cifras(texto))
                        || tieneNegacionAjena(texto, fragmento)
                        || pierdeNegacionDeLaOracionQueLaRespalda(texto, fragmento)
                        || !respaldaSecuencia(contenido, fragmento)) {
                    continue;
                }
                respaldoOperador |= autor == MessageType.USER;
                respaldoCopiloto |= autor == MessageType.ASSISTANT;
                break;
            }
        }
        // Cada atribución se prueba con su autor: «me preguntaste y te respondí» exige pregunta
        // del operador Y respuesta del agente que respalden la frase.
        boolean respaldado = autorOperador && autorCopiloto
                ? respaldoOperador && respaldoCopiloto
                : respaldoOperador || respaldoCopiloto;
        if (!respaldado) {
            if (afirmaPrimera) {
                return "no consta como lo primero de esta conversación con ese autor";
            }
            return autorOperador || autorCopiloto
                    ? "no consta en los eventos de esta conversación con ese autor"
                    : "no consta en los eventos de esta conversación";
        }
        return null;
    }

    /** Un evento es pregunta si lleva signos de interrogación o empieza con fórmula interrogativa. */
    private static boolean esPregunta(String texto) {
        return texto.indexOf('?') >= 0 || texto.indexOf('¿') >= 0
                || INICIO_INTERROGATIVO.matcher(quitarAcentos(normalizar(texto))).find();
    }

    /** Oraciones de un evento, protegiendo las interrogativas «¿…?» de cortes internos. */
    private static List<String> fragmentosDe(String texto) {
        List<String> fragmentos = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean enPregunta = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '¿') {
                cerrarFragmento(fragmentos, actual);
                enPregunta = true;
            }
            actual.append(c);
            if (c == '?') {
                enPregunta = false;
                cerrarFragmento(fragmentos, actual);
            } else if (!enPregunta && (c == '!' || c == '…' || c == ';'
                    || (c == '.' && (i + 1 == texto.length() || !Character.isDigit(texto.charAt(i + 1)))))) {
                cerrarFragmento(fragmentos, actual);
            }
        }
        cerrarFragmento(fragmentos, actual);
        return fragmentos;
    }

    /**
     * La naturaleza del fragmento debe coincidir con la atribución: «te pregunté» exige pregunta
     * del agente; «te respondí»/«me dijiste» exigen respuesta suya; «me preguntaste» exige
     * pregunta del operador. Sin atribución solo se admiten afirmaciones.
     */
    private static boolean naturalezaCompatible(String fragmento, MessageType autorEvento,
            boolean autorOperador, boolean autorCopiloto, boolean operadorAfirmacion,
            boolean agentePregunta) {
        boolean pregunta = esPregunta(fragmento);
        boolean requierePregunta = autorEvento == MessageType.ASSISTANT
                ? autorCopiloto && agentePregunta
                : autorOperador && !operadorAfirmacion;
        return pregunta == requierePregunta;
    }

    /** Posición del primer evento USER o ASSISTANT válido, o {@code -1} si no hay. */
    private static int primeraPosicionDe(List<SessionEvent> eventos, MessageType tipo) {
        int posicion = -1;
        for (SessionEvent ev : eventos) {
            if (ev.isSynthetic() || !ev.hasMessage() || ev.hasToolCalls()) {
                continue;
            }
            MessageType autor = ev.getMessageType();
            if (autor != MessageType.USER && autor != MessageType.ASSISTANT) {
                continue;
            }
            posicion++;
            if (autor == tipo) {
                return posicion;
            }
        }
        return -1;
    }

    /** Solo se elimina la introducción. Los verbos, nexos y cifras del contenido conservan su lugar. */
    private static final String ATRIBUCION = "(?:" + AUTOR_OPERADOR.pattern() + "|" + AUTOR_COPILOTO.pattern() + ")";
    private static final Pattern INTRODUCCION_RECUERDO = Pattern.compile(
            "^(?:(?:first|at the beginning|lo primero que|al inicio|al comienzo|al principio) )?"
            + ATRIBUCION + "(?: (?:y )?" + ATRIBUCION + ")?"
            + "(?: fue)?(?: that| whether| about| if| que| si| sobre| por)?\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern TERMINO = Pattern.compile("\\p{L}+|" + NUMERO.pattern());
    private static final Set<String> ARTICULOS = Set.of("el", "la", "los", "las", "un", "una", "unos", "unas");

    private static List<String> contenidoDelRecuerdo(String texto) {
        String contenido = INTRODUCCION_RECUERDO.matcher(texto).replaceFirst("");
        return secuencia(contenido);
    }

    private static List<String> secuencia(String texto) {
        List<String> resultado = new ArrayList<>();
        Matcher palabras = TERMINO.matcher(normalizar(texto));
        while (palabras.find()) {
            String termino = palabras.group();
            if (Character.isDigit(termino.charAt(0))) {
                resultado.add(canonica(termino));
            } else if (!ARTICULOS.contains(termino)) {
                resultado.add(termino.equals("era") ? "es" : termino);
            }
        }
        return resultado;
    }

    private static boolean respaldaSecuencia(List<String> contenido, String fragmento) {
        if (contenido.isEmpty() || contenido.stream().allMatch(ANDAMIAJE_DE_ATRIBUCION::contains)) {
            return false;
        }
        List<String> original = secuencia(fragmento);
        if (Collections.indexOfSubList(original, contenido) >= 0) {
            return true;
        }
        if (!esPregunta(fragmento)) {
            return false;
        }
        String pregunta = normalizar(fragmento);
        // El tema puede omitir el verbo de «cuántos días tengo para…».
        String tema = pregunta.replaceAll("\\b(?:tengo|tienes|tiene|tenemos|tienen) para\\b", "para");
        if (!tema.equals(pregunta) && Collections.indexOfSubList(secuencia(tema), contenido) >= 0) {
            return true;
        }
        return repiteVerboDeEnumeracion(pregunta, contenido);
    }

    /** «¿Verbo + objeto y objeto?» permite repetir el mismo verbo delante del segundo objeto. */
    private static boolean repiteVerboDeEnumeracion(String pregunta, List<String> contenido) {
        String[] palabras = pregunta.split(" ");
        if (palabras.length < 6 || !ARTICULOS.contains(palabras[1])) {
            return false;
        }
        for (int i = 3; i < palabras.length - 2; i++) {
            if (COORDINACION.matcher(palabras[i]).matches() && ARTICULOS.contains(palabras[i + 1])) {
                List<String> expandida = new ArrayList<>(List.of(palabras));
                expandida.add(i + 1, palabras[0]);
                return secuencia(String.join(" ", expandida)).equals(contenido);
            }
        }
        return false;
    }

    /** Todo el texto de una fuente en que puede estar una frase copiada o una cifra. */
    static String textoDeFuente(ResultadoFuente fuente) {
        StringBuilder sb = new StringBuilder();
        for (String parte : new String[] {
                fuente.etiquetaCita(), fuente.titulo(), fuente.tituloSeccion(),
                fuente.fragmento(), fuente.condiciones(), fuente.contenidoCompleto()}) {
            if (parte != null && !parte.isBlank()) {
                sb.append(parte).append('\n');
            }
        }
        return sb.toString();
    }

    /**
     * Normaliza para comparar una frase copiada con su fuente: Unicode NFC, minúsculas,
     * comillas y guiones simples, espacios unificados y sin puntuación en los extremos.
     */
    static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = Normalizer.normalize(texto, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .replaceAll("[“”«»„]", "\"")
                .replaceAll("[‘’]", "'")
                .replaceAll("[‐‑–—]", "-")
                .replaceAll("\\p{Zs}+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return t.replaceAll("^[\\s.,;:\"'¡!¿?()]+|[\\s.,;:\"'¡!¿?()]+$", "");
    }

    static boolean esCorreccionDeRespuestaAnterior(String texto) {
        String limpio = normalizar(texto);
        return RECTIFICACION_EN.matcher(limpio).find() || CORRECCION_EXPLICITA.matcher(limpio).find()
                || (REFERENCIA_A_RESPUESTA_ANTERIOR.matcher(limpio).find() && DESMENTIDO.matcher(limpio).find());
    }

    private static boolean contieneCita(ResultadoFuente fuente, String cita) {
        String original = normalizar(textoDeFuente(fuente));
        if (!"en".equals(fuente.idioma())) return original.contains(cita);
        // No admitir recortes de una palabra, una contracción o un número compuesto.
        return Pattern.compile("(?<![\\p{L}\\p{N}'-])" + Pattern.quote(cita) + "(?![\\p{L}\\p{N}'-])")
                .matcher(original).find();
    }

    private static int contarPalabras(String textoNormalizado) {
        return (int) PALABRA_CITA.matcher(textoNormalizado).results().count();
    }

    /**
     * La frase se compara con la oración de la memoria que comparte más palabras de contenido.
     * Si esa oración niega algo, la frase tiene que conservar una negación. Si hay empate o
     * ninguna oración la respalda, se rechaza.
     */
    private static boolean pierdeNegacionDeLaOracionQueLaRespalda(String textoFrase, String textoMemoria) {
        if (textoMemoria == null || textoMemoria.isBlank()) {
            return true;
        }
        Set<String> contenidoFrase = palabrasDeContenido(textoFrase);
        int mejor = 0;
        boolean algunaEmpatadaNiega = false;
        for (String oracion : textoMemoria.split("(?<=[.!?])\\s+")) {
            if (oracion.isBlank()) {
                continue;
            }
            int puntaje = 0;
            Set<String> contenidoOracion = palabrasDeContenido(oracion);
            for (String palabra : contenidoFrase) {
                if (estaEnMemoria(palabra, contenidoOracion)) {
                    puntaje++;
                }
            }
            if (puntaje > mejor) {
                mejor = puntaje;
                algunaEmpatadaNiega = tieneNegacion(oracion);
            } else if (puntaje == mejor && puntaje > 0 && tieneNegacion(oracion)) {
                algunaEmpatadaNiega = true;
            }
        }
        if (mejor == 0) {
            return true;
        }
        return algunaEmpatadaNiega && !tieneNegacion(textoFrase);
    }

    private static boolean tieneNegacion(String texto) {
        for (String palabra : palabras(texto)) {
            if (NEGACIONES_MEMORIA.contains(palabra)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> palabrasDeContenido(String texto) {
        Set<String> resultado = new HashSet<>();
        for (String palabra : palabras(texto)) {
            if (!FUNCIONALES_MEMORIA.contains(palabra)
                    && !CONECTORES_MEMORIA.contains(palabra)
                    && !NEGACIONES_MEMORIA.contains(palabra)) {
                resultado.add(palabra);
            }
        }
        return resultado;
    }

    private static boolean tieneNegacionAjena(String textoFrase, String textoMemoria) {
        Set<String> enMemoria = palabras(textoMemoria);
        for (String palabra : palabras(textoFrase)) {
            if (NEGACIONES_MEMORIA.contains(palabra) && !enMemoria.contains(palabra)) {
                return true;
            }
        }
        return false;
    }

    private static boolean palabrasRespaldadasEnMemoria(String textoFrase, String textoMemoria) {
        Set<String> enMemoria = palabras(textoMemoria);
        boolean tieneContenidoDeMemoria = false;
        for (String palabra : palabras(textoFrase)) {
            boolean esConectorOFuncional = FUNCIONALES_MEMORIA.contains(palabra)
                    || CONECTORES_MEMORIA.contains(palabra);
            boolean respaldada = estaEnMemoria(palabra, enMemoria);
            if (!respaldada && !esConectorOFuncional) {
                return false;
            }
            if (respaldada && !esConectorOFuncional) {
                tieneContenidoDeMemoria = true;
            }
        }
        return tieneContenidoDeMemoria;
    }

    private static boolean estaEnMemoria(String palabra, Set<String> enMemoria) {
        return enMemoria.stream().anyMatch(candidate -> compartenRaiz(palabra, candidate));
    }

    private static boolean compartenRaiz(String primera, String segunda) {
        if (primera.length() < 5 || segunda.length() < 5) {
            return primera.equals(segunda);
        }
        return primera.regionMatches(0, segunda, 0, 5);
    }

    private static Set<String> palabras(String texto) {
        Set<String> resultado = new HashSet<>();
        if (texto == null) {
            return resultado;
        }
        String limpio = Normalizer.normalize(texto, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        // La negación de una contracción debe sobrevivir a la tokenización de memoria.
        limpio = limpio.replaceAll("n['’]t\\b", " not");
        Matcher m = PALABRA.matcher(limpio);
        while (m.find()) {
            resultado.add(m.group());
        }
        return resultado;
    }

    /**
     * Cifras de un texto en forma canónica: sin decimales en cero, sin separadores y sin
     * ceros a la izquierda. «1,250.00», «1.250» y «1250» dan «1250»; «WM-0016» da «16».
     */
    static Set<String> cifras(String texto) {
        Set<String> resultado = new HashSet<>();
        if (texto == null) {
            return resultado;
        }
        Matcher m = NUMERO.matcher(texto);
        while (m.find()) {
            resultado.add(canonica(m.group()));
        }
        return resultado;
    }

    static String canonica(String numero) {
        String sinDecimalesCero = numero.replaceAll("[.,]0{1,2}$", "");
        String soloDigitos = sinDecimalesCero.replaceAll("[.,]", "");
        String sinCeros = soloDigitos.replaceFirst("^0+(?=\\d)", "");
        return sinCeros;
    }
}

package cloud.bigfito.rag.service.copiloto;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Clasificación léxica de la consulta del operador antes del corte por relevancia (RF-56):
 * cortesía, capacidades, aclaración, tema ajeno a Wellmart y recuerdo de la propia conversación.
 * Solo reconoce mensajes completos de esos tipos: un saludo mixto con una pregunta de fondo
 * («Hola, ¿cuántos días tengo para devolver?») sigue el flujo normal de fuentes y verificación.
 */
public enum IntencionConversacion {
    CORTESIA,
    CAPACIDADES,
    ACLARACION,
    TEMA_AJENO,
    RECUERDO,
    CONSULTA;

    private static final String CORTESIAS =
            "hola|buenas|buenos dias|buen dia|buenas tardes|buenas noches|gracias|muchas gracias|mil gracias"
            + "|adios|hasta luego|hasta pronto|nos vemos|que tal|hey|saludos|ok|okey|de acuerdo|perfecto|entendido|listo";
    private static final String SEPARADOR_SALUDO = "[\\s,.:;!?…]+";
    private static final Pattern CORTESIA_TOTAL = Pattern.compile(
            "^(?:" + CORTESIAS + ")(?:" + SEPARADOR_SALUDO + "(?:" + CORTESIAS + "))*$");
    private static final Pattern PREFIJO_CORTESIA = Pattern.compile(
            "^(?:(?:" + CORTESIAS + ")" + SEPARADOR_SALUDO + ")+");
    private static final Pattern CAPACIDADES_TOTAL = Pattern.compile(
            "^(?:que puedes hacer(?: por mi)?|(?:en que|como) (?:puedes|me puedes) ayudar(?:me)?|para que sirves"
            + "|que funciones tienes|en que me ayudas|que haces)(?: por favor)?$");
    private static final Pattern ACLARACION_TOTAL = Pattern.compile(
            "^(?:no (?:entendi|comprendo|me queda claro|me quedo claro)|que significa eso|a que te refieres"
            + "|que quieres decir|puedes explicarlo mejor|no me quedo con nada)(?: por favor)?$");
    // La coincidencia completa evita sustituir solicitudes concretas sobre plazos, productos o excepciones.
    private static final Pattern DEVOLUCIONES_GENERALES = Pattern.compile(
            "(?:(?:(?:el cliente |la clienta |un cliente |una clienta )?(?:tiene|tengo|tenemos) "
            + "(?:algunas? |unas? )?(?:preguntas?|dudas?|consultas?) (?:sobre|acerca de|respecto a)"
            + "|(?:quiero |necesito )?informacion sobre|cual(?:es)? (?:es|son)|como (?:funciona|funcionan)"
            + "|que (?:dice|dicen)|explicame) )?"
            + "(?:(?:las?|nuestras?|sus?|una) )?(?:politicas? (?:general(?:es)? )?de )?devolucion(?:es)?"
            + "(?: de productos?)?(?: (?:de|en) wellmart)?(?: por favor)?");

    // Una interacción anterior se consulta mediante las memorias aprobadas del cliente (RF-04).
    // No es un turno del chat activo ni implica consultar el estado actual de un pedido.
    private static final Pattern INTERACCION_ANTERIOR = Pattern.compile(
            "\\b(?:(?:conversacion|llamada|sesion|chat) (?:anterior|pasad[oa]|previ[oa])"
            + "|(?:anterior|ultim[oa]|pasad[oa]|previ[oa]) (?:conversacion|llamada|sesion|chat))\\b");
    private static final Pattern PATRON_RECUERDO = Pattern.compile(
            "\\b(?:lo primero que|que fue lo primero|cual fue (?:lo primero|mi primera|la primera)"
            + "|mi primera (?:pregunta|consulta)|primera pregunta que|que (?:te|me) (?:pregunte|preguntaste|dije|dijiste|indicaste|indique|respondiste)"
            + "|que hablamos|lo que hablamos|que pregunte antes|que te pregunte|que me dijiste|que me respondiste"
            + "|recuerdas (?:que|lo que)|te acuerdas (?:de que|que))\\b");
    /** Consulta del estado de un pedido sin folio: con cliente identificado solo falta el folio. */
    private static final Pattern PATRON_ESTADO_PEDIDO = Pattern.compile(
            "\\b(?:estado|estatus|seguimiento|rastreo)\\s+(?:de\\s+|del\\s+)?(?:mi|el|tu|un)\\s+(?:pedido|orden|compra)\\b"
            + "|\\b(?:rastrear|rastrar)\\s+(?:mi|el|tu|un)\\s+(?:pedido|orden|compra|paquete)\\b"
            + "|\\bdonde\\s+(?:esta|se\\s+encuentra)\\s+(?:mi|el|tu)\\s+(?:pedido|orden|compra|paquete)\\b");
    private static final Pattern FOLIO_EN_CONSULTA = Pattern.compile(
            "\\bwm-\\d{2,}\\b|\\bfolio\\s*:?\\s*(?:numero\\s+|no\\.?\\s*)?\\d{2,}\\b");
    // Distinguir la consulta de datos concretos de las instrucciones generales de compra o acceso.
    private static final Pattern DATOS_PRIVADOS = Pattern.compile(
            "\\b(?:pedido|orden)\\s+(?:numero\\s+|#)?\\d+\\b"
            + "|\\b(?:mis|sus) (?:pedidos|compras|ordenes|datos de cuenta)\\b"
            + "|\\b(?:pedidos|compras|cuenta|datos|saldo|direccion|correo|telefono) (?:del cliente|de la clienta|de mi cuenta|de su cuenta)\\b"
            + "|\\b(?:mi|su) (?:saldo|ultimo pedido|ultima compra|numero de cuenta)\\b"
            + "|\\b(?:muestrame|consulta|ver|dame|revisa|busca|localiza|como va|cuando llega|cuanto pague por"
            + "|estado de|datos de|guia de|detalle de|saldo (?:hay )?(?:de|en)|movimientos de)"
            + " (?:el|la|mi|su|este|ese) (?:pedido|envio|paquete|orden|compra|cuenta)\\b");
    private static final Pattern PATRON_TEMA_AJENO = Pattern.compile(
            "\\b(?:mundial|futbol|capital de|receta|clima|bitcoin|criptomoneda|pelicula|ajedrez|vuelo|relatividad"
            + "|horoscopo|zodiaco|videojuego|minecraft|pokemon|presidente|elecciones|coche|automovil|motocicleta"
            + "|religion|horoscopo|tarea escolar|teoria de la relatividad)\\b");

    private static final Pattern SKU = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])WM-[A-Z]{2}-[0-9]{4}(?![\\p{L}\\p{N}_-])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRECIO = Pattern.compile(
            "\\b(?:precio|costo|cuanto (?:cuesta|vale|sale))\\b");
    private static final Pattern GUIA = Pattern.compile(
            "(?:(?:y|entonces|tambien) )?(?:(?:cual es|me das|dame|me dices|necesito|tienes) )?"
            + "(?:(?:el|la|su|mi) )?(?:(?:numero|codigo) de )?(?:guia|rastreo|seguimiento)"
            + "(?: (?:del pedido|del envio|de ese pedido|de mi pedido))?(?: por favor)?");

    /** Reconoce un único SKU completo. Un folio de pedido o una subcadena no son un SKU. */
    static Optional<String> skuParaPrecio(String consulta) {
        if (!PRECIO.matcher(normalizar(consulta)).find()) {
            return Optional.empty();
        }
        var coincidencias = SKU.matcher(consulta);
        if (!coincidencias.find()) {
            return Optional.empty();
        }
        String sku = coincidencias.group().toUpperCase(Locale.ROOT);
        return coincidencias.find() ? Optional.empty() : Optional.of(sku);
    }

    static boolean pideGuiaDelPedidoAnterior(String consulta) {
        return GUIA.matcher(normalizar(consulta)).matches();
    }

    static boolean requiereCliente(String consulta) {
        String texto = normalizar(consulta);
        return FOLIO_EN_CONSULTA.matcher(texto).find() || DATOS_PRIVADOS.matcher(texto).find()
                || PATRON_ESTADO_PEDIDO.matcher(texto).find() || GUIA.matcher(texto).matches();
    }

    static boolean pideOrientacionDevoluciones(String consulta) {
        String texto = PREFIJO_CORTESIA.matcher(normalizar(consulta)).replaceFirst("");
        return DEVOLUCIONES_GENERALES.matcher(texto).matches();
    }

    /** Clasifica la consulta completa; ante la duda devuelve {@link #CONSULTA} y sigue el flujo normal. */
    public static IntencionConversacion clasificar(String consulta) {
        if (consulta == null || consulta.isBlank()) {
            return CONSULTA;
        }
        String limpio = normalizar(consulta);
        if (limpio.isEmpty()) {
            return CONSULTA;
        }
        if (INTERACCION_ANTERIOR.matcher(limpio).find()) {
            return CONSULTA;
        }
        if (PATRON_RECUERDO.matcher(limpio).find()) {
            return RECUERDO;
        }
        if (CORTESIA_TOTAL.matcher(limpio).matches()) {
            return CORTESIA;
        }
        String sinCortesia = PREFIJO_CORTESIA.matcher(limpio).replaceFirst("");
        if (CAPACIDADES_TOTAL.matcher(sinCortesia).matches()) {
            return CAPACIDADES;
        }
        if (ACLARACION_TOTAL.matcher(sinCortesia).matches()) {
            return ACLARACION;
        }
        if (pideEstadoDePedidoSinFolio(limpio)) {
            return ACLARACION;
        }
        if (PATRON_TEMA_AJENO.matcher(limpio).find()) {
            return TEMA_AJENO;
        }
        return CONSULTA;
    }

    /**
     * La consulta pide el estado de un pedido y no trae folio: con cliente identificado, la
     * aclaración correcta es pedir únicamente el folio. Con folio sigue el flujo normal.
     */
    public static boolean pideEstadoDePedidoSinFolio(String consulta) {
        if (consulta == null || consulta.isBlank()) {
            return false;
        }
        String limpio = normalizar(consulta);
        return PATRON_ESTADO_PEDIDO.matcher(limpio).find()
                && !INTERACCION_ANTERIOR.matcher(limpio).find()
                && !FOLIO_EN_CONSULTA.matcher(limpio).find();
    }

    /** Minúsculas sin acentos ni puntuación de apertura/cierre, para comparar sin depender de la escritura. */
    static String normalizar(String texto) {
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String limpio = sinAcentos.toLowerCase(Locale.ROOT)
                .replaceAll("[¿¡\"'«»()\\[\\]]", " ")
                .replaceAll("[.,;:!?\u2026]+$", "")
                .replaceAll("\\s+", " ")
                .strip();
        return limpio;
    }
}

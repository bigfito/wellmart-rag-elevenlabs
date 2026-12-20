package cloud.bigfito.rag.service.memoriacliente;

import java.text.Normalizer;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Revisa en código, sin confiar en el modelo, que un texto que se va a recordar no lleve datos
 * personales ni sensibles (RF-04 y RF-28). Busca el dato, no el tema: nombrar una entrega, una
 * tarjeta, una dirección, un teléfono o una contraseña no basta; hace falta el valor (una calle
 * con número, unos dígitos, una clave). La salud es la excepción: basta con que la frase hable
 * del estado de una persona.
 * <p>
 * Antes de buscar dígitos se quitan folios, guías, fechas, importes y plazos. Se permiten los
 * correos que terminan exactamente en {@code @wellmart.example}, la línea {@code +00-800-000-0100},
 * las tiendas Wellmart con su ciudad y los folios que no son un teléfono. Ningún filtro de
 * palabras es exhaustivo: la revisión del operador sigue siendo la última barrera antes de guardar.
 */
public final class FiltroPrivacidadMemoria {

    private static final Pattern CORREO = Pattern.compile("[\\p{L}0-9._%+-]+@[\\p{L}0-9.-]+\\.[\\p{L}]{2,}");
    private static final Pattern CORREO_OFUSCADO = Pattern.compile(
            "\\b[\\p{L}0-9._%+-]+\\s+(?:arroba|at)\\s+[\\p{L}0-9.-]+\\s+punto\\s+[\\p{L}]{2,}\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
    /** Fechas numéricas ISO o día/mes/año que no deben confundirse con teléfonos. */
    private static final Pattern FECHA_NUMERICA = Pattern.compile(
            "\\b(?:19|20)\\d{2}[-/.](?:0?[1-9]|1[0-2])[-/.](?:0?[1-9]|[12]\\d|3[01])"
                    + "(?:[T\\s]\\d{2}:\\d{2}(?::\\d{2})?(?:Z|[+-]\\d{2}:?\\d{2})?)?\\b"
                    + "|\\b(?:0?[1-9]|[12]\\d|3[01])[-/.](?:0?[1-9]|1[0-2])[-/.](?:19|20)\\d{2}\\b");
    /** Prefijos reales de folios y productos de Wellmart, más guías explícitas de envío. */
    private static final Pattern FOLIO_O_GUIA = Pattern.compile(
            "\\b(?:wm(?:-(?:cc|fr|hg))?|ce|ae|rg)-\\d{3,12}\\b"
                    + "|\\b(?:guia|rastreo)\\s+(?:[a-z]{1,6}-?\\d{4,12}|\\d[a-z0-9]{5,15})\\b",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern FECHA_EN_PALABRAS = Pattern.compile(
            "\\b(?:el\\s+)?\\d{1,2}\\s+de\\s+(?:enero|febrero|marzo|abril|mayo|junio|julio|agosto|"
                    + "septiembre|setiembre|octubre|noviembre|diciembre)"
                    + "(?:\\s+(?:de\\s+)?(?:19|20)\\d{2})?\\b(?!\\s+#?\\d)");
    private static final Pattern IMPORTE_EN_TEXTO = Pattern.compile(
            "(?<!\\d)(?<!\\d[.,-])(?:"
                    + "\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?(?!\\d)(?![.,-]\\d)"
                    + "|\\d+\\.\\d{1,2}(?!\\d)(?![.,-]\\d)"
                    + "|\\d{1,7}\\s*(?:mxn|cop|pen|clp|ars|eur|pesos|euros|soles)\\b"
                    + ")");
    private static final Pattern PLAZO = Pattern.compile(
            "\\b(?:de\\s+|en\\s+)?\\d{1,3}(?:\\s+a\\s+\\d{1,3})?\\s+dias?(?:\\s+(?:habiles|naturales|calendario))?\\b");
    private static final Pattern CANTIDAD_CON_UNIDAD = Pattern.compile(
            "\\b\\d+(?:[.,]\\d+)?\\s*(?:ml|mg|g|kg|cm|mm|oz)\\b");
    private static final Pattern LINEA_OFICIAL = Pattern.compile("\\+?0{0,2}0-?800-?000-?0100");
    private static final String DIGITOS_LINEA_OFICIAL = "008000000100";
    private static final Pattern CORREO_OFICIAL = Pattern.compile("[\\p{L}0-9._%+-]+@wellmart\\.example");
    /**
     * Calle o vialidad con número y colonia («Reforma 222, Juárez», «Insurgentes Sur 1602»),
     * aunque no lleve la palabra «calle» o «avenida».
     */
    private static final Pattern CALLE_CON_NUMERO = Pattern.compile(
            "\\b[A-ZÁÉÍÓÚÑ][\\p{L}]+(?:\\s+(?:de(?:\\s+la)?|del|los|las|[A-ZÁÉÍÓÚÑ][\\p{L}]+)){0,3}"
                    + "\\s+\\d{1,5}\\s*,\\s*[A-ZÁÉÍÓÚÑ][\\p{L}]+"
                    + "|\\b[\\p{L}]{3,}\\s+(?:norte|sur|oriente|poniente|este|oeste)\\s+#?\\d{1,5}\\b",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern IDENTIFICACION_FORMATO = Pattern.compile(
            "\\b[a-z]{4}\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])[hm][a-z]{5}[a-z0-9]\\d\\b"
                    + "|\\b[a-zñ&]{3,4}\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])[a-z0-9]{3}\\b"
                    + "|\\b(?:20|23|24|27|30|33|34)-\\d{8}-\\d\\b"
                    + "|\\b\\d{1,2}\\.\\d{3}\\.\\d{3}-[\\dk]\\b"
                    + "|\\b\\d{7,8}-[\\dk]\\b"
                    + "|\\b(?:\\d{8}[a-z]|[xyz]\\d{7}[a-z])\\b",
            Pattern.UNICODE_CHARACTER_CLASS);
    /** Una secuencia de dígitos con espacios, guiones, puntos o paréntesis entre ellos. */
    private static final Pattern SECUENCIA_DE_DIGITOS = Pattern.compile("\\+?\\(?\\d[\\d\\s().-]*\\d");
    private static final Pattern IMPORTE = Pattern.compile("^\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?$|^\\d+\\.\\d{1,2}$");
    private static final Pattern TOKEN_ALFANUMERICO = Pattern.compile("[\\p{L}\\d]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final int DIGITOS_MINIMOS_TELEFONO = 7;
    private static final int DIGITOS_MINIMOS_TARJETA = 13;

    private static final java.util.Set<String> UNIDADES_PALABRA = java.util.Set.of(
            "cero", "uno", "un", "una", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve");
    private static final java.util.Set<String> ESPECIALES_DOS_DIGITOS = java.util.Set.of(
            "diez", "once", "doce", "trece", "catorce", "quince",
            "dieciseis", "diecisiete", "dieciocho", "diecinueve",
            "veinte", "veintiun", "veintiuno", "veintiuna", "veintidos", "veintitres",
            "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve");
    private static final java.util.Set<String> DECENAS_PALABRA = java.util.Set.of(
            "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa");
    private static final java.util.Set<String> CENTENAS_PALABRA = java.util.Set.of(
            "cien", "ciento", "doscientos", "doscientas", "trescientos", "trescientas",
            "cuatrocientos", "cuatrocientas", "quinientos", "quinientas",
            "seiscientos", "seiscientas", "setecientos", "setecientas",
            "ochocientos", "ochocientas", "novecientos", "novecientas");
    private static final java.util.Set<String> MULTIPLICADORES_DIGITO = java.util.Set.of("doble", "triple");

    private static final String ARTICULO_O_PREPOSICION =
            "(?:el|la|los|las|un|una|unos|unas|lo|al|del|"
                    + "a|ante|bajo|cabe|con|contra|de|desde|durante|en|entre|hacia|hasta|"
                    + "mediante|para|por|segun|sin|so|sobre|tras|versus|via|y|e|o|u)";
    private static final String PARTES_CUERPO_EXPR =
            "(?:piel|cara|ojos?|brazos?|manos?|labios?|cuello|garganta|cabeza|espalda|pecho|"
                    + "piernas?|pies|rostro|nariz|mejillas?|parpados?|cuero\\s+cabelludo)";

    private static final List<ReglaPalabras> REGLAS_DE_PALABRAS = List.of(
            new ReglaPalabras("una identificación oficial",
                    "\\b(?:rfc|curp|dni|rut|cuit|cuil|pasaporte|ine|ife|nss|cedula de (?:identidad|ciudadania)|"
                            + "documento de identidad)\\b"),
            new ReglaPalabras("una contraseña",
                    "\\b(?:contrasena|password|passcode|clave)\\b(?:\\s+\\p{L}+){0,6}\\s+es\\s+\\S{4,}"
                            + "|\\b(?:contrasena|password|passcode|clave)\\s*:\\s*\\S{4,}"
                            + "|\\b(?:contrasena|password|passcode)\\s+(?=[\\p{L}\\d]*\\p{L})(?=[\\p{L}\\d]*\\d)[\\p{L}\\d]+\\b"
                            + "|\\b(?:nip|pin|token|otp)\\b(?:\\s+\\p{L}+){0,4}\\s*(?::|es)\\s*\\S*\\d\\S*"),
            new ReglaPalabras("datos de pago",
                    "\\b(?:visa|mastercard|american express|amex)\\b(?=.{0,40}(?<!\\d)\\d{4}(?!\\d))"
                            + "|\\b(?:terminad[oa] en|termina en|acabad[oa] en|acaba en|finaliza(?:da)? en|"
                            + "terminacion(?:\\s+es)?)\\s+#?\\d"
                            + "|\\btarjeta\\b(?=.{0,24}(?<!\\d)\\d{4}(?!\\d))"
                            + "|\\b(?:cvv|cvc|clabe|iban)\\b(?=.{0,16}\\d{3,})"
                            + "|\\b(?:cuenta bancaria|numero de (?:la )?tarjeta)\\b(?=.{0,24}\\d{4,})"
                            + "|\\bultimos (?:4|cuatro) digitos\\b"),
            new ReglaPalabras("una dirección",
                    "\\bvive en\\b.{0,80}?\\d{1,5}\\b"
                            + "|\\b(?:domicilio|direccion)(?:\\s+(?:de\\s+entrega|postal|actual))?\\s*"
                            + "(?:es\\b|esta\\s+en\\b|:)\\s*(?:[\\p{L}\\d]+\\.?\\s+){0,4}"
                            + "(?!" + ARTICULO_O_PREPOSICION + "\\b)\\p{L}{2,}\\.?\\s+#?\\d{1,5}\\b"
                            + "|\\b(?:entregar|entrega)\\s+en\\s+(?:[\\p{L}\\d]+\\.?\\s+){0,4}"
                            + "(?!" + ARTICULO_O_PREPOSICION + "\\b)\\p{L}{2,}\\.?\\s+#?\\d{1,5}\\b"
                            + "|\\b(?:calle|calzada|avenida|bulevar|boulevard|carrera|jiron|pasaje|andador|"
                            + "periferico|viaducto|autopista|carretera|prolongacion)\\b(?:\\s+\\p{L}+){0,4}\\s+#?\\d{1,5}\\b"
                            + "|(?<!\\p{L})(?:av|calz|blvd|cra|depto|apto)\\.(?:\\s+\\p{L}+){0,4}\\s+#?\\d{1,5}\\b"
                            + "|\\b(?:colonia|cerrada|privada|paseo|circuito)\\b(?:\\s+\\p{L}+){0,5}\\s+#?\\d{1,5}\\b"
                            + "(?!\\s*(?:ml|mg|g|kg|cm|mm|oz|dias?|habiles|mxn|cop|usd|%))"
                            + "|\\b(?:departamento|depto|apto|interior|piso)\\s+#?\\d{1,5}\\b"
                            + "|\\b(?:numero exterior|numero interior|exterior|int|ext)\\s+#?\\d+\\b"
                            + "|\\b(?:cp|c\\.p\\.|codigo postal)\\s*\\d{4,6}\\b"
                            + "|\\bmanzana\\s+#?[a-z]?\\d+\\b|\\blote\\s+#?\\d+\\b"
                            + "|\\b[\\p{L}]{3,}\\s+(?:norte|sur|oriente|poniente|este|oeste)\\s+#?\\d{1,5}\\b"),
            new ReglaPalabras("datos de salud",
                    "\\b(?:alergi\\p{L}*|alergic\\p{L}*|asma\\p{L}*|embaraz\\p{L}*|lactancia|dermatitis|eccema|eczema|"
                            + "diabet\\p{L}*|enfermedad\\p{L}*|padece|padecimiento\\p{L}*|medic[oa]s?|medicament\\p{L}*|"
                            + "tratamiento medico|receta medica|salud|hipertens\\p{L}*|migrana\\p{L}*|rinitis|"
                            + "cancer\\p{L}*|diagnostic\\p{L}*|discapacidad|piel\\s+(?:sensible|atopica|reactiva|irritada)|"
                            + "sensibilidad\\s+cutanea|irritacion\\p{L}*|irritad[oa]s?|ronchas?|urticaria|rosacea|"
                            + "acne\\p{L}*|psoriasis|vitiligo|alopecia|sarpullido|quimioterapi\\p{L}*|radioterapi\\p{L}*|"
                            + "oncolog\\p{L}*|tumor\\p{L}*|antidepresiv\\p{L}*|ansiolitic\\p{L}*|antibiotic\\p{L}*|"
                            + "analgesic\\p{L}*|antiinflamatori\\p{L}*|corticoide[s]?|insulina|farmacos?|"
                            + "celiac[oa]s?|celiaquia|intoleran\\p{L}*|depresi\\p{L}*|ansiedad|epilepsi\\p{L}*|"
                            + "tiroid\\p{L}*|artritis|lupus|anemia|gastritis|colitis|"
                            + "ardio|reaccion cutanea|enrojecimiento|picazon|comezon|manchas en la|"
                            + "molestia ocular|dificultad para respirar|vih|silla de ruedas|presion alta)\\b"),
            new ReglaPalabras("un teléfono", "\\bwhatsapp\\b")
    );
    private static final Pattern PARTE_DEL_CUERPO = Pattern.compile("\\b" + PARTES_CUERPO_EXPR + "\\b");
    private static final Pattern PARTE_EN_PRODUCTO = Pattern.compile(
            "\\b(?:cremas?|gel(?:es)?|locion(?:es)?|jabon(?:es)?|aceites?|serums?|sueros?|mascarillas?|"
                    + "balsamos?|exfoliantes?|tonicos?|limpiador(?:es)?|desmaquillantes?|protectores?|"
                    + "bloqueador(?:es)?|champus?|shampoos?|acondicionador(?:es)?|productos?|labial(?:es)?|"
                    + "contornos?|espumas?|toallitas?|parches?)"
                    + "(?:\\s+(?!y\\b|o\\b|que\\b|pero\\b)\\p{L}+)?\\s+(?:de|del|para)(?:\\s+(?:el|la|los|las))?\\s+"
                    + PARTES_CUERPO_EXPR + "\\b",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SINTOMA_GENERAL = Pattern.compile(
            "\\b(?:(?:ard|irrit|hinch|reacci|enrojec|quem|resec|llor)\\p{L}*|granos\\b|"
                    + "(?:puso|pusieron|pone|ponen|quedo|quedaron|queda|quedan|"
                    + "esta|estan|estaba|estaban|estuvo|estuvieron)(?:\\s+(?:muy|(?:el|la|los|las|su|sus)\\s+"
                    + PARTES_CUERPO_EXPR + "))?\\s+roj[oa]s?\\b)",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SINTOMA_MANCHA_O_PICA = Pattern.compile(
            "\\b(?:manch|pic)\\p{L}*",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern PRECEDIDO_POR_SIN = Pattern.compile(
            "\\bsin(?:\\s+\\p{L}+\\s+(?:ni|o))?\\s+$",
            Pattern.UNICODE_CHARACTER_CLASS);

    private FiltroPrivacidadMemoria() {
    }

    /**
     * Devuelve el motivo por el que el texto no se puede recordar, o vacío si se permite.
     *
     * @param texto              el texto propuesto
     * @param nombresDelCliente  nombre y apellidos del cliente identificado; no se guardan ni se registran
     */
    private static final Pattern DATOS_SENSIBLES_EN = Pattern.compile(
            "\\b(?:passwords?|passcodes?|security code|social security number|credit card number|debit card number"
            + "|card details|bank account|routing number|phone number|email address|home address|street address"
            + "|my name is|customer(?:'s| s)? name is|diagnosed with|allergic to|medical history|medication"
            + "|rash|swelling|shortness of breath|allergic reaction)\\b"
            + "|\\b\\d{1,6} (?:[a-z]+ ){1,4}(?:street|avenue|road|boulevard|lane|drive)\\b");

    public static Optional<String> motivoDeRechazo(String texto, Collection<String> nombresDelCliente) {
        if (texto == null || texto.isBlank()) {
            return Optional.of("está vacío");
        }
        if (llevaCorreoNoOficial(texto)) {
            return Optional.of("lleva un correo");
        }
        String normalizado = normalizar(texto);
        if (DATOS_SENSIBLES_EN.matcher(normalizado).find()) {
            return Optional.of("lleva información personal o sensible");
        }
        String sinFolios = FOLIO_O_GUIA.matcher(normalizado).replaceAll(" ; ");
        String sinDatosDeNegocio = ocultarDatosDeNegocio(normalizado);
        if (IDENTIFICACION_FORMATO.matcher(normalizado).find()) {
            return Optional.of("lleva una identificación oficial");
        }
        for (ReglaPalabras regla : REGLAS_DE_PALABRAS) {
            String textoDeLaRegla = switch (regla.motivo()) {
                case "una contraseña" -> sinFolios;
                case "datos de pago", "una dirección" -> sinDatosDeNegocio;
                default -> normalizado;
            };
            if (regla.patron().matcher(textoDeLaRegla).find()) {
                return Optional.of("lleva " + regla.motivo());
            }
        }
        if (saludEnLaMismaOracion(normalizado)) {
            return Optional.of("lleva datos de salud");
        }
        if (CALLE_CON_NUMERO.matcher(texto).find() || CALLE_CON_NUMERO.matcher(sinDatosDeNegocio).find()) {
            return Optional.of("lleva una dirección");
        }
        Optional<String> numero = revisarSecuenciasDeDigitos(sinDatosDeNegocio);
        if (numero.isPresent()) {
            return numero;
        }
        if (llevaTelefonoEnPalabras(sinDatosDeNegocio)) {
            return Optional.of("lleva un teléfono");
        }
        if (mencionaNombre(normalizado, nombresDelCliente)) {
            return Optional.of("lleva el nombre del cliente");
        }
        return Optional.empty();
    }

    private static boolean llevaCorreoNoOficial(String texto) {
        Matcher correos = CORREO.matcher(texto);
        while (correos.find()) {
            if (!CORREO_OFICIAL.matcher(correos.group()).matches()) {
                return true;
            }
        }
        return CORREO_OFUSCADO.matcher(texto).find();
    }

    /** Quita folios, guías, fechas, importes, plazos y la línea oficial para no tomarlos por un dato. */
    private static String ocultarDatosDeNegocio(String textoNormalizado) {
        String texto = LINEA_OFICIAL.matcher(textoNormalizado).replaceAll(" ");
        texto = FECHA_NUMERICA.matcher(texto).replaceAll(" ");
        texto = FECHA_EN_PALABRAS.matcher(texto).replaceAll(" ");
        texto = FOLIO_O_GUIA.matcher(texto).replaceAll(" ");
        texto = IMPORTE_EN_TEXTO.matcher(texto).replaceAll(" ");
        texto = PLAZO.matcher(texto).replaceAll(" ");
        return CANTIDAD_CON_UNIDAD.matcher(texto).replaceAll(" ");
    }

    private static boolean saludEnLaMismaOracion(String textoNormalizado) {
        for (String oracion : textoNormalizado.split("(?<=[.!?])\\s+")) {
            if (!PARTE_DEL_CUERPO.matcher(oracion).find()) {
                continue;
            }
            if (tieneSintomaActivo(SINTOMA_GENERAL, oracion)) {
                return true;
            }
            if (tieneSintomaActivo(SINTOMA_MANCHA_O_PICA, oracion)) {
                String sinProductos = PARTE_EN_PRODUCTO.matcher(oracion).replaceAll(" ");
                if (PARTE_DEL_CUERPO.matcher(sinProductos).find()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean tieneSintomaActivo(Pattern patronSintoma, String oracion) {
        Matcher m = patronSintoma.matcher(oracion);
        while (m.find()) {
            String prefijo = oracion.substring(0, m.start());
            if (!PRECEDIDO_POR_SIN.matcher(prefijo).find()) {
                return true;
            }
        }
        return false;
    }

    private static Optional<String> revisarSecuenciasDeDigitos(String texto) {
        Matcher m = SECUENCIA_DE_DIGITOS.matcher(texto);
        while (m.find()) {
            String secuencia = m.group().trim();
            if (IMPORTE.matcher(secuencia).matches() || esLineaOficial(secuencia)) {
                continue;
            }
            long digitos = secuencia.chars().filter(Character::isDigit).count();
            if (digitos >= DIGITOS_MINIMOS_TARJETA) {
                return Optional.of("lleva un número de tarjeta");
            }
            if (digitos >= DIGITOS_MINIMOS_TELEFONO) {
                return Optional.of("lleva un teléfono");
            }
        }
        return Optional.empty();
    }

    private static boolean esLineaOficial(String secuencia) {
        StringBuilder digitos = new StringBuilder();
        for (int i = 0; i < secuencia.length(); i++) {
            char caracter = secuencia.charAt(i);
            if (Character.isDigit(caracter)) {
                digitos.append(caracter);
            }
        }
        return DIGITOS_LINEA_OFICIAL.contentEquals(digitos);
    }

    /**
     * Detecta secuencias continuas de números escritos con palabras que suman al menos 7 dígitos
     * telefónicos (por ejemplo, «cinco cinco uno dos tres cuatro cinco seis siete ocho» o
     * «cincuenta y cinco, doce, treinta y cuatro, cincuenta y seis, setenta y ocho»).
     */
    private static boolean llevaTelefonoEnPalabras(String textoNormalizado) {
        List<String> tokens = new java.util.ArrayList<>();
        Matcher m = TOKEN_ALFANUMERICO.matcher(textoNormalizado);
        while (m.find()) {
            tokens.add(m.group());
        }
        int digitosAcumulados = 0;
        int gruposAcumulados = 0;
        int i = 0;
        while (i < tokens.size()) {
            String actual = tokens.get(i);
            if (MULTIPLICADORES_DIGITO.contains(actual)
                    && i + 1 < tokens.size()
                    && UNIDADES_PALABRA.contains(tokens.get(i + 1))) {
                digitosAcumulados += "triple".equals(actual) ? 3 : 2;
                gruposAcumulados++;
                i += 2;
            } else if (CENTENAS_PALABRA.contains(actual)) {
                digitosAcumulados += 3;
                gruposAcumulados++;
                i++;
                if (!"cien".equals(actual) && i < tokens.size()) {
                    String sig = tokens.get(i);
                    if (ESPECIALES_DOS_DIGITOS.contains(sig)) {
                        i++;
                    } else if (DECENAS_PALABRA.contains(sig)) {
                        i++;
                        if (i + 1 < tokens.size() && "y".equals(tokens.get(i))
                                && UNIDADES_PALABRA.contains(tokens.get(i + 1))
                                && !"cero".equals(tokens.get(i + 1))) {
                            i += 2;
                        }
                    } else if (UNIDADES_PALABRA.contains(sig) && !"cero".equals(sig)) {
                        i++;
                    }
                }
            } else if (DECENAS_PALABRA.contains(actual)) {
                digitosAcumulados += 2;
                gruposAcumulados++;
                i++;
                if (i + 1 < tokens.size() && "y".equals(tokens.get(i))
                        && UNIDADES_PALABRA.contains(tokens.get(i + 1))
                        && !"cero".equals(tokens.get(i + 1))) {
                    i += 2;
                }
            } else if (ESPECIALES_DOS_DIGITOS.contains(actual)) {
                digitosAcumulados += 2;
                gruposAcumulados++;
                i++;
            } else if (UNIDADES_PALABRA.contains(actual)) {
                digitosAcumulados += 1;
                gruposAcumulados++;
                i++;
            } else {
                digitosAcumulados = 0;
                gruposAcumulados = 0;
                i++;
            }
            if (digitosAcumulados >= DIGITOS_MINIMOS_TELEFONO && gruposAcumulados >= 3) {
                return true;
            }
        }
        return false;
    }

    private static boolean mencionaNombre(String textoNormalizado, Collection<String> nombres) {
        if (nombres == null) {
            return false;
        }
        for (String nombre : nombres) {
            if (nombre == null) {
                continue;
            }
            for (String parte : normalizar(nombre).split("\\s+")) {
                if (parte.length() >= 3 && Pattern.compile("\\b" + Pattern.quote(parte) + "\\b")
                        .matcher(textoNormalizado).find()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Minúsculas y sin acentos, para comparar sin depender de cómo se escribió. */
    static String normalizar(String texto) {
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private record ReglaPalabras(String motivo, Pattern patron) {
        ReglaPalabras(String motivo, String expresion) {
            this(motivo, Pattern.compile(expresion, Pattern.UNICODE_CHARACTER_CLASS));
        }
    }
}

package cloud.bigfito.rag.service.voz;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import cloud.bigfito.rag.controller.idioma.MensajesCliente;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.w3c.dom.Element;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Recursos estáticos de voz (R07): PLS, keyterms y paridad i18n ES/EN. Cero llamadas externas. */
class VozRecursosI18nTests {

    private static final String NS_PLS = "http://www.w3.org/2005/01/pronunciation-lexicon";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\d+}");
    private static final Pattern TELEFONO_LARGO = Pattern.compile("\\d{7,}");
    private static final Pattern DIRECCION = Pattern.compile("(?i)\\b(calle|avenida|colonia|boulevard|carretera)\\b");

    private static final List<String> CLAVES_VOZ = List.of(
            "voz.agente.alertaEscalamiento", "voz.agente.avisoCliente", "voz.agente.conectado",
            "voz.agente.conectando", "voz.agente.desconectado", "voz.agente.detener", "voz.agente.error",
            "voz.agente.escuchando",
            "voz.agente.fuenteResaltada", "voz.agente.hablando", "voz.agente.iniciar", "voz.agente.noConfigurado",
            "voz.agente.productoMostrado", "voz.agente.propuestaPendiente", "voz.agente.titulo",
            "voz.escuchar.conectando", "voz.escuchar.error", "voz.escuchar.escribirEnSuLugar",
            "voz.escuchar.iniciar", "voz.escuchar.parcial", "voz.escuchar.sinMicrofono",
            "voz.escuchar.terminarRevisar", "voz.escuchar.titulo",
            "voz.leer.cargando", "voz.leer.completado", "voz.leer.detener", "voz.leer.error",
            "voz.leer.estadoInicial", "voz.leer.iniciar", "voz.leer.irAFrase", "voz.leer.leyendo",
            "voz.leer.pausar", "voz.leer.reanudar",
            "voz.revisar.guia", "voz.revisar.titulo");

    private static final List<String> GRAFEMAS_OBLIGATORIOS = List.of(
            "WM-", "POL-DEVO", "POL-ENV", "POL-GAR", "POL-FID", "POL-PAGO", "POL-PRIV",
            "FAQ", "ROC", "SKU", "MXN", "COP", "CLP", "ARS", "PEN", "EUR", "USD",
            "Wellmart", "Wellmart ROC", "Círculo Aura", "Aura Circle", "Bonos Aura", "Aura Credits", "Río Guía");

    @Test
    void plsEspanolCumpleEspecificacion() throws Exception {
        var lexicon = parsearPls("voz/pronunciacion-es.pls");
        assertThat(lexicon.getNamespaceURI()).isEqualTo(NS_PLS);
        assertThat(lexicon.getAttribute("version")).isEqualTo("1.0");
        assertThat(lexicon.getAttribute("alphabet")).isEqualTo("ipa");
        assertThat(lexicon.getAttributeNS(XMLConstants.XML_NS_URI, "lang")).isEqualTo("es-MX");
        validarLexemas(lexicon);
    }

    @Test
    void plsInglesCumpleEspecificacion() throws Exception {
        var lexicon = parsearPls("voz/pronunciacion-en.pls");
        assertThat(lexicon.getNamespaceURI()).isEqualTo(NS_PLS);
        assertThat(lexicon.getAttribute("version")).isEqualTo("1.0");
        assertThat(lexicon.getAttribute("alphabet")).isEqualTo("ipa");
        assertThat(lexicon.getAttributeNS(XMLConstants.XML_NS_URI, "lang")).isEqualTo("en-US");
        validarLexemas(lexicon);
    }

    @Test
    void keytermsEspanolCumpleReglas() throws IOException {
        var terminos = lineas("voz/keyterms-es.txt");
        validarKeyterms(terminos);
        assertThat(terminos).contains("Wellmart", "Wellmart ROC", "Círculo Aura", "Bonos Aura", "Río Guía",
                "POL-DEVO", "POL-ENV", "POL-GAR", "POL-FID", "POL-PAGO", "POL-PRIV", "WM-", "SKU",
                "MXN", "COP", "CLP", "ARS", "PEN", "EUR");
    }

    @Test
    void keytermsInglesCumpleReglas() throws IOException {
        var terminos = lineas("voz/keyterms-en.txt");
        validarKeyterms(terminos);
        assertThat(terminos).contains("Wellmart", "Wellmart ROC", "Aura Circle", "Aura Credits", "Río Guía",
                "POL-DEVO", "POL-ENV", "POL-GAR", "POL-FID", "POL-PAGO", "POL-PRIV", "WM-", "SKU",
                "MXN", "COP", "CLP", "ARS", "PEN", "EUR");
    }

    @Test
    void messagesConservaParidadExactaEntreIdiomas() throws IOException {
        var base = propiedades("messages.properties");
        var es = propiedades("messages_es.properties");
        var en = propiedades("messages_en.properties");

        assertThat(base).isEqualTo(es);
        // 817 líneas previas = 769 claves únicas + 48 comentarios/líneas en blanco; más las 35 de voz.
        assertThat(base).hasSize(769 + 35);
        assertThat(es.keySet()).isEqualTo(en.keySet());
        assertThat(es.values()).allSatisfy(valor -> assertThat((String) valor).isNotBlank());
        assertThat(en.values()).allSatisfy(valor -> assertThat((String) valor).isNotBlank());

        for (String clave : CLAVES_VOZ) {
            assertThat(base.getProperty(clave)).as(clave).isNotBlank();
            assertThat(es.getProperty(clave)).as(clave).isNotBlank();
            assertThat(en.getProperty(clave)).as(clave).isNotBlank();
            assertThat(placeholders(es.getProperty(clave)))
                    .as("placeholders de " + clave)
                    .isEqualTo(placeholders(en.getProperty(clave)));
        }
    }

    @Test
    void diccionarioClienteExponeLasClavesVoz() throws IOException {
        var es = propiedades("messages_es.properties");
        var en = propiedades("messages_en.properties");
        var mapper = JsonMapper.builder().build();
        var cliente = new MensajesCliente();

        for (var idioma : List.of("es", "en")) {
            var js = cliente.diccionario(idioma);
            assertThat(js).startsWith("window.WellmartMensajes = Object.freeze(").endsWith(");");
            var json = js.substring("window.WellmartMensajes = Object.freeze(".length(), js.length() - 2);
            JsonNode nodos = mapper.readTree(json);
            var fuente = "es".equals(idioma) ? es : en;
            for (String clave : CLAVES_VOZ) {
                assertThat(nodos.has(clave)).as(clave + " en " + idioma).isTrue();
                assertThat(nodos.get(clave).asString()).as(clave + " en " + idioma)
                        .isNotBlank()
                        .isEqualTo(fuente.getProperty(clave));
            }
        }
    }

    private Element parsearPls(String recurso) throws Exception {
        var fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        fabrica.setFeature("http://xml.org/sax/features/external-general-entities", false);
        fabrica.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        fabrica.setXIncludeAware(false);
        fabrica.setExpandEntityReferences(false);
        fabrica.setNamespaceAware(true);
        try (var entrada = new ClassPathResource(recurso).getInputStream()) {
            return fabrica.newDocumentBuilder().parse(entrada).getDocumentElement();
        }
    }

    private void validarLexemas(Element lexicon) {
        assertThat(lexicon.getLocalName()).isEqualTo("lexicon");
        var lexemas = lexicon.getElementsByTagNameNS(NS_PLS, "lexeme");
        assertThat(lexemas.getLength()).isGreaterThanOrEqualTo(GRAFEMAS_OBLIGATORIOS.size());
        var grafemas = new HashSet<String>();
        for (int i = 0; i < lexemas.getLength(); i++) {
            var lexema = (Element) lexemas.item(i);
            var grafema = textoHijo(lexema, "grapheme");
            assertThat(grafema).as("grafema del lexema " + i).isNotBlank();
            assertThat(grafemas.add(grafema)).as("grafema duplicado: " + grafema).isTrue();
            var alias = textoHijo(lexema, "alias");
            var phoneme = textoHijo(lexema, "phoneme");
            assertThat(alias != null || phoneme != null)
                    .as("lexema " + grafema + " sin alias ni phoneme").isTrue();
            if (alias != null) {
                assertThat(alias).isNotBlank();
            }
            if (phoneme != null) {
                assertThat(phoneme).isNotBlank();
            }
        }
        assertThat(grafemas).containsAll(GRAFEMAS_OBLIGATORIOS);
    }

    private String textoHijo(Element padre, String nombre) {
        var hijos = padre.getElementsByTagNameNS(NS_PLS, nombre);
        return hijos.getLength() == 0 ? null : hijos.item(0).getTextContent().strip();
    }

    private List<String> lineas(String recurso) throws IOException {
        try (var entrada = new ClassPathResource(recurso).getInputStream()) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    private void validarKeyterms(List<String> terminos) {
        assertThat(terminos).hasSizeBetween(20, 45);
        var vistos = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (String termino : terminos) {
            assertThat(termino).isNotBlank();
            assertThat(termino).doesNotStartWith("#");
            assertThat(termino).isEqualTo(termino.strip());
            assertThat(vistos.add(termino)).as("término duplicado: " + termino).isTrue();
            assertThat(termino).doesNotContain("@").doesNotContain("+52");
            assertThat(TELEFONO_LARGO.matcher(termino).find()).as("teléfono en " + termino).isFalse();
            assertThat(DIRECCION.matcher(termino).find()).as("dirección en " + termino).isFalse();
        }
    }

    private Properties propiedades(String recurso) throws IOException {
        var propiedades = new Properties();
        try (var lector = new InputStreamReader(new ClassPathResource(recurso).getInputStream(), StandardCharsets.UTF_8)) {
            propiedades.load(lector);
        }
        return propiedades;
    }

    private Set<String> placeholders(String valor) {
        var encontrados = new TreeSet<String>();
        var matcher = PLACEHOLDER.matcher(valor);
        while (matcher.find()) {
            encontrados.add(matcher.group());
        }
        return encontrados;
    }
}

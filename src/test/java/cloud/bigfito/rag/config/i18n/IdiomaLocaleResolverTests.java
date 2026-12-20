package cloud.bigfito.rag.config.i18n;

import java.util.Locale;
import java.util.Properties;

import cloud.bigfito.rag.config.WellmartConfig;
import cloud.bigfito.rag.model.conversacion.FormularioConsulta;
import jakarta.servlet.http.Cookie;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.assertj.core.api.Assertions.assertThat;

class IdiomaLocaleResolverTests {

    private final IdiomaLocaleResolver resolver = new IdiomaLocaleResolver(false);

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "fr-FR", "es-MX", "de-DE,en;q=0.8", "cabecera ; invalida"})
    void usaEspanolSinInglesComoPrimeraPreferencia(String cabecera) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (cabecera != null) {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, cabecera);
        }

        assertThat(resolver.resolveLocale(request)).isEqualTo(IdiomaLocaleResolver.ESPANOL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "en-US", "en-GB", "EN-us", "en;q=0.9,es;q=0.8"})
    void reconoceInglesYSusVariantes(String cabecera) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, cabecera);

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void cookieValidaPrevaleceSobreCabeceraYCookieInvalidaSeIgnora() {
        MockHttpServletRequest conIngles = new MockHttpServletRequest();
        conIngles.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "es-MX");
        conIngles.setCookies(new Cookie(IdiomaLocaleResolver.NOMBRE_COOKIE, "en"));
        assertThat(resolver.resolveLocale(conIngles)).isEqualTo(Locale.ENGLISH);

        MockHttpServletRequest cookieInvalida = new MockHttpServletRequest();
        cookieInvalida.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "en-GB");
        cookieInvalida.setCookies(new Cookie(IdiomaLocaleResolver.NOMBRE_COOKIE, "EN"));
        assertThat(resolver.resolveLocale(cookieInvalida)).isEqualTo(Locale.ENGLISH);

        MockHttpServletRequest cookieInvalidaFrances = new MockHttpServletRequest();
        cookieInvalidaFrances.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "fr-FR");
        cookieInvalidaFrances.setCookies(new Cookie(IdiomaLocaleResolver.NOMBRE_COOKIE, "EN"));
        assertThat(resolver.resolveLocale(cookieInvalidaFrances)).isEqualTo(IdiomaLocaleResolver.ESPANOL);
    }

    @Test
    void escribeCookiePersistenteHttpOnlyLaxYSinSecureEnLocal() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        resolver.setLocale(new MockHttpServletRequest(), response, Locale.ENGLISH);

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("wellmart_lang=en", "Max-Age=2592000", "Path=/")
                .containsIgnoringCase("HttpOnly")
                .containsIgnoringCase("SameSite=Lax")
                .doesNotContain("Secure");
    }

    @Test
    void cookieRespetaPropiedadSecureYNormalizaIdioma() {
        IdiomaLocaleResolver resolverSeguro = new IdiomaLocaleResolver(true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        resolverSeguro.setLocale(new MockHttpServletRequest(), response, Locale.FRENCH);

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("wellmart_lang=es")
                .containsIgnoringCase("Secure");
        assertThat(IdiomaLocaleResolver.normalizarIdioma("en")).isEqualTo("en");
        assertThat(IdiomaLocaleResolver.normalizarIdioma("es")).isEqualTo("es");
        assertThat(IdiomaLocaleResolver.normalizarIdioma("EN")).isEqualTo("es");
        assertThat(IdiomaLocaleResolver.normalizarIdioma(null)).isEqualTo("es");
    }

    @Test
    void messageSourceLeeEspanolEInglesEnUtf8YUsaEspanolComoFallback() {
        MessageSource mensajes = new IdiomaConfig().messageSource();

        assertThat(mensajes.getMessage("prueba.humo", null, IdiomaLocaleResolver.ESPANOL))
                .isEqualTo("Internacionalización activa");
        assertThat(mensajes.getMessage("prueba.humo", null, Locale.ENGLISH))
                .isEqualTo("Internationalization active");
        assertThat(mensajes.getMessage("idioma.cambiar-en", null, Locale.FRENCH))
                .isEqualTo("Cambiar a inglés");
        assertThat(mensajes.getMessage("cabecera.herramienta", null, Locale.ENGLISH))
                .isEqualTo("Internal tool · Customer support");
    }
    @Test
    void catalogosTienenLasMismasClavesYSeDecodificanComoUtf8() throws Exception {
        for (String base : new String[]{"messages", "ValidationMessages"}) {
            Properties es = catalogo(base, "es");
            Properties en = catalogo(base, "en");
            assertThat(catalogo(base, "")).as("Catálogo raíz de " + base).isEqualTo(es);
            assertThat(en.keySet()).isNotEmpty().isEqualTo(es.keySet());
            en.forEach((clave, valor) -> assertThat(valor.toString()).as(clave.toString()).isNotBlank());
        }
    }

    private Properties catalogo(String base, String idioma) throws Exception {
        Properties propiedades = new Properties();
        try (var lector = new java.io.InputStreamReader(
                getClass().getResourceAsStream("/" + base + (idioma.isEmpty() ? "" : "_" + idioma) + ".properties"),
                java.nio.charset.StandardCharsets.UTF_8)) {
            propiedades.load(lector);
        }
        return propiedades;
    }

    @Test
    void validacionDeConsultaRespetaLaPeticion() {
        var anterior = LocaleContextHolder.getLocaleContext();
        try (var validador = new LocalValidatorFactoryBean()) {
            validador.afterPropertiesSet();
            LocaleContextHolder.setLocale(Locale.US);
            assertThat(validador.validate(FormularioConsulta.vacio())).singleElement()
                    .satisfies(error -> assertThat(error.getMessage()).isEqualTo("Enter the customer’s question in your own words before sending."));
            LocaleContextHolder.setLocale(IdiomaLocaleResolver.ESPANOL);
            assertThat(validador.validate(FormularioConsulta.vacio())).singleElement()
                    .satisfies(error -> assertThat(error.getMessage()).isEqualTo("Escribe la consulta del cliente en lenguaje natural antes de enviar."));
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }

    @Test
    void losRecursosRaizValidanEnEspanolFueraDeMvcSinIdiomaDelSistema() {
        var anterior = Locale.getDefault();
        var contexto = LocaleContextHolder.getLocaleContext();
        try {
            Locale.setDefault(Locale.ROOT);
            LocaleContextHolder.resetLocaleContext();
            assertThat(new IdiomaConfig().messageSource().getMessage("aviso.identificar", null, Locale.ROOT))
                    .isEqualTo("Primero identifica al cliente para consultar sus pedidos o los datos de su cuenta.");
            try (var fabrica = Validation.buildDefaultValidatorFactory()) {
                var zona = new WellmartConfig.ZonaProperties("");
                assertThat(fabrica.getValidator().validate(zona)).extracting(error -> error.getMessage())
                        .containsExactlyInAnyOrder("La zona horaria no puede estar vacía",
                                "La zona horaria configurada no es un identificador IANA válido");
            }
        } finally {
            Locale.setDefault(anterior);
            LocaleContextHolder.setLocaleContext(contexto);
        }
    }
}

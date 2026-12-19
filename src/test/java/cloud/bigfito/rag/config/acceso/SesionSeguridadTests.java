package cloud.bigfito.rag.config.acceso;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import cloud.bigfito.rag.service.acceso.ControlIntentosAccesoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionTrackingMode;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Pruebas exhaustivas de sesión sobre Tomcat embebido real (T5, RF-36):
 * rotación del identificador {@code JSESSIONID} al iniciar sesión, atributos reales del
 * encabezado {@code Set-Cookie} ({@code HttpOnly}, {@code SameSite=Lax} y {@code Secure}
 * gobernado por propiedad), caducidad de 8 horas (480 minutos), redirección a
 * {@code /login?expired} sin bucle y código {@code 401} en peticiones en segundo plano.
 */
class SesionSeguridadTests {

    private static final Pattern PATRON_CSRF =
            Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");
    private static final Pattern PATRON_JSESSIONID =
            Pattern.compile("JSESSIONID=([^;]+)");
    private static final String ALFABETO =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final HttpClient HTTP_SIN_REDIRECCION = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.ai.anthropic.api-key=clave-simulada-sesion"
    })
    class ConConfiguracionLocalPorOmision {

        @LocalServerPort
        private int puerto;

        @Autowired
        private ServletContext servletContext;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private ControlIntentosAccesoService controlIntentos;

        @MockitoBean
        private OperadorLecturaRepository operadorLecturaRepository;

        @MockitoBean
        private CopilotoService copilotoService;

        @MockitoBean
        private ChatModel chatModel;

        @Test
        void alEntrarCambiaElIdentificadorDeSesionEInvalidaElAnterior() throws Exception {
            String clave = generarClaveAleatoria(16);
            when(operadorLecturaRepository.buscarPorUsername(eq("maria.lopez")))
                    .thenReturn(Optional.of(new OperadorRegistrado(
                            "maria.lopez", passwordEncoder.encode(clave), "María López"
                    )));

            // 1. GET /login crea la sesión previa al login para alojar el token CSRF
            HttpResponse<String> getLogin = enviarGet("/login", null, null, null);
            assertThat(getLogin.statusCode()).isEqualTo(200);
            String setCookieInicial = obtenerSetCookieJsessionId(getLogin);
            String jsessionAntes = extraerValorJsessionId(setCookieInicial);
            String csrfToken = extraerCsrf(getLogin.body());

            // 2. POST /login con la sesión previa rota el identificador de sesión (session fixation protection)
            String cuerpoForm = "username=" + urlEncode("maria.lopez")
                    + "&password=" + urlEncode(clave)
                    + "&_csrf=" + urlEncode(csrfToken);
            HttpResponse<String> postLogin = enviarPostForm("/login", jsessionAntes, cuerpoForm);
            assertThat(postLogin.statusCode()).isEqualTo(302);
            assertThat(postLogin.headers().firstValue("Location")).hasValueSatisfying(loc ->
                    assertThat(loc).endsWith("/home"));

            String setCookieNuevo = obtenerSetCookieJsessionId(postLogin);
            String jsessionDespues = extraerValorJsessionId(setCookieNuevo);
            assertThat(jsessionDespues)
                    .as("El identificador JSESSIONID debe cambiar al autenticarse")
                    .isNotBlank()
                    .isNotEqualTo(jsessionAntes);

            // 3. El identificador viejo ya no es válido: redirige a /login?expired
            HttpResponse<String> conIdViejo = enviarGet("/home", jsessionAntes, null, null);
            assertThat(conIdViejo.statusCode()).isEqualTo(302);
            assertThat(conIdViejo.headers().firstValue("Location")).hasValueSatisfying(loc ->
                    assertThat(loc).endsWith("/login?expired"));

            // 4. El identificador nuevo sí accede a /home y muestra el displayName
            HttpResponse<String> conIdNuevo = enviarGet("/home", jsessionDespues, null, null);
            assertThat(conIdNuevo.statusCode()).isEqualTo(200);
            assertThat(conIdNuevo.body()).contains("María López");
        }

        @Test
        void cookieJsessionIdEnLocalEsHttpOnlySameSiteLaxYSinSecureYTimeoutEsDeOchoHoras() throws Exception {
            // 8 horas = 480 minutos configurados en el contenedor Servlet
            assertThat(servletContext.getSessionTimeout()).isEqualTo(480);

            HttpResponse<String> getLogin = enviarGet("/login", null, null, null);
            assertThat(getLogin.statusCode()).isEqualTo(200);

            String headerCookie = obtenerSetCookieJsessionId(getLogin);
            assertThat(headerCookie)
                    .contains("JSESSIONID=")
                    .containsIgnoringCase("HttpOnly")
                    .containsIgnoringCase("SameSite=Lax");
            assertThat(headerCookie.toLowerCase())
                    .doesNotContain("; secure");
        }

        @Test
        void sesionVencidaLlevaALoginExpiredSinBucleYRecibe401EnSegundoPlano() throws Exception {
            // Navegación normal con cookie vencida -> 302 a /login?expired y emite nueva cookie limpia
            HttpResponse<String> vencidaHtml = enviarGet("/home", "id-sesion-vencida-8h", "text/html", null);
            assertThat(vencidaHtml.statusCode()).isEqualTo(302);
            assertThat(vencidaHtml.headers().firstValue("Location")).hasValueSatisfying(loc ->
                    assertThat(loc).endsWith("/login?expired"));

            String jsessionLimpia = extraerValorJsessionId(obtenerSetCookieJsessionId(vencidaHtml));
            HttpResponse<String> pantallaExpired = enviarGet("/login?expired", jsessionLimpia, "text/html", null);
            assertThat(pantallaExpired.statusCode()).isEqualTo(200);
            assertThat(pantallaExpired.body()).contains("Tu sesión caducó por inactividad.");

            // Peticiones en segundo plano sin sesión -> 401
            HttpResponse<String> sinSesionJson = enviarGet("/home", null, "application/json", null);
            assertThat(sinSesionJson.statusCode()).isEqualTo(401);
            assertThat(sinSesionJson.headers().firstValue("Location")).isEmpty();

            HttpResponse<String> sinSesionXhr = enviarGet("/home", null, "text/html", "XMLHttpRequest");
            assertThat(sinSesionXhr.statusCode()).isEqualTo(401);

            // Peticiones en segundo plano con sesión vencida -> 401
            HttpResponse<String> vencidaJson = enviarGet("/home", "id-sesion-vencida-8h", "application/json", null);
            assertThat(vencidaJson.statusCode()).isEqualTo(401);

            HttpResponse<String> vencidaXhr = enviarGet("/home", "id-sesion-vencida-8h", "*/*", "XMLHttpRequest");
            assertThat(vencidaXhr.statusCode()).isEqualTo(401);
        }

        @Test
        void abrirLoginConCookieInvalidaMuestraPantallaNormalYCreaSesionNuevaMientrasHomeLlevaALoginExpired()
                throws Exception {
            String cookieVieja = "jsessionid-vieja-tras-reinicio";

            // 1. GET /login con cookie inválida muestra directamente la pantalla normal (200), sin el aviso de caducidad,
            //    y crea una sesión nueva funcional.
            HttpResponse<String> loginConCookieVieja = enviarGet("/login", cookieVieja, "text/html", null);
            assertThat(loginConCookieVieja.statusCode()).isEqualTo(200);
            assertThat(loginConCookieVieja.body())
                    .contains("<label for=\"login-user\">Usuario</label>")
                    .doesNotContain("Tu sesión caducó por inactividad.");

            String nuevaJsession = extraerValorJsessionId(obtenerSetCookieJsessionId(loginConCookieVieja));
            assertThat(nuevaJsession).isNotBlank().isNotEqualTo(cookieVieja);
            String csrfNuevo = extraerCsrf(loginConCookieVieja.body());
            assertThat(csrfNuevo).isNotBlank();

            // 2. GET /home (página protegida) con cookie inválida lleva a /login?expired y sí muestra el aviso.
            HttpResponse<String> homeConCookieVieja = enviarGet("/home", cookieVieja, "text/html", null);
            assertThat(homeConCookieVieja.statusCode()).isEqualTo(302);
            String locHome = exigirLocationSinJsessionId(homeConCookieVieja, "/home con cookie inválida");
            assertThat(locHome).endsWith("/login?expired");

            String jsessionTrasExpired = extraerValorJsessionId(obtenerSetCookieJsessionId(homeConCookieVieja));
            HttpResponse<String> loginExpired = enviarGet("/login?expired", jsessionTrasExpired, "text/html", null);
            assertThat(loginExpired.statusCode()).isEqualTo(200);
            assertThat(loginExpired.body()).contains("Tu sesión caducó por inactividad.");

            // 3. Petición en segundo plano a ruta protegida con sesión vencida sigue recibiendo 401.
            HttpResponse<String> segundoPlanoVencida = enviarGet("/home", cookieVieja, "application/json", null);
            assertThat(segundoPlanoVencida.statusCode()).isEqualTo(401);
        }

        @Test
        void ningunaRedireccionExponeJsessionIdEnLocationYEnvioSinCsrfSeRechazaSinContarComoFallo() throws Exception {
            assertThat(servletContext.getEffectiveSessionTrackingModes())
                    .containsExactly(SessionTrackingMode.COOKIE);

            String usuario = "operador.cookie.t3";
            String claveCorrecta = generarClaveAleatoria(16);
            String claveIncorrecta = generarClaveAleatoria(16) + "!";
            when(operadorLecturaRepository.buscarPorUsername(eq(usuario)))
                    .thenReturn(Optional.of(new OperadorRegistrado(
                            usuario, passwordEncoder.encode(claveCorrecta), "Operador Cookie T3"
                    )));

            // 1. Envío sin CSRF (5 veces seguidas, sin cookie previa): debe rechazarse con 403,
            //    nunca redirigir a ;JSESSIONID=... y NO contar como intento fallido.
            for (int i = 1; i <= 5; i++) {
                HttpResponse<String> postSinCsrf = enviarPostForm(
                        "/login",
                        null,
                        "username=" + urlEncode(usuario) + "&password=" + urlEncode(claveIncorrecta)
                );
                comprobarSinJsessionIdEnLocation(postSinCsrf, "POST /login sin CSRF");
                assertThat(postSinCsrf.statusCode())
                        .as("Un envío POST /login sin token CSRF debe rechazarse con 403")
                        .isEqualTo(403);
            }
            assertThat(controlIntentos.estaBloqueado(usuario, "127.0.0.1")).isFalse();

            // 2. Inicio de sesión exitoso -> Location sin jsessionid (y comprueba que los 5 envíos sin CSRF no bloquearon)
            HttpResponse<String> getLogin1 = enviarGet("/login", null, null, null);
            String jsession1 = extraerValorJsessionId(obtenerSetCookieJsessionId(getLogin1));
            String csrf1 = extraerCsrf(getLogin1.body());
            HttpResponse<String> respExito = enviarPostForm(
                    "/login",
                    jsession1,
                    "username=" + urlEncode(usuario)
                            + "&password=" + urlEncode(claveCorrecta)
                            + "&_csrf=" + urlEncode(csrf1)
            );
            assertThat(respExito.statusCode()).isEqualTo(302);
            String locExito = exigirLocationSinJsessionId(respExito, "inicio de sesión");
            assertThat(locExito).endsWith("/home");

            // 3. Cierre de sesión (POST /logout con CSRF) -> Location sin jsessionid
            String jsessionAutenticada = extraerValorJsessionId(obtenerSetCookieJsessionId(respExito));
            HttpResponse<String> getHome = enviarGet("/home", jsessionAutenticada, null, null);
            String csrfLogout = extraerCsrf(getHome.body());
            HttpResponse<String> respLogout = enviarPostForm(
                    "/logout",
                    jsessionAutenticada,
                    "_csrf=" + urlEncode(csrfLogout)
            );
            assertThat(respLogout.statusCode()).isEqualTo(302);
            String locLogout = exigirLocationSinJsessionId(respLogout, "cierre de sesión");
            assertThat(locLogout).endsWith("/login?logout");

            // 4. Sesión vencida (GET /home con cookie caducada) -> Location sin jsessionid
            HttpResponse<String> respVencida = enviarGet("/home", "cookie-caducada-inexistente", "text/html", null);
            assertThat(respVencida.statusCode()).isEqualTo(302);
            String locVencida = exigirLocationSinJsessionId(respVencida, "sesión vencida");
            assertThat(locVencida).endsWith("/login?expired");

            // 5. Error (intentos 1 a 4) y Bloqueo (intento 5) -> Location sin jsessionid
            String usuarioBloqueo = "operador.bloqueo.t3";
            when(operadorLecturaRepository.buscarPorUsername(eq(usuarioBloqueo)))
                    .thenReturn(Optional.of(new OperadorRegistrado(
                            usuarioBloqueo, passwordEncoder.encode(claveCorrecta), "Operador Bloqueo T3"
                    )));

            for (int intento = 1; intento <= 4; intento++) {
                HttpResponse<String> gl = enviarGet("/login", null, null, null);
                String js = extraerValorJsessionId(obtenerSetCookieJsessionId(gl));
                String cs = extraerCsrf(gl.body());
                HttpResponse<String> respError = enviarPostForm(
                        "/login",
                        js,
                        "username=" + urlEncode(usuarioBloqueo)
                                + "&password=" + urlEncode(claveIncorrecta)
                                + "&_csrf=" + urlEncode(cs)
                );
                assertThat(respError.statusCode()).isEqualTo(302);
                String locError = exigirLocationSinJsessionId(respError, "error intento " + intento);
                assertThat(locError).endsWith("/login?error");
            }

            HttpResponse<String> gl5 = enviarGet("/login", null, null, null);
            String js5 = extraerValorJsessionId(obtenerSetCookieJsessionId(gl5));
            String cs5 = extraerCsrf(gl5.body());
            HttpResponse<String> respBloqueo = enviarPostForm(
                    "/login",
                    js5,
                    "username=" + urlEncode(usuarioBloqueo)
                            + "&password=" + urlEncode(claveIncorrecta)
                            + "&_csrf=" + urlEncode(cs5)
            );
            assertThat(respBloqueo.statusCode()).isEqualTo(302);
            String locBloqueo = exigirLocationSinJsessionId(respBloqueo, "bloqueo al 5.º fallo");
            assertThat(locBloqueo).endsWith("/login?locked");
        }

        private void comprobarSinJsessionIdEnLocation(HttpResponse<?> response, String escenario) {
            response.headers().firstValue("Location").ifPresent(loc ->
                    assertThat(loc.toLowerCase(Locale.ROOT))
                            .as("Location en %s no debe exponer jsessionid: %s", escenario, loc)
                            .doesNotContain("jsessionid")
            );
        }

        private String exigirLocationSinJsessionId(HttpResponse<?> response, String escenario) {
            String loc = response.headers().firstValue("Location")
                    .orElseThrow(() -> new AssertionError("Falta encabezado Location en " + escenario));
            assertThat(loc.toLowerCase(Locale.ROOT))
                    .as("Location en %s no debe exponer jsessionid: %s", escenario, loc)
                    .doesNotContain("jsessionid");
            return loc;
        }

        private HttpResponse<String> enviarGet(
                String ruta,
                String jsessionId,
                String accept,
                String xRequestedWith
        ) throws Exception {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                    .GET();
            if (jsessionId != null) {
                builder.header("Cookie", "JSESSIONID=" + jsessionId);
            }
            if (accept != null) {
                builder.header("Accept", accept);
            }
            if (xRequestedWith != null) {
                builder.header("X-Requested-With", xRequestedWith);
            }
            return HTTP_SIN_REDIRECCION.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }

        private HttpResponse<String> enviarPostForm(
                String ruta,
                String jsessionId,
                String formBody
        ) throws Exception {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8));
            if (jsessionId != null) {
                builder.header("Cookie", "JSESSIONID=" + jsessionId);
            }
            return HTTP_SIN_REDIRECCION.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
    }

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.ai.anthropic.api-key=clave-simulada-sesion",
            "wellmart.acceso.cookie-segura=true"
    })
    class ConPropiedadCookieSeguraActiva {

        @LocalServerPort
        private int puerto;

        @MockitoBean
        private OperadorLecturaRepository operadorLecturaRepository;

        @MockitoBean
        private CopilotoService copilotoService;

        @MockitoBean
        private ChatModel chatModel;

        @Test
        void cookieJsessionIdIncluyeAtributoSecureCuandoLaPropiedadHttpsEstaActiva() throws Exception {
            HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/login"))
                    .GET()
                    .build();
            HttpResponse<String> resp = HTTP_SIN_REDIRECCION.send(
                    req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            assertThat(resp.statusCode()).isEqualTo(200);

            String headerCookie = obtenerSetCookieJsessionId(resp);
            assertThat(headerCookie)
                    .contains("JSESSIONID=")
                    .containsIgnoringCase("HttpOnly")
                    .containsIgnoringCase("SameSite=Lax")
                    .containsIgnoringCase("Secure");
        }
    }

    private static String obtenerSetCookieJsessionId(HttpResponse<?> response) {
        List<String> cookies = response.headers().allValues("Set-Cookie");
        return cookies.stream()
                .filter(c -> c.startsWith("JSESSIONID="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No se emitió Set-Cookie para JSESSIONID: " + cookies));
    }

    private static String extraerValorJsessionId(String setCookie) {
        Matcher m = PATRON_JSESSIONID.matcher(setCookie);
        assertThat(m.find()).as("Debe extraerse el valor de JSESSIONID de %s", setCookie).isTrue();
        return m.group(1);
    }

    private static String extraerCsrf(String html) {
        Matcher m = PATRON_CSRF.matcher(html);
        assertThat(m.find()).as("El formulario HTML debe incluir el token _csrf").isTrue();
        return m.group(1);
    }

    private static String urlEncode(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static String generarClaveAleatoria(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }
}

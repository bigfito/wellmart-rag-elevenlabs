package cloud.bigfito.rag.config.acceso;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
 * Verifica la exposición segura y el control de acceso de Spring Boot Actuator sobre Tomcat real:
 * sondas de salud públicas sin detalles internos ni creación de sesión HTTP, {@code /actuator/info}
 * protegido tras sesión de operador y endpoints sensibles no expuestos.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "spring.ai.anthropic.api-key=clave-simulada-actuator"
})
class ActuatorSeguridadTests {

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

    @LocalServerPort
    private int puerto;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private OperadorLecturaRepository operadorLecturaRepository;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void sondasLivenessYReadinessRespondenUpSinAutenticacionNiSesion() throws Exception {
        for (String ruta : List.of("/actuator/health/liveness", "/actuator/health/readiness")) {
            HttpResponse<String> resp = enviarGet(ruta, null, "application/json");
            assertThat(resp.statusCode())
                    .as("La sonda %s debe responder 200 OK", ruta)
                    .isEqualTo(200);
            assertThat(resp.body()).contains("\"status\":\"UP\"");
            assertThat(resp.body()).doesNotContain("components", "details");
            assertThat(resp.headers().allValues("Set-Cookie"))
                    .as("La sonda %s no debe crear sesiones HTTP", ruta)
                    .isEmpty();
        }
    }

    @Test
    void healthGeneralEsPublicoNoCreaSesionYNoExponeDetallesInternos() throws Exception {
        HttpResponse<String> resp = enviarGet("/actuator/health", null, "application/json");
        assertThat(resp.statusCode()).isIn(200, 503);
        assertThat(resp.body()).contains("\"status\":");
        assertThat(resp.body()).doesNotContain(
                "components", "details", "postgresql", "mongodb", "diskSpace", "exception", "stacktrace"
        );
        assertThat(resp.headers().allValues("Set-Cookie")).isEmpty();

        HttpRequest postHealth = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/actuator/health"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> respPost = HTTP_SIN_REDIRECCION.send(
                postHealth, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        assertThat(respPost.statusCode()).isEqualTo(403);
    }

    @Test
    void actuatorInfoExigeAutenticacionYConSesionDevuelveMetadatosDeCompilacionSeguros() throws Exception {
        HttpResponse<String> anonHtml = enviarGet("/actuator/info", null, "text/html");
        assertThat(anonHtml.statusCode()).isEqualTo(302);
        assertThat(anonHtml.headers().firstValue("Location")).hasValueSatisfying(loc ->
                assertThat(loc).endsWith("/login"));

        HttpResponse<String> anonJson = enviarGet("/actuator/info", null, "application/json");
        assertThat(anonJson.statusCode()).isEqualTo(401);

        String jsession = autenticarOperador("operador.actuator.info");
        HttpResponse<String> autenticado = enviarGet("/actuator/info", jsession, "application/json");
        assertThat(autenticado.statusCode()).isEqualTo(200);
        assertThat(autenticado.body())
                .contains("\"build\"")
                .contains("\"artifact\":\"rag-mongodb-atlas-11labs\"")
                .doesNotContain("clave-simulada-actuator", "password", "api-key");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/actuator/env",
            "/actuator/beans",
            "/actuator/configprops",
            "/actuator/heapdump",
            "/actuator/mappings",
            "/actuator/loggers",
            "/actuator/threaddump"
    })
    void endpointsSensiblesNoEstanExpuestosNiSinSesionNiConSesion(String ruta) throws Exception {
        HttpResponse<String> anonJson = enviarGet(ruta, null, "application/json");
        assertThat(anonJson.statusCode()).isEqualTo(401);

        String jsession = autenticarOperador("operador.actuator.sensibles");
        HttpResponse<String> autenticado = enviarGet(ruta, jsession, "application/json");
        assertThat(autenticado.statusCode())
                .as("El endpoint sensible %s no debe quedar expuesto", ruta)
                .isEqualTo(404);
    }

    private String autenticarOperador(String usuario) throws Exception {
        String clave = generarClaveAleatoria(16);
        when(operadorLecturaRepository.buscarPorUsername(eq(usuario)))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        usuario, passwordEncoder.encode(clave), "Operador Actuator"
                )));

        HttpResponse<String> getLogin = enviarGet("/login", null, "text/html");
        assertThat(getLogin.statusCode()).isEqualTo(200);
        String jsessionPre = extraerValorJsessionId(obtenerSetCookieJsessionId(getLogin));
        String csrf = extraerCsrf(getLogin.body());

        String body = "username=" + URLEncoder.encode(usuario, StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(clave, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8);
        HttpRequest postLogin = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .header("Cookie", "JSESSIONID=" + jsessionPre)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> respLogin = HTTP_SIN_REDIRECCION.send(
                postLogin, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        assertThat(respLogin.statusCode()).isEqualTo(302);
        return extraerValorJsessionId(obtenerSetCookieJsessionId(respLogin));
    }

    private HttpResponse<String> enviarGet(String ruta, String jsessionId, String accept) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .GET();
        if (jsessionId != null) {
            builder.header("Cookie", "JSESSIONID=" + jsessionId);
        }
        if (accept != null) {
            builder.header("Accept", accept);
        }
        return HTTP_SIN_REDIRECCION.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String obtenerSetCookieJsessionId(HttpResponse<?> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("JSESSIONID="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No se emitió Set-Cookie para JSESSIONID"));
    }

    private static String extraerValorJsessionId(String setCookie) {
        Matcher m = PATRON_JSESSIONID.matcher(setCookie);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private static String extraerCsrf(String html) {
        Matcher m = PATRON_CSRF.matcher(html);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private static String generarClaveAleatoria(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }
}

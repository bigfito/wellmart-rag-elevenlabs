package cloud.bigfito.rag.config.acceso;

import java.time.Duration;
import java.time.ZoneId;

import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.web.server.Cookie;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.web.server.servlet.Session;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas unitarias y de filtro web de la seguridad base (T2, RF-36):
 * rutas públicas y protegidas, cookie {@code JSESSIONID}, caducidad de 8 horas,
 * respuesta {@code 401} en segundo plano y redirección a {@code /login?expired}.
 */
@WebMvcTest(ConversacionController.class)
@Import(SeguridadConfig.class)
class SeguridadBaseTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CopilotoService copilotoService;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @Configuration
    @EnableConfigurationProperties({AccesoProperties.class, ServerProperties.class})
    static class PropiedadesTestConfig {
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(
                    ValidationAutoConfiguration.class,
                    PropertyPlaceholderAutoConfiguration.class,
                    PropiedadesTestConfig.class
            )
            .withInitializer(ctx -> {
                try {
                    PropertySource<?> yaml = new YamlPropertySourceLoader()
                            .load("application", new ClassPathResource("application.yml"))
                            .getFirst();
                    ctx.getEnvironment().getPropertySources().addLast(yaml);
                } catch (Exception ex) {
                    throw new IllegalStateException("No se pudo cargar application.yml", ex);
                }
            });

    @Test
    void propiedadesDeSesionYAccesoCumplenOchoHorasCookieJsessionIdYValidacionEstricta() {
        contextRunner.run(ctx -> {
            assertThat(ctx).hasNotFailed();

            ServerProperties server = ctx.getBean(ServerProperties.class);
            var sesion = server.getServlet().getSession();
            assertThat(sesion.getTimeout()).isEqualTo(Duration.ofHours(8));
            assertThat(sesion.getTrackingModes()).containsExactly(Session.SessionTrackingMode.COOKIE);
            assertThat(sesion.getCookie().getName()).isEqualTo("JSESSIONID");
            assertThat(sesion.getCookie().getHttpOnly()).isTrue();
            assertThat(sesion.getCookie().getSameSite()).isEqualTo(Cookie.SameSite.LAX);
            assertThat(sesion.getCookie().getSecure()).isFalse();

            AccesoProperties acceso = ctx.getBean(AccesoProperties.class);
            assertThat(acceso.cookieSegura()).isFalse();
            assertThat(acceso.bcryptCosto()).isEqualTo(12);
            assertThat(acceso.intentos().maximo()).isEqualTo(5);
            assertThat(acceso.intentos().bloqueo()).isEqualTo(Duration.ofMinutes(15));
            assertThat(acceso.intentos().maximoPorIp()).isEqualTo(20);
            assertThat(acceso.intentos().ventanaPorIp()).isEqualTo(Duration.ofMinutes(15));
            assertThat(acceso.intentos().capacidadMaxima()).isGreaterThanOrEqualTo(16);
        });

        // Con HTTPS activado por propiedad, la cookie pasa a Secure=true
        contextRunner.withPropertyValues("wellmart.acceso.cookie-segura=true")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    ServerProperties server = ctx.getBean(ServerProperties.class);
                    assertThat(server.getServlet().getSession().getCookie().getSecure()).isTrue();
                });

        // Casos negativos: costo BCrypt menor a 12, intentos <= 0 y bloqueo/ventana <= 0 fallan al arrancar
        contextRunner.withPropertyValues("wellmart.acceso.bcrypt-costo=10")
                .run(ctx -> assertThat(ctx).hasFailed());
        contextRunner.withPropertyValues("wellmart.acceso.intentos.maximo=0")
                .run(ctx -> assertThat(ctx).hasFailed());
        contextRunner.withPropertyValues("wellmart.acceso.intentos.bloqueo=0s")
                .run(ctx -> assertThat(ctx).hasFailed());
        contextRunner.withPropertyValues("wellmart.acceso.intentos.maximo-por-ip=0")
                .run(ctx -> assertThat(ctx).hasFailed());
        contextRunner.withPropertyValues("wellmart.acceso.intentos.ventana-por-ip=0s")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void pantallasProtegidasPidenSesionMientrasLoginYRecursosEstaticosSonPublicos() throws Exception {
        // Sin sesión: las pantallas redirigen a /login
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/home"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/pedidos"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(post("/home").with(csrf()).param("consulta", "hola"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        // Recursos estáticos son públicos sin sesión
        mockMvc.perform(get("/css/wellmart.css"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/iconos.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/assets/icons/book-2.svg"))
                .andExpect(status().isOk());

        // /login no exige sesión previa (no redirige ni devuelve 401/403)
        mockMvc.perform(get("/login"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(302, 401, 403));
    }

    @Test
    @WithMockUser(username = "maria.lopez")
    void envioPostSinTokenCsrfOTokenInvalidoSeRechazaCon403InclusoConSesionActiva() throws Exception {
        mockMvc.perform(post("/home").param("consulta", "hola"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/home").with(csrf().useInvalidToken()).param("consulta", "hola"))
                .andExpect(status().isForbidden());
    }

    @Test
    void peticionesEnSegundoPlanoSinSesionReciben401ConAcceptJsonOXRequestedWith() throws Exception {
        mockMvc.perform(get("/home").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/home").header("Accept", "application/json, text/plain, */*"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/home").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/home").with(csrf())
                        .header("X-Requested-With", "fetch")
                        .param("consulta", "hola"))
                .andExpect(status().isUnauthorized());

        // Caso negativo: encabezado X-Requested-With vacío y navegación HTML redirige a /login
        mockMvc.perform(get("/home")
                        .header("X-Requested-With", "   ")
                        .accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void sesionVencidaRedirigeALoginExpiredEnPaginaDevuelve401EnSegundoPlanoYNoBloqueaRecursosEstaticos()
            throws Exception {
        RequestPostProcessor sesionExpirada = request -> {
            request.setRequestedSessionId("jsession-expirada-8h");
            request.setRequestedSessionIdValid(false);
            return request;
        };

        mockMvc.perform(get("/home").with(sesionExpirada))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?expired"));

        mockMvc.perform(get("/home").with(sesionExpirada).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/home").with(sesionExpirada).header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized());

        // Abrir /login directamente con una cookie inválida NO redirige a /login?expired
        mockMvc.perform(get("/login").with(sesionExpirada))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).isNull());

        // Un recurso estático sigue cargando aunque el navegador envíe una cookie caducada
        mockMvc.perform(get("/css/wellmart.css").with(sesionExpirada))
                .andExpect(status().isOk());
    }
}

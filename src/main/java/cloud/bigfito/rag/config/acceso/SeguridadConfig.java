package cloud.bigfito.rag.config.acceso;

import java.time.Clock;
import java.util.Locale;

import cloud.bigfito.rag.service.acceso.ControlIntentosAccesoService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.SessionManagementConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.session.InvalidSessionStrategy;
import org.springframework.security.web.session.SimpleRedirectInvalidSessionStrategy;

/**
 * Configuración central de seguridad web de Wellmart ROC (RF-29, RF-36, RF-37 y RF-39).
 * <p>
 * Protege todas las rutas de negocio exigiendo una sesión autenticada, mantiene públicos
 * únicamente {@code /login} y los recursos estáticos ({@code /css/**}, {@code /js/**},
 * {@code /assets/**}), rota el identificador de sesión al iniciar sesión, devuelve
 * {@code 401} a peticiones en segundo plano sin sesión válida, redirige las páginas con
 * sesión vencida a {@code /login?expired} y aplica el bloqueo temporal de intentos fallidos.
 */
@Configuration
@EnableConfigurationProperties(AccesoProperties.class)
public class SeguridadConfig {

    public static final String RUTA_LOGIN = "/login";
    public static final String RUTA_LOGIN_ERROR = "/login?error";
    public static final String RUTA_LOGIN_BLOQUEADA = "/login?locked";
    public static final String RUTA_LOGIN_EXPIRADA = "/login?expired";
    public static final String RUTA_LOGIN_CERRADA = "/login?logout";
    public static final String RUTA_HOME = "/home";

    /**
     * Codificador BCrypt con el factor de costo exigido por el validador de {@code USUARIO} (12).
     */
    @Bean
    public PasswordEncoder passwordEncoder(AccesoProperties properties) {
        return new BCryptPasswordEncoder(properties.bcryptCosto());
    }

    /**
     * Cadena liviana para recursos estáticos públicos: no crea ni valida sesiones HTTP
     * para evitar redirecciones sobre hojas de estilo, scripts, tipografías o iconos
     * cuando el navegador conserva una cookie {@code JSESSIONID} caducada.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain recursosEstaticosFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/css/**", "/js/**", "/assets/**")
                .requestCache(AbstractHttpConfigurer::disable)
                .securityContext(AbstractHttpConfigurer::disable)
                .sessionManagement(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    /**
     * Cadena principal de seguridad para las pantallas y acciones de la aplicación.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain aplicacionFilterChain(
            HttpSecurity http,
            AccesoProperties properties,
            ObjectProvider<ControlIntentosAccesoService> controlIntentosProvider,
            ObjectProvider<Clock> clockProvider
    ) throws Exception {
        ControlIntentosAccesoService controlIntentos = controlIntentosProvider.getIfAvailable(
                () -> new ControlIntentosAccesoService(properties, clockProvider.getIfAvailable(Clock::systemUTC))
        );

        AuthenticationEntryPoint entryPointLogin = crearPuntoEntradaAutenticacion();
        InvalidSessionStrategy estrategiaExpirada = crearEstrategiaSesionVencida();
        AuthenticationSuccessHandler manejadorExito = crearManejadorExitoLogin(controlIntentos);
        AuthenticationFailureHandler manejadorFallo = crearManejadorFalloLogin(controlIntentos);

        http.authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                        .requestMatchers(HttpMethod.POST, "/idioma").permitAll()
                        .requestMatchers(RUTA_LOGIN).permitAll()
                        .anyRequest().authenticated()
                )
                .csrf(Customizer.withDefaults())
                .addFilterBefore(
                        new FiltroSesionLimpiaEnLogin(),
                        CsrfFilter.class
                )
                .addFilterBefore(
                        new FiltroBloqueoIntentosLogin(controlIntentos),
                        UsernamePasswordAuthenticationFilter.class
                )
                .formLogin(form -> form
                        .loginPage(RUTA_LOGIN)
                        .successHandler(manejadorExito)
                        .failureHandler(manejadorFallo)
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl(RUTA_LOGIN_CERRADA)
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll()
                )
                .sessionManagement(sm -> sm
                        .sessionFixation(SessionManagementConfigurer.SessionFixationConfigurer::changeSessionId)
                        .invalidSessionStrategy(estrategiaExpirada)
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPointLogin)
                );

        return http.build();
    }

    /**
     * Determina si una petición proviene de una llamada asíncrona en segundo plano
     * mediante los encabezados {@code Accept: application/json} o {@code X-Requested-With} (RF-36).
     */
    public static boolean esPeticionSegundoPlano(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        if (accept != null && accept.toLowerCase(Locale.ROOT).contains("application/json")) {
            return true;
        }
        String xRequestedWith = request.getHeader("X-Requested-With");
        return xRequestedWith != null && !xRequestedWith.isBlank();
    }

    private static AuthenticationSuccessHandler crearManejadorExitoLogin(
            ControlIntentosAccesoService controlIntentos
    ) {
        SimpleUrlAuthenticationSuccessHandler delegate = new SimpleUrlAuthenticationSuccessHandler(RUTA_HOME);
        delegate.setAlwaysUseDefaultTargetUrl(true);
        return (request, response, authentication) -> {
            controlIntentos.registrarExito(authentication.getName(), request.getRemoteAddr());
            delegate.onAuthenticationSuccess(request, response, authentication);
        };
    }

    private static AuthenticationFailureHandler crearManejadorFalloLogin(
            ControlIntentosAccesoService controlIntentos
    ) {
        RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();
        return (request, response, exception) -> {
            String username = request.getParameter("username");
            boolean bloqueado = controlIntentos.registrarFallo(username, request.getRemoteAddr());
            String destino = bloqueado ? RUTA_LOGIN_BLOQUEADA : RUTA_LOGIN_ERROR;
            redirectStrategy.sendRedirect(request, response, destino);
        };
    }

    private static AuthenticationEntryPoint crearPuntoEntradaAutenticacion() {
        LoginUrlAuthenticationEntryPoint loginEntryPoint = new LoginUrlAuthenticationEntryPoint(RUTA_LOGIN);
        loginEntryPoint.setFavorRelativeUris(true);
        return (request, response, authException) -> {
            if (esPeticionSegundoPlano(request)) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            loginEntryPoint.commence(request, response, authException);
        };
    }

    private static InvalidSessionStrategy crearEstrategiaSesionVencida() {
        SimpleRedirectInvalidSessionStrategy redirectExpired =
                new SimpleRedirectInvalidSessionStrategy(RUTA_LOGIN_EXPIRADA);
        redirectExpired.setCreateNewSession(true);
        return (request, response) -> {
            // Si nunca se envió una cookie de sesión, la ausencia de token CSRF es un envío sin CSRF (403),
            // no una sesión vencida por inactividad.
            if (request.getRequestedSessionId() == null) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            if (esPeticionSegundoPlano(request)) {
                request.getSession(true);
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            redirectExpired.onInvalidSessionDetected(request, response);
        };
    }
}

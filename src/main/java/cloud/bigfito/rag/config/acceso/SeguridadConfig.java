package cloud.bigfito.rag.config.acceso;

import java.time.Clock;
import java.util.Locale;
import java.util.Map;

import cloud.bigfito.rag.service.acceso.ControlIntentosAccesoService;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria;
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
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.authentication.logout.SimpleUrlLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.session.InvalidSessionStrategy;
import org.springframework.security.web.session.SimpleRedirectInvalidSessionStrategy;

/**
 * Configuración central de seguridad web de Wellmart ROC (RF-29, RF-36, RF-37 y RF-39).
 * <p>
 * Protege todas las rutas de negocio exigiendo una sesión autenticada, mantiene públicos
 * únicamente {@code /login}, las sondas de salud sin detalles de Actuator
 * ({@code /actuator/health/**}) y los recursos estáticos ({@code /css/**}, {@code /js/**},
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
     * Codificador BCrypt con el factor de costo exigido por el validador de {@code usuario} (12).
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
     * Cadena liviana y sin estado para las sondas de salud de Spring Boot Actuator
     * ({@code /actuator/health}, {@code /actuator/health/liveness} y {@code /actuator/health/readiness}):
     * solo permite lectura ({@code GET}/{@code HEAD}) sin crear sesiones HTTP ni exponer detalles
     * internos; el resto de endpoints de Actuator (como {@code /actuator/info}) exige sesión autenticada.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain saludActuatorFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/actuator/health", "/actuator/health/**")
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .securityContext(AbstractHttpConfigurer::disable)
                .sessionManagement(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/actuator/health", "/actuator/health/**").permitAll()
                        .anyRequest().denyAll()
                );
        return http.build();
    }

    /**
     * Cadena principal de seguridad para las pantallas y acciones de la aplicación.
     */
    @Bean
    @Order(3)
    public SecurityFilterChain aplicacionFilterChain(
            HttpSecurity http,
            AccesoProperties properties,
            ObjectProvider<ControlIntentosAccesoService> controlIntentosProvider,
            ObjectProvider<Clock> clockProvider,
            ObjectProvider<AuditoriaOperativaService> auditoriaProvider
    ) throws Exception {
        ControlIntentosAccesoService controlIntentos = controlIntentosProvider.getIfAvailable(
                () -> new ControlIntentosAccesoService(properties, clockProvider.getIfAvailable(Clock::systemUTC))
        );

        AuditoriaOperativaService auditoria = auditoriaProvider.getIfAvailable(AuditoriaOperativaService::new);
        AuthenticationEntryPoint entryPointLogin = crearPuntoEntradaAutenticacion(auditoria);
        InvalidSessionStrategy estrategiaExpirada = crearEstrategiaSesionVencida(auditoria);
        AuthenticationSuccessHandler manejadorExito = crearManejadorExitoLogin(controlIntentos, auditoria);
        AuthenticationFailureHandler manejadorFallo = crearManejadorFalloLogin(controlIntentos, auditoria);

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
                        new FiltroBloqueoIntentosLogin(controlIntentos, auditoria),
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
                        .logoutSuccessHandler(crearManejadorCierreSesion(auditoria))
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
            ControlIntentosAccesoService controlIntentos, AuditoriaOperativaService auditoria
    ) {
        SimpleUrlAuthenticationSuccessHandler delegate = new SimpleUrlAuthenticationSuccessHandler(RUTA_HOME);
        delegate.setAlwaysUseDefaultTargetUrl(true);
        return (request, response, authentication) -> {
            controlIntentos.registrarExito(authentication.getName(), request.getRemoteAddr());
            auditoria.registrarConOperador(authentication.getName(), EventoAuditoria.LOGIN_OK, ResultadoAuditoria.OK,
                    Map.of("ip", SanitizadorAuditoria.ofuscarIp(request.getRemoteAddr())));
            delegate.onAuthenticationSuccess(request, response, authentication);
        };
    }

    private static AuthenticationFailureHandler crearManejadorFalloLogin(
            ControlIntentosAccesoService controlIntentos, AuditoriaOperativaService auditoria
    ) {
        RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();
        return (request, response, exception) -> {
            String username = request.getParameter("username");
            boolean bloqueado = controlIntentos.registrarFallo(username, request.getRemoteAddr());
            auditoria.registrarConOperador(username,
                    bloqueado ? EventoAuditoria.LOGIN_BLOQUEADO : EventoAuditoria.LOGIN_FAIL,
                    bloqueado ? ResultadoAuditoria.BLOQUEADO : ResultadoAuditoria.RECHAZADO,
                    Map.of("ip", SanitizadorAuditoria.ofuscarIp(request.getRemoteAddr()),
                            "motivo", bloqueado ? "intentos_excedidos" : "credenciales_invalidas"));
            String destino = bloqueado ? RUTA_LOGIN_BLOQUEADA : RUTA_LOGIN_ERROR;
            redirectStrategy.sendRedirect(request, response, destino);
        };
    }

    private static LogoutSuccessHandler crearManejadorCierreSesion(AuditoriaOperativaService auditoria) {
        SimpleUrlLogoutSuccessHandler delegate = new SimpleUrlLogoutSuccessHandler();
        delegate.setDefaultTargetUrl(RUTA_LOGIN_CERRADA);
        return (request, response, authentication) -> {
            String operador = authentication != null ? authentication.getName() : SanitizadorAuditoria.SIN_VALOR;
            auditoria.registrarConOperador(operador, EventoAuditoria.LOGOUT_OK, ResultadoAuditoria.OK,
                    Map.of("ip", SanitizadorAuditoria.ofuscarIp(request.getRemoteAddr())));
            delegate.onLogoutSuccess(request, response, authentication);
        };
    }

    private static AuthenticationEntryPoint crearPuntoEntradaAutenticacion(AuditoriaOperativaService auditoria) {
        LoginUrlAuthenticationEntryPoint loginEntryPoint = new LoginUrlAuthenticationEntryPoint(RUTA_LOGIN);
        loginEntryPoint.setFavorRelativeUris(true);
        return (request, response, authException) -> {
            boolean segundoPlano = esPeticionSegundoPlano(request);
            auditoria.registrarConOperador(SanitizadorAuditoria.SIN_VALOR, EventoAuditoria.ACCESO_NO_AUTENTICADO,
                    ResultadoAuditoria.RECHAZADO, Map.of("ip", SanitizadorAuditoria.ofuscarIp(request.getRemoteAddr()),
                            "ruta", request.getRequestURI(), "modo", segundoPlano ? "segundo_plano" : "navegacion"));
            if (segundoPlano) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            loginEntryPoint.commence(request, response, authException);
        };
    }

    private static InvalidSessionStrategy crearEstrategiaSesionVencida(AuditoriaOperativaService auditoria) {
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
            auditoria.registrarConOperador(SanitizadorAuditoria.SIN_VALOR, EventoAuditoria.SESION_EXPIRADA,
                    ResultadoAuditoria.RECHAZADO, Map.of("ip", SanitizadorAuditoria.ofuscarIp(request.getRemoteAddr()),
                            "ruta", request.getRequestURI()));
            if (esPeticionSegundoPlano(request)) {
                request.getSession(true);
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            redirectExpired.onInvalidSessionDetected(request, response);
        };
    }
}

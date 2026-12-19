package cloud.bigfito.rag.config.acceso;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import cloud.bigfito.rag.service.acceso.AltaOperadoresService;
import jakarta.servlet.FilterRegistration;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRegistration;
import jakarta.servlet.SessionCookieConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.server.WebServerException;
import org.springframework.boot.web.server.servlet.ServletWebServerFactory;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Configuración exclusiva del perfil {@code seed} (RF-38).
 * <p>
 * Sustituye la fábrica de Tomcat por una implementación inerte en memoria que nunca
 * instancia Tomcat ni abre puertos TCP, ejecuta el alta de operadores al iniciar y
 * cierra el contexto automáticamente al concluir para que el proceso termine solo.
 */
@Configuration
@Profile("seed")
public class AltaOperadoresSeedConfig {

    private static final Logger log = LoggerFactory.getLogger(AltaOperadoresSeedConfig.class);

    private final ConfigurableApplicationContext applicationContext;
    private final boolean cerrarAlTerminar;

    public AltaOperadoresSeedConfig(
            ConfigurableApplicationContext applicationContext,
            @Value("${wellmart.acceso.alta.cerrar-contexto:true}") boolean cerrarAlTerminar
    ) {
        this.applicationContext = applicationContext;
        this.cerrarAlTerminar = cerrarAlTerminar;
    }

    /**
     * Impide que Tomcat arranque o enlace puertos cuando se ejecuta el perfil {@code seed},
     * suministrando un {@link ServletContext} inerte en memoria para satisfacer los beans web.
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public ServletWebServerFactory sinServidorWebSeedFactory() {
        return initializers -> {
            ServletContext contextoInerte = crearServletContextInerte();
            try {
                for (ServletContextInitializer initializer : initializers) {
                    initializer.onStartup(contextoInerte);
                }
            } catch (ServletException ex) {
                throw new WebServerException("No se pudo preparar el contexto inerte del perfil seed.", ex);
            }
            return new WebServer() {
                @Override
                public void start() {
                    // Intencionalmente vacío: el perfil seed no levanta servidor HTTP (RF-38).
                }

                @Override
                public void stop() {
                }

                @Override
                public int getPort() {
                    return -1;
                }
            };
        };
    }

    /**
     * Ejecuta el alta o actualización de operadores en cuanto el contexto termina de inicializarse.
     */
    @Bean
    public ApplicationRunner altaOperadoresRunner(AltaOperadoresService altaOperadoresService) {
        return args -> {
            log.info("Iniciando alta de operadores (perfil seed, sin servidor web)...");
            altaOperadoresService.ejecutarAltaDesdeConfiguracion();
        };
    }

    /**
     * Cierra el contexto tras concluir {@code ApplicationReadyEvent} (al publicarse {@link ReadinessState#ACCEPTING_TRAFFIC})
     * para que el proceso del perfil {@code seed} termine solo sin interrumpir otros oyentes de arranque.
     */
    @Order(Ordered.LOWEST_PRECEDENCE)
    @EventListener
    public void cerrarContextoAlConcluirSeed(AvailabilityChangeEvent<?> event) {
        if (cerrarAlTerminar
                && event.getState() == ReadinessState.ACCEPTING_TRAFFIC
                && applicationContext.isActive()) {
            log.info("Cerrando contexto del perfil seed tras completar el alta de operadores.");
            applicationContext.close();
        }
    }

    private static ServletContext crearServletContextInerte() {
        ClassLoader cl = AltaOperadoresSeedConfig.class.getClassLoader();
        Map<String, Object> atributos = new ConcurrentHashMap<>();
        Map<String, String> parametrosInit = new ConcurrentHashMap<>();

        FilterRegistration.Dynamic filtroInerte = crearProxyInerte(cl, FilterRegistration.Dynamic.class);
        ServletRegistration.Dynamic servletInerte = crearProxyInerte(cl, ServletRegistration.Dynamic.class);
        SessionCookieConfig cookieInerte = crearProxyInerte(cl, SessionCookieConfig.class);

        return (ServletContext) Proxy.newProxyInstance(
                cl,
                new Class<?>[]{ServletContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAttribute" -> args[0] == null ? null : atributos.get((String) args[0]);
                    case "setAttribute" -> {
                        if (args[0] != null) {
                            if (args[1] != null) {
                                atributos.put((String) args[0], args[1]);
                            } else {
                                atributos.remove((String) args[0]);
                            }
                        }
                        yield null;
                    }
                    case "removeAttribute" -> {
                        if (args[0] != null) {
                            atributos.remove((String) args[0]);
                        }
                        yield null;
                    }
                    case "getAttributeNames" -> Collections.enumeration(atributos.keySet());
                    case "getInitParameter" -> args[0] == null ? null : parametrosInit.get((String) args[0]);
                    case "setInitParameter" -> {
                        if (args[0] != null && args[1] != null) {
                            yield parametrosInit.putIfAbsent((String) args[0], (String) args[1]) == null;
                        }
                        yield false;
                    }
                    case "getInitParameterNames" -> Collections.enumeration(parametrosInit.keySet());
                    case "getContextPath", "getVirtualServerName" -> "";
                    case "getServerInfo" -> "wellmart-seed-inert";
                    case "getClassLoader" -> cl;
                    case "getMajorVersion", "getEffectiveMajorVersion" -> 6;
                    case "getMinorVersion", "getEffectiveMinorVersion" -> 1;
                    case "addFilter" -> filtroInerte;
                    case "addServlet", "addJspFile" -> servletInerte;
                    case "getSessionCookieConfig" -> cookieInerte;
                    case "getFilterRegistrations", "getServletRegistrations" -> Collections.emptyMap();
                    case "getDefaultSessionTrackingModes", "getEffectiveSessionTrackingModes" -> Collections.emptySet();
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "ServletContextInerteSeed";
                    default -> valorPorOmision(method.getReturnType());
                }
        );
    }

    @SuppressWarnings("unchecked")
    private static <T> T crearProxyInerte(ClassLoader cl, Class<T> interfaz) {
        return (T) Proxy.newProxyInstance(
                cl,
                new Class<?>[]{interfaz},
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> interfaz.getSimpleName() + "InerteSeed";
                    default -> valorPorOmision(method.getReturnType());
                }
        );
    }

    private static Object valorPorOmision(Class<?> tipoRetorno) {
        if (tipoRetorno == boolean.class) {
            return false;
        }
        if (tipoRetorno == int.class) {
            return 0;
        }
        if (tipoRetorno == Set.class) {
            return Collections.emptySet();
        }
        if (tipoRetorno == Map.class) {
            return Collections.emptyMap();
        }
        return null;
    }
}

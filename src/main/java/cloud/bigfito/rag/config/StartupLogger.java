package cloud.bigfito.rag.config;

import com.mongodb.ConnectionString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Registra en el log con qué configuración arrancó la aplicación.
 * Nunca escribe credenciales: de MongoDB solo toma servidores y base de datos, y de
 * PostgreSQL, la URL y el nombre del usuario.
 */
@Component
class StartupLogger {

    private static final Logger log = LoggerFactory.getLogger(StartupLogger.class);

    private final Environment env;

    StartupLogger(Environment env) {
        this.env = env;
    }

    @EventListener(ApplicationReadyEvent.class)
    void logStartup() {
        log.info("Wellmart ROC listo. Puerto: {}. Modelo LLM: {}.",
                env.getProperty("local.server.port", env.getProperty("server.port", "8080")),
                env.getProperty("spring.ai.anthropic.chat.model"));
        log.info("MongoDB: {}. PostgreSQL: {} con el usuario {}. Zona horaria: {}.",
                mongoTarget(),
                env.getProperty("spring.datasource.url"),
                env.getProperty("spring.datasource.username"),
                env.getProperty("wellmart.zona-horaria"));
        if (env.getProperty("spring.ai.anthropic.api-key", "").isBlank()) {
            log.warn("ANTHROPIC_API_KEY no está definida: las llamadas al LLM fallarán.");
        }
        if (env.getProperty("spring.datasource.password", "").isBlank()) {
            log.warn("POSTGRES_COPILOT_PASSWORD no está definida: las consultas de pedidos fallarán.");
        }
        if (new ConnectionString(env.getProperty("spring.mongodb.uri", "mongodb://localhost")).getCredential() == null) {
            log.warn("La URI de MongoDB no lleva usuario: MongoDB rechazará las consultas.");
        }
    }

    private String mongoTarget() {
        String uri = env.getProperty("spring.mongodb.uri");
        if (uri == null) {
            return "sin configurar";
        }
        ConnectionString cs = new ConnectionString(uri);
        // La base es la de spring.mongodb.database; la de la URI solo vale si esa falta.
        return cs.getHosts() + "/" + env.getProperty("spring.mongodb.database", String.valueOf(cs.getDatabase()));
    }
}

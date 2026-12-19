package cloud.bigfito.rag.config.memoria;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuración de las propiedades tipadas de la memoria conversacional de corto plazo (RF-03).
 */
@Configuration
@EnableConfigurationProperties(MemoriaProperties.class)
public class MemoriaConfig {
}

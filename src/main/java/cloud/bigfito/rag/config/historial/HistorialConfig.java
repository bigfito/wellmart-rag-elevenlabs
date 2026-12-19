package cloud.bigfito.rag.config.historial;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Activa {@link HistorialProperties} sin tocar la configuración general. */
@Configuration
@EnableConfigurationProperties(HistorialProperties.class)
public class HistorialConfig {
}

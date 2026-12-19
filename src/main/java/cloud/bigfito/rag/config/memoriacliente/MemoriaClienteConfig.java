package cloud.bigfito.rag.config.memoriacliente;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra las propiedades de la memoria de largo plazo del cliente (RF-04).
 */
@Configuration
@EnableConfigurationProperties(MemoriaClienteProperties.class)
public class MemoriaClienteConfig {
}

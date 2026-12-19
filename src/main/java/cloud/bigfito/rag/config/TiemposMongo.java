package cloud.bigfito.rag.config;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Aplica los tiempos de {@code wellmart.mongodb}. Spring Boot 4.2 no los publica
 * como propiedades de {@code spring.mongodb} y la URI llega desde {@code .env}.
 */
@Configuration
public class TiemposMongo {

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    MongoClientSettingsBuilderCustomizer tiemposDelCliente(
            @Value("${wellmart.mongodb.seleccion-servidor}") Duration seleccionServidor,
            @Value("${wellmart.mongodb.conexion}") Duration conexion,
            @Value("${wellmart.mongodb.lectura}") Duration lectura
    ) {
        return builder -> builder
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(
                        seleccionServidor.toMillis(), TimeUnit.MILLISECONDS))
                .applyToSocketSettings(socket -> socket
                        .connectTimeout(conexion.toMillis(), TimeUnit.MILLISECONDS)
                        .readTimeout(lectura.toMillis(), TimeUnit.MILLISECONDS));
    }
}

package cloud.bigfito.rag.config;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** Impide usar las credenciales o el modo vectorial de Atlas en el laboratorio (RF-64). */
@Configuration(proxyBeanMethods = false)
@Profile("!atlas")
class ValidacionLocal {

    private static final Set<String> HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "mongod");

    @Bean
    static BeanFactoryPostProcessor validarDestinoLocal(Environment entorno) {
        return fabrica -> {
            // Un perfil auxiliar como dev o seed desactiva el predeterminado de Spring.
            if (!entorno.matchesProfiles("local")) {
                throw new IllegalStateException("Selecciona atlas o local junto con los perfiles auxiliares.");
            }
            validarUri(entorno, "spring.mongodb.uri", "MONGODB_URI");
            if (entorno.matchesProfiles("seed")) {
                validarUri(entorno, "wellmart.acceso.alta.uri", "MONGODB_ALTA_URI");
            }
            if (!"local".equalsIgnoreCase(entorno.getProperty("wellmart.busqueda.modo-vector", "local"))) {
                throw new IllegalStateException("El perfil local requiere wellmart.busqueda.modo-vector=local.");
            }
            if (!"local".equalsIgnoreCase(entorno.getProperty("wellmart.memoria.modo-vector", "local"))) {
                throw new IllegalStateException("El perfil local requiere wellmart.memoria.modo-vector=local. "
                        + "Los títulos y las memorias del cliente usan los vectores locales de voyage-4-nano.");
            }
        };
    }

    private static void validarUri(Environment entorno, String propiedad, String variable) {
        try {
            URI uri = URI.create(entorno.getProperty(propiedad, ""));
            if ("mongodb".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && HOSTS.contains(uri.getHost().toLowerCase(Locale.ROOT)) && uri.getFragment() == null) {
                return;
            }
        } catch (IllegalArgumentException ex) {
            // Las excepciones de URI y de resolución pueden incluir credenciales.
            throw errorDestino(variable);
        }
        throw errorDestino(variable);
    }

    private static IllegalStateException errorDestino(String variable) {
        return new IllegalStateException("El perfil local requiere " + variable + " de MongoDB Community local.");
    }
}

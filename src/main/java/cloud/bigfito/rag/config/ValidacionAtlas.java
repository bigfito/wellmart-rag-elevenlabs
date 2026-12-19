package cloud.bigfito.rag.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** Impide que el perfil atlas use por accidente el destino local del archivo .env (RF-64). */
@Configuration(proxyBeanMethods = false)
@Profile("atlas")
class ValidacionAtlas {

    /** Valida las propiedades efectivas antes de crear clientes o enlazar credenciales. */
    @Bean
    static BeanFactoryPostProcessor validarDestinoAtlas(Environment entorno) {
        return fabrica -> {
            if (entorno.matchesProfiles("local")) {
                throw new IllegalStateException("Los perfiles local y atlas son excluyentes.");
            }
            String host = propiedad(entorno, "WELLMART_ATLAS_HOST");
            if (host != null) {
                validarCorte(entorno, host);
            }
            validarUri(entorno, "spring.mongodb.uri", "MONGODB_ATLAS_URI", host, "wellmart_app");
            String base = propiedad(entorno, "spring.mongodb.database");
            if ((host != null || base != null) && !"wellmart".equals(base)) {
                throw new IllegalStateException("El perfil atlas requiere la base wellmart.");
            }
            if (entorno.matchesProfiles("seed")) {
                validarUri(entorno, "wellmart.acceso.alta.uri", "MONGODB_ATLAS_ALTA_URI", host, "wellmart_alta");
            }
        };
    }

    private static String propiedad(Environment entorno, String nombre) {
        try {
            return entorno.getProperty(nombre);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("No se pudo resolver " + nombre + " para el perfil atlas.");
        }
    }

    // La ausencia permite el piloto. Si se define el host, incluso vacío, se comprueba todo el corte.
    private static void validarCorte(Environment entorno, String host) {
        try {
            URI destino = URI.create("mongodb+srv://" + host);
            if (!host.equals(destino.getHost()) || !esDestinoAtlas(destino)) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Revisa WELLMART_ATLAS_HOST. Se requiere el nombre DNS del M10.");
        }
        if (!"true".equalsIgnoreCase(propiedad(entorno, "spring.mongodb.ssl.enabled"))) {
            throw new IllegalStateException("El traslado requiere spring.mongodb.ssl.enabled=true.");
        }
        if (!"atlas-auto-embed".equalsIgnoreCase(propiedad(entorno, "wellmart.busqueda.modo-vector"))) {
            throw new IllegalStateException("El traslado requiere wellmart.busqueda.modo-vector=atlas-auto-embed.");
        }
        String usuario = propiedad(entorno, "spring.mongodb.username");
        if (usuario != null && !"wellmart_app".equals(usuario)) {
            throw new IllegalStateException("Revisa spring.mongodb.username. El traslado requiere wellmart_app.");
        }
        if (!entorno.matchesProfiles("seed")) {
            String alta = propiedad(entorno, "wellmart.acceso.alta.uri");
            if (alta != null && !alta.isBlank()) {
                throw new IllegalStateException("Reserva MONGODB_ATLAS_ALTA_URI para el perfil atlas,seed.");
            }
        }
    }

    private static void validarUri(Environment entorno, String propiedad, String variable,
                                   String host, String usuario) {
        try {
            // ConnectionString con SRV resolvería registros TXT durante la validación.
            URI uri = URI.create(entorno.getProperty(propiedad, ""));
            if ("wellmart_app:".equals(uri.getRawUserInfo())) {
                throw new IllegalStateException("Falta MONGODB_ATLAS_PASSWORD en MONGODB_ATLAS_URI.");
            }
            if (host != null && (!host.equalsIgnoreCase(uri.getHost())
                    || !usuarioCorrecto(uri.getRawUserInfo(), usuario))) {
                throw new IllegalStateException("Revisa " + variable + ". Debe usar " + usuario
                        + " con contraseña en WELLMART_ATLAS_HOST.");
            }
            if (esDestinoAtlas(uri) && opcionesSeguras(uri.getRawQuery())) {
                return;
            }
        } catch (IllegalArgumentException ex) {
            // Tanto el analizador como la resolución de variables pueden incluir secretos en la causa.
            throw errorConfiguracion(variable);
        }
        throw errorConfiguracion(variable);
    }

    private static boolean usuarioCorrecto(String datos, String usuario) {
        return datos != null && datos.startsWith(usuario + ":") && datos.length() > usuario.length() + 1;
    }

    private static boolean esDestinoAtlas(URI uri) {
        return "mongodb+srv".equals(uri.getScheme())
                && uri.getHost() != null && uri.getHost().toLowerCase(Locale.ROOT).endsWith(".mongodb.net")
                && uri.getPort() == -1 && !uri.getRawAuthority().endsWith(":")
                && uri.getFragment() == null
                && (uri.getPath().isEmpty() && uri.getRawQuery() == null
                    || "/".equals(uri.getPath()) || "/wellmart".equals(uri.getPath()));
    }

    private static boolean opcionesSeguras(String consulta) {
        if (consulta == null) {
            return true;
        }
        for (String opcion : consulta.split("[&;]")) {
            String[] partes = opcion.split("=", 2);
            if (partes.length != 2) {
                return false;
            }
            String nombre = URLDecoder.decode(partes[0], StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            String valor = URLDecoder.decode(partes[1], StandardCharsets.UTF_8);
            boolean segura = switch (nombre) {
                case "tls", "ssl" -> "true".equalsIgnoreCase(valor);
                case "directconnection", "tlsinsecure", "tlsallowinvalidhostnames",
                     "tlsallowinvalidcertificates", "sslinvalidhostnameallowed" -> "false".equalsIgnoreCase(valor);
                default -> true;
            };
            if (!segura) {
                return false;
            }
        }
        return true;
    }

    private static IllegalStateException errorConfiguracion(String variable) {
        return new IllegalStateException("Revisa " + variable + ". El perfil atlas requiere una URI mongodb+srv "
                + "de un subdominio de mongodb.net con TLS, sin conexión directa y con base wellmart u omitida.");
    }
}

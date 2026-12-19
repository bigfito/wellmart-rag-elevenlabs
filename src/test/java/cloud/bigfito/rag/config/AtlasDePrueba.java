package cloud.bigfito.rag.config;

import java.util.UUID;

/** Datos efímeros para validar la configuración sin resolver DNS ni abrir conexiones. */
final class AtlasDePrueba {

    private AtlasDePrueba() {
    }

    static String clave() {
        return "marcador-privado-" + UUID.randomUUID();
    }

    static String uri(String usuario, String clave) {
        return "mongodb+srv://%s@ejemplo.mongodb.net/wellmart".formatted(usuario + ":" + clave);
    }
}

package cloud.bigfito.rag.service.voz;

import java.time.Instant;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/** Contexto interno fijado por el servidor al autorizar una llamada de voz. */
public record SesionVozActiva(String sessionToken, String operador, @Nullable Long clienteId,
                             @Nullable String conversacionId, Locale locale, Instant expiracion) {
    @Override
    public String toString() {
        return "SesionVozActiva[sessionToken=***, locale=" + locale + ", expiracion=" + expiracion + "]";
    }
}

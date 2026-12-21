package cloud.bigfito.rag.service.voz;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/** Idiomas admitidos por el canal de voz. El español es el idioma de reserva. */
public final class IdiomaVoz {
    private static final Locale ES = Locale.forLanguageTag("es");

    private IdiomaVoz() {}

    public static Locale normalizar(@Nullable String raw) {
        return raw != null && raw.strip().matches("(?i)en([-_][a-z]{2})?") ? Locale.ENGLISH : ES;
    }
}

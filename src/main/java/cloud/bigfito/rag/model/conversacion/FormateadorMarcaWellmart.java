package cloud.bigfito.rag.model.conversacion;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Formatea fechas, horas y valores ausentes conforme a {@code branding/BRANDING.md}, sección 14.
 */
public final class FormateadorMarcaWellmart {

    private static final String[] MESES = {
            "ene", "feb", "mar", "abr", "may", "jun",
            "jul", "ago", "sep", "oct", "nov", "dic"
    };

    private static final DateTimeFormatter FECHA_EN = DateTimeFormatter.ofPattern("MMM d, uuuu", Locale.ENGLISH);

    /** Abreviatura de la zona en el instante concreto, por ejemplo CST o CDT. */
    private static final DateTimeFormatter ABREVIATURA_ZONA =
            DateTimeFormatter.ofPattern("z", Locale.US);

    private FormateadorMarcaWellmart() {
    }

    /**
     * Convierte un instante UTC a la zona indicada. La etiqueta sale de esa zona y de
     * ese instante. En {@code America/Mexico_City}, con el desfase vigente, sigue siendo
     * {@code 10 dic 2026, 14:35:08 CST (UTC−06:00)}.
     */
    public static String formatearInstante(Instant instante, ZoneId zonaHoraria) {
        ZonedDateTime zdt = instante.atZone(zonaHoraria);
        return String.format(
                Locale.ROOT,
                "%s, %02d:%02d:%02d %s",
                formatearFecha(zdt.toLocalDate()),
                zdt.getHour(),
                zdt.getMinute(),
                zdt.getSecond(),
                etiquetaZona(zdt)
        );
    }

    /**
     * Etiqueta {@code CST (UTC−06:00)} calculada para el instante ya convertido.
     * El signo menos es U+2212, como en la guía de marca.
     */
    static String etiquetaZona(ZonedDateTime convertido) {
        int segundos = convertido.getOffset().getTotalSeconds();
        int absoluto = Math.abs(segundos);
        char signo = segundos < 0 ? '\u2212' : '+';
        return String.format(
                Locale.ROOT,
                "%s (UTC%s%02d:%02d)",
                ABREVIATURA_ZONA.format(convertido),
                signo,
                absoluto / 3600,
                (absoluto % 3600) / 60
        );
    }

    /** Sobrecarga para los instantes transaccionales de PostgreSQL. */
    public static String formatearInstante(OffsetDateTime instante, ZoneId zonaHoraria) {
        return instante == null ? Mensajes.texto("campo.sinRegistro") : formatearInstante(instante.toInstant(), zonaHoraria);
    }

    /** Fecha de negocio sin conversión de zona y con día sin cero inicial. */
    public static String formatearFecha(LocalDate fecha) {
        if (fecha == null) {
            return Mensajes.texto("campo.sinRegistro");
        }
        if (Locale.ENGLISH.equals(Mensajes.idioma())) {
            return FECHA_EN.format(fecha);
        }
        return fecha.getDayOfMonth() + " " + MESES[fecha.getMonthValue() - 1] + " " + fecha.getYear();
    }

    /**
     * Formatea una fecha {@code AAAA-MM-DD} sin conversión de zona horaria, por ejemplo
     * {@code 10 dic 2026 (2026-12-10)}. Si está ausente, devuelve {@code No registrado}.
     */
    public static String formatearFechaIso(String fechaIso) {
        if (fechaIso == null || fechaIso.isBlank()) {
            return Mensajes.texto("campo.sinRegistro");
        }
        String limpia = fechaIso.trim();
        try {
            LocalDate fecha = LocalDate.parse(limpia);
            return formatearFecha(fecha) + " (" + limpia + ")";
        } catch (DateTimeParseException ex) {
            return limpia;
        }
    }

    public static String valorONoRegistrado(Object valor) {
        if (valor == null) {
            return Mensajes.texto("campo.sinRegistro");
        }
        String texto = String.valueOf(valor).trim();
        return texto.isEmpty() ? Mensajes.texto("campo.sinRegistro") : texto;
    }
}

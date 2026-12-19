package cloud.bigfito.rag;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import cloud.bigfito.rag.service.memoriacliente.FiltroPrivacidadMemoria;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mide el filtro de privacidad contra las oraciones de las FAQ y políticas vigentes (RF-04).
 * Solo lee MongoDB. No modifica documentos ni hace excepciones por identificador.
 */
@SpringBootTest
@TestPropertySource(properties = "spring.ai.anthropic.api-key=clave-simulada-integracion")
class FiltroPrivacidadCorpusIT {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final int LARGO_MINIMO = 30;
    private static final int LARGO_MAXIMO = 400;
    private static final double META = 0.03d;
    private static final Pattern CORTE_ORACION = Pattern.compile("(?<=[.!])\\s+|\\R+");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void elCorpusVigenteNoSuperaElTresPorCientoNiRechazaContactoDireccionOPago() {
        List<String> oraciones = oracionesVigentes(LocalDate.now(ZONA));
        Map<String, List<String>> porMotivo = new LinkedHashMap<>();
        for (String oracion : oraciones) {
            FiltroPrivacidadMemoria.motivoDeRechazo(oracion, List.of()).ifPresent(motivo ->
                    porMotivo.computeIfAbsent(motivo, clave -> new ArrayList<>()).add(oracion));
        }

        int rechazadas = porMotivo.values().stream().mapToInt(List::size).sum();
        String informe = informe(oraciones.size(), rechazadas, porMotivo);
        assertThat(rechazadas)
                .as(informe)
                .isLessThanOrEqualTo((int) Math.floor(oraciones.size() * META));
        assertThat(porMotivo.keySet())
                .as(informe)
                .noneMatch(FiltroPrivacidadCorpusIT::esContactoDireccionOPago);
    }

    private static boolean esContactoDireccionOPago(String motivo) {
        String normalizado = motivo.toLowerCase(Locale.ROOT);
        return normalizado.contains("correo")
                || normalizado.contains("dirección")
                || normalizado.contains("direccion")
                || normalizado.contains("teléfono")
                || normalizado.contains("telefono")
                || normalizado.contains("tarjeta")
                || normalizado.contains("pago");
    }

    private static String informe(int total, int rechazadas, Map<String, List<String>> porMotivo) {
        StringBuilder texto = new StringBuilder();
        texto.append("Oraciones ").append(total)
                .append(", rechazadas ").append(rechazadas)
                .append(String.format(Locale.ROOT, " (%.2f%%).%n", total == 0 ? 0d : 100d * rechazadas / total));
        for (Map.Entry<String, List<String>> entrada : porMotivo.entrySet()) {
            texto.append(entrada.getValue().size()).append(" por ").append(entrada.getKey()).append('\n');
            for (String oracion : entrada.getValue()) {
                texto.append("  - ").append(oracion).append('\n');
            }
        }
        return texto.toString();
    }

    private List<String> oracionesVigentes(LocalDate hoy) {
        List<String> oraciones = new ArrayList<>();
        for (Document doc : mongoTemplate.getCollection("faq").find()) {
            if (!"activo".equals(metadata(doc).getString("status"))) {
                continue;
            }
            agregar(oraciones, cuerpoFaq(doc.getString("content")));
        }
        for (Document doc : mongoTemplate.getCollection("policy").find()) {
            Document meta = metadata(doc);
            if (!"active".equals(meta.getString("status")) || !fechasVigentes(meta, hoy)) {
                continue;
            }
            agregar(oraciones, cuerpoPolitica(doc.getString("content")));
        }
        return oraciones;
    }

    private static void agregar(List<String> destino, String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) {
            return;
        }
        for (String trozo : CORTE_ORACION.split(cuerpo)) {
            String oracion = trozo.trim();
            if (oracion.length() < LARGO_MINIMO || oracion.length() > LARGO_MAXIMO) {
                continue;
            }
            if (oracion.indexOf('?') >= 0 || oracion.indexOf('¿') >= 0) {
                continue;
            }
            destino.add(oracion);
        }
    }

    /** La primera línea de la FAQ es la pregunta y las siguientes, hasta la respuesta, también. */
    private static String cuerpoFaq(String content) {
        if (content == null) {
            return "";
        }
        StringBuilder cuerpo = new StringBuilder();
        for (String linea : content.split("\\R")) {
            String limpia = linea.trim();
            if (limpia.isEmpty() || limpia.indexOf('?') >= 0 || limpia.indexOf('¿') >= 0) {
                continue;
            }
            cuerpo.append(limpia).append(' ');
        }
        return cuerpo.toString();
    }

    /** El nombre de la política y el título de la sección ocupan las dos primeras líneas. */
    private static String cuerpoPolitica(String content) {
        if (content == null) {
            return "";
        }
        int primero = content.indexOf('\n');
        if (primero < 0) {
            return "";
        }
        int segundo = content.indexOf('\n', primero + 1);
        if (segundo < 0) {
            return "";
        }
        return content.substring(segundo + 1);
    }

    private static Document metadata(Document doc) {
        Document meta = doc.get("metadata", Document.class);
        return meta != null ? meta : new Document();
    }

    private static boolean fechasVigentes(Document meta, LocalDate hoy) {
        return fechaPermite(meta.getString("effective_date"), hoy, true)
                && fechaPermite(meta.getString("expiration_date"), hoy, false);
    }

    private static boolean fechaPermite(String valor, LocalDate hoy, boolean esInicio) {
        if (valor == null || valor.isBlank()) {
            return true;
        }
        try {
            LocalDate fecha = LocalDate.parse(valor.trim());
            return esInicio ? !hoy.isBefore(fecha) : !hoy.isAfter(fecha);
        } catch (DateTimeParseException ex) {
            return false;
        }
    }
}

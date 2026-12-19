package cloud.bigfito.rag.model.conversacion;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.conversacion.rastro.OfuscadorRastro;
import org.jspecify.annotations.Nullable;

/**
 * Aviso de escalamiento de un turno (RF-21): motivo, canal verificado y resumen en texto plano
 * para que el operador lo copie y lo envíe al equipo. No se guarda en {@code ui_turn}: se
 * reconstruye desde {@code metadata.escalation} y los datos del turno.
 */
public record VistaAvisoEscalamiento(String motivo, @Nullable String canal, String resumen) {

    private static final Pattern FOLIO = Pattern.compile("WM-\\d+(?:-\\d+)*");
    private static final String PREFIJO_PEDIDO = "pedido:";

    public static VistaAvisoEscalamiento desde(VistaTurno turno, String motivo, @Nullable String canal) {
        String destino = canal == null || canal.isBlank() ? null : canal.trim();
        List<String> lineas = new ArrayList<>();
        agregarLinea(lineas, "Consulta", OfuscadorRastro.sinContacto(turno.consulta()));
        agregarLinea(lineas, "Pedido relacionado", String.join(", ", folios(turno)));
        agregarLinea(lineas, "Datos comprobados", datosComprobados(turno));
        agregarLinea(lineas, "Motivo", motivo);
        agregarLinea(lineas, "Destino", destino);
        agregarLinea(lineas, "Fuentes", etiquetas(turno.citas()));
        agregarLinea(lineas, "Datos que faltan", turno.mensaje());
        return new VistaAvisoEscalamiento(motivo, destino, String.join("\n", lineas));
    }

    private static void agregarLinea(List<String> lineas, String rotulo, @Nullable String valor) {
        if (valor == null || valor.isBlank()) {
            return;
        }
        lineas.add(rotulo + ": " + valor.trim().replaceAll("\\s+", " "));
    }

    private static List<VistaFrase> todasLasFrases(VistaTurno turno) {
        List<VistaFrase> todas = new ArrayList<>();
        for (List<VistaFrase> grupo : List.of(turno.respuestaDirecta(), turno.detalles(), turno.condiciones())) {
            if (grupo != null) {
                todas.addAll(grupo);
            }
        }
        return todas;
    }

    /** Folios completos de las frases de pedido o, si no hay, los que aparezcan en la consulta. */
    private static List<String> folios(VistaTurno turno) {
        Set<String> folios = new LinkedHashSet<>();
        for (VistaFrase frase : todasLasFrases(turno)) {
            // En las frases de dato la referencia pedido:... vive en etiquetaCita, no en citaTextual.
            String referencia = frase.etiquetaCita();
            if (frase.esDato() && referencia != null && referencia.startsWith(PREFIJO_PEDIDO)) {
                String folio = referencia.substring(PREFIJO_PEDIDO.length()).trim();
                if (!folio.isEmpty()) {
                    folios.add(folio);
                }
            }
        }
        if (folios.isEmpty() && turno.consulta() != null) {
            Matcher matcher = FOLIO.matcher(turno.consulta());
            while (matcher.find()) {
                folios.add(matcher.group());
            }
        }
        return List.copyOf(folios);
    }

    /** Solo las frases de la respuesta directa; si no hay, las dos primeras de detalles. */
    private static String datosComprobados(VistaTurno turno) {
        List<VistaFrase> directas = turno.respuestaDirecta() == null ? List.of() : turno.respuestaDirecta();
        List<VistaFrase> detalles = turno.detalles() == null ? List.of() : turno.detalles();
        List<VistaFrase> frases = !directas.isEmpty() ? directas : detalles.stream().limit(2).toList();
        StringBuilder sb = new StringBuilder();
        for (VistaFrase frase : frases) {
            if (frase.texto() != null && !frase.texto().isBlank()) {
                if (!sb.isEmpty()) {
                    sb.append(' ');
                }
                sb.append(frase.texto().trim());
            }
        }
        return sb.toString();
    }

    private static String etiquetas(@Nullable List<VistaFuente> citas) {
        if (citas == null || citas.isEmpty()) {
            return "";
        }
        Set<String> etiquetas = new LinkedHashSet<>();
        for (VistaFuente cita : citas) {
            if (cita.etiquetaCita() != null && !cita.etiquetaCita().isBlank()) {
                etiquetas.add(cita.etiquetaCita().trim());
            }
        }
        return String.join("; ", etiquetas);
    }
}
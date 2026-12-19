package cloud.bigfito.rag.model.conversacion;

import java.util.Locale;

import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;

/**
 * Proyección de presentación de un {@link ResultadoFuente} para las plantillas Thymeleaf.
 */
public record VistaFuente(
        int posicion,
        String id,
        String claveDom,
        String etiquetaCita,
        String titulo,
        String subtituloSeccion,
        String fragmento,
        String condiciones,
        String tipoLegible,
        String categoria,
        String version,
        String mercado,
        String idioma,
        String ultimaVerificacion,
        String vigenciaTexto,
        String resumenPuntaje,
        String detalleOrigenHibrido
) {

    public static VistaFuente desde(ResultadoFuente f, TipoBusqueda modalidad) {
        String subtitulo = null;
        if (f.coleccion() == ColeccionConocimiento.POLICY && f.numeroSeccion() != null) {
            subtitulo = "Sección " + f.numeroSeccion()
                    + (f.tituloSeccion() != null && !f.tituloSeccion().isBlank() ? ": " + f.tituloSeccion() : "");
        }

        String tipoLegible = switch (f.tipoDocumento() == null ? "" : f.tipoDocumento()) {
            case "faq" -> "Pregunta frecuente";
            case "policy" -> "Política oficial (nivel 1)";
            case "terms" -> "Términos y condiciones (nivel 2)";
            case "promotion" -> "Promoción (nivel 3)";
            case "operational" -> "Procedimiento operativo (nivel 4)";
            default -> FormateadorMarcaWellmart.valorONoRegistrado(f.tipoDocumento());
        };

        String vigencia = construirTextoVigencia(f);
        String puntaje = switch (modalidad) {
            case TEXTO -> String.format(Locale.ROOT, "Puntaje de texto: %.4f", f.puntaje());
            case SEMANTICA -> String.format(Locale.ROOT, "Similitud semántica: %.4f", f.puntaje());
            case HIBRIDA -> String.format(Locale.ROOT, "Puntaje combinado RRF: %.4f", f.puntaje());
        };

        String origenTexto = null;
        OrigenHibrido origen = f.origen();
        if (modalidad == TipoBusqueda.HIBRIDA && origen != null) {
            String posTxt = origen.posicionTexto() > 0
                    ? "posición " + origen.posicionTexto()
                    : "sin coincidencia";
            String posSem = origen.posicionSemantica() > 0
                    ? "posición " + origen.posicionSemantica()
                    : "sin coincidencia";
            origenTexto = "Texto: " + posTxt + " · Semántica: " + posSem;
        }

        return new VistaFuente(
                f.posicion(),
                f.id(),
                f.claveDom(),
                f.etiquetaCita(),
                f.titulo(),
                subtitulo,
                f.fragmento(),
                f.condiciones(),
                tipoLegible,
                FormateadorMarcaWellmart.valorONoRegistrado(f.categoria()),
                FormateadorMarcaWellmart.valorONoRegistrado(f.version()),
                FormateadorMarcaWellmart.valorONoRegistrado(f.mercado()),
                FormateadorMarcaWellmart.valorONoRegistrado(f.idioma()),
                FormateadorMarcaWellmart.formatearFechaIso(f.ultimaVerificacion()),
                vigencia,
                puntaje,
                origenTexto
        );
    }

    private static String construirTextoVigencia(ResultadoFuente f) {
        if (f.vigenteDesde() == null && f.vigenteHasta() == null) {
            return "Vigente";
        }
        if (f.vigenteDesde() != null && f.vigenteHasta() != null) {
            return "Vigente (" + f.vigenteDesde() + " a " + f.vigenteHasta() + ")";
        }
        if (f.vigenteDesde() != null) {
            return "Vigente desde " + f.vigenteDesde();
        }
        return "Vigente hasta " + f.vigenteHasta();
    }
}

package cloud.bigfito.rag.model.conversacion;

import java.util.Locale;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.Mensajes;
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

    public String etiquetaVisible() {
        return citaVisible(etiquetaCita);
    }

    public static String citaVisible(String etiqueta) {
        if (etiqueta == null) {
            return null;
        }
        String[] partes = etiqueta.split(", (?:sección|section) ", 2);
        return partes.length == 2 ? Mensajes.texto("fuente.cita", partes[0], partes[1]) : etiqueta;
    }

    /** Solo se reformatean metadatos de interfaz. Los pasajes y títulos se conservan literalmente. */
    public VistaFuente paraInterfaz() {
        String seccion = subtituloSeccion;
        if (seccion != null) {
            var partes = SECCION.matcher(seccion);
            if (partes.matches()) {
                seccion = Mensajes.texto("politica.seccion", partes.group(1)) + (partes.group(2) == null ? "" : partes.group(2));
            }
        }
        String verificada = ultimaVerificacion;
        if (verificada != null) {
            var fecha = FECHA.matcher(verificada);
            verificada = fecha.matches() ? FormateadorMarcaWellmart.formatearFechaIso(fecha.group(1))
                    : Mensajes.etiqueta(verificada, "campo.sinRegistro");
        }
        return new VistaFuente(posicion, id, claveDom, etiquetaVisible(), titulo, seccion, fragmento, condiciones,
                Mensajes.etiqueta(tipoLegible, "fuente.faq", "fuente.policy", "fuente.terms", "fuente.promotion",
                        "fuente.operational", "campo.sinRegistro"),
                Mensajes.etiqueta(categoria, "campo.sinRegistro"), Mensajes.etiqueta(version, "campo.sinRegistro"),
                Mensajes.etiqueta(mercado, "campo.sinRegistro"), Mensajes.etiqueta(idioma, "campo.sinRegistro"),
                verificada, vigenciaVisible(), puntajeVisible(), origenVisible());
    }

    // Los registros compactos de ui_turn contienen textos ya formateados, sin campos adicionales.
    private static final Pattern SECCION = Pattern.compile("(?:Sección|Section) (\\d+)(: .*)?");
    private static final Pattern FECHA = Pattern.compile(".* \\((\\d{4}-\\d{2}-\\d{2})\\)");
    private static final Pattern RANGO = Pattern.compile("(?:Vigente|Current) \\((\\S+) (?:a|to) (\\S+)\\)");
    private static final Pattern POSICIONES = Pattern.compile("(?:Texto|Text): (.+) · (?:Semántica|Semantic): (.+)");

    private String vigenciaVisible() {
        if (vigenciaTexto == null) {
            return null;
        }
        var rango = RANGO.matcher(vigenciaTexto);
        if (rango.matches()) {
            return Mensajes.texto("vigencia.rango", rango.group(1), rango.group(2));
        }
        for (String clave : new String[]{"vigencia.desde", "vigencia.hasta"}) {
            String prefijo = patronAnterior(clave).replace("{0}", "");
            if (vigenciaTexto.startsWith(prefijo)) {
                return Mensajes.texto(clave, vigenciaTexto.substring(prefijo.length()));
            }
        }
        return Mensajes.etiqueta(vigenciaTexto, "vigencia.activo", "campo.sinRegistro");
    }

    private String puntajeVisible() {
        if (resumenPuntaje == null) {
            return null;
        }
        for (String clave : new String[]{"fuente.texto", "fuente.semantica", "fuente.rrf"}) {
            String prefijo = patronAnterior(clave).replace("%.4f", "");
            if (resumenPuntaje.startsWith(prefijo)) {
                return Mensajes.texto(clave).replace("%.4f", resumenPuntaje.substring(prefijo.length()));
            }
        }
        return resumenPuntaje;
    }

    private static String patronAnterior(String clave) {
        Locale anterior = Locale.ENGLISH.equals(Mensajes.idioma()) ? Locale.forLanguageTag("es") : Locale.ENGLISH;
        return Mensajes.fuente().getMessage(clave, null, anterior);
    }

    private String origenVisible() {
        if (detalleOrigenHibrido == null) {
            return null;
        }
        var posiciones = POSICIONES.matcher(detalleOrigenHibrido);
        return posiciones.matches() ? Mensajes.texto("fuente.combinada",
                posicionVisible(posiciones.group(1)), posicionVisible(posiciones.group(2))) : detalleOrigenHibrido;
    }

    private static String posicionVisible(String valor) {
        if (valor.startsWith("posición ") || valor.startsWith("rank ")) {
            return Mensajes.texto("fuente.posicion", valor.substring(valor.indexOf(' ') + 1));
        }
        return Mensajes.etiqueta(valor, "fuente.sinCoincidencia");
    }

    public static VistaFuente desde(ResultadoFuente f, TipoBusqueda modalidad) {
        String subtitulo = null;
        if (f.coleccion() == ColeccionConocimiento.POLICY && f.numeroSeccion() != null) {
            subtitulo = Mensajes.texto("politica.seccion", f.numeroSeccion())
                    + (f.tituloSeccion() != null && !f.tituloSeccion().isBlank() ? ": " + f.tituloSeccion() : "");
        }

        String tipoLegible = switch (f.tipoDocumento() == null ? "" : f.tipoDocumento()) {
            case "faq" -> Mensajes.texto("fuente.faq");
            case "policy" -> Mensajes.texto("fuente.policy");
            case "terms" -> Mensajes.texto("fuente.terms");
            case "promotion" -> Mensajes.texto("fuente.promotion");
            case "operational" -> Mensajes.texto("fuente.operational");
            default -> FormateadorMarcaWellmart.valorONoRegistrado(f.tipoDocumento());
        };

        String vigencia = construirTextoVigencia(f);
        String puntaje = switch (modalidad) {
            case TEXTO -> String.format(Locale.ROOT, Mensajes.texto("fuente.texto"), f.puntaje());
            case SEMANTICA -> String.format(Locale.ROOT, Mensajes.texto("fuente.semantica"), f.puntaje());
            case HIBRIDA -> String.format(Locale.ROOT, Mensajes.texto("fuente.rrf"), f.puntaje());
        };

        String origenTexto = null;
        OrigenHibrido origen = f.origen();
        if (modalidad == TipoBusqueda.HIBRIDA && origen != null) {
            String posTxt = origen.posicionTexto() > 0
                    ? Mensajes.texto("fuente.posicion", origen.posicionTexto())
                    : Mensajes.texto("fuente.sinCoincidencia");
            String posSem = origen.posicionSemantica() > 0
                    ? Mensajes.texto("fuente.posicion", origen.posicionSemantica())
                    : Mensajes.texto("fuente.sinCoincidencia");
            origenTexto = Mensajes.texto("fuente.combinada", posTxt, posSem);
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
            return Mensajes.texto("vigencia.activo");
        }
        if (f.vigenteDesde() != null && f.vigenteHasta() != null) {
            return Mensajes.texto("vigencia.rango", f.vigenteDesde(), f.vigenteHasta());
        }
        if (f.vigenteDesde() != null) {
            return Mensajes.texto("vigencia.desde", f.vigenteDesde());
        }
        return Mensajes.texto("vigencia.hasta", f.vigenteHasta());
    }
}

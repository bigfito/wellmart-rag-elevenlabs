package cloud.bigfito.rag.model.catalogo;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.Mensajes;
import org.springframework.web.util.UriUtils;

/** Convierte {@code source_refs} en enlaces de sección o en texto suelto si es un SKU. */
public final class ReferenciasFaq {

    private static final Pattern POLITICA = Pattern.compile("^(POL-[A-Z]{3,4}-[0-9]{3})(?:#([0-9]+))?$");
    private static final Pattern SKU = Pattern.compile("^WM-[A-Z]{2}-[0-9]{4}$");

    private ReferenciasFaq() {
    }

    public static List<ReferenciaFuente> interpretar(List<String> refs, String producto) {
        if (refs == null || refs.isEmpty()) {
            return List.of();
        }
        List<ReferenciaFuente> salida = new ArrayList<>();
        for (String ref : refs) {
            if (ref == null || ref.isBlank()) {
                continue;
            }
            String limpio = ref.trim();
            Matcher politica = POLITICA.matcher(limpio);
            if (politica.matches()) {
                String id = politica.group(1);
                String seccion = politica.group(2);
                String ancla = seccion == null ? null : "#seccion-" + seccion;
                String visible = seccion == null ? id : Mensajes.texto("fuente.cita", id, seccion);
                String ruta = "/politicas/" + UriUtils.encodePathSegment(id, StandardCharsets.UTF_8);
                salida.add(new ReferenciaFuente(visible, null, id, ancla, ancla == null ? ruta : ruta + ancla));
                continue;
            }
            if (SKU.matcher(limpio).matches()) {
                String ficha = Mensajes.texto("faq.ficha");
                if (producto != null && !producto.isBlank()) {
                    ficha = ficha + " " + producto.trim();
                }
                salida.add(new ReferenciaFuente(limpio, ficha, null, null, null));
                continue;
            }
            salida.add(new ReferenciaFuente(limpio, null, null, null, null));
        }
        return List.copyOf(salida);
    }

    public static String href(ReferenciaFuente fuente) {
        return fuente == null ? null : fuente.href();
    }
}

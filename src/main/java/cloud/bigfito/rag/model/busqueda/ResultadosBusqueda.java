package cloud.bigfito.rag.model.busqueda;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Par de listas independientes ({@code faq} y {@code policy}) devueltas por una búsqueda (RF-23).
 */
public record ResultadosBusqueda(
        String consulta,
        TipoBusqueda tipo,
        List<ResultadoFuente> faqs,
        List<ResultadoFuente> politicas
) {

    public ResultadosBusqueda {
        faqs = faqs == null ? List.of() : List.copyOf(faqs);
        politicas = politicas == null ? List.copyOf(List.of()) : List.copyOf(politicas);
    }

    public boolean estaVacio() {
        return faqs.isEmpty() && politicas.isEmpty();
    }

    /** Mapa indexado por {@code _id} exacto ({@code FAQ-DEVO-009}, {@code POL-DEVO-002#5}). */
    public Map<String, ResultadoFuente> indicePorId() {
        Map<String, ResultadoFuente> mapa = new LinkedHashMap<>();
        for (ResultadoFuente p : politicas) {
            mapa.put(p.id(), p);
        }
        for (ResultadoFuente f : faqs) {
            mapa.put(f.id(), f);
        }
        return mapa;
    }

    public Optional<ResultadoFuente> buscarPorId(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String clave = id.trim();
        for (ResultadoFuente p : politicas) {
            if (p.id().equals(clave)) {
                return Optional.of(p);
            }
        }
        for (ResultadoFuente f : faqs) {
            if (f.id().equals(clave)) {
                return Optional.of(f);
            }
        }
        return Optional.empty();
    }
}

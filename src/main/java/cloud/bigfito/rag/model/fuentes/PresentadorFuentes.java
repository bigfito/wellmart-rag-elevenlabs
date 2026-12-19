package cloud.bigfito.rag.model.fuentes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;

/**
 * Ordena y pagina cada lista por su cuenta, sin mezclar FAQs y políticas (RF-31).
 */
public final class PresentadorFuentes {

    public static final int TAMANO_PAGINA = 10;
    public static final int MAXIMO_RESULTADOS = 50;

    private PresentadorFuentes() {
    }

    public static ListadoFuentes presentar(
            List<ResultadoFuente> faqs,
            List<ResultadoFuente> politicas,
            TipoBusqueda tipo,
            CriterioOrden ordenFaqs,
            CriterioOrden ordenPoliticas,
            int paginaFaqs,
            int paginaPoliticas
    ) {
        TipoBusqueda modalidad = tipo != null ? tipo : TipoBusqueda.porOmision();
        return new ListadoFuentes(
                paginar(faqs, modalidad, ordenFaqs, paginaFaqs),
                paginar(politicas, modalidad, ordenPoliticas, paginaPoliticas)
        );
    }

    static List<ResultadoFuente> ordenar(List<ResultadoFuente> lista, TipoBusqueda tipo, CriterioOrden orden) {
        List<ResultadoFuente> copia = new ArrayList<>(lista == null ? List.of() : lista);
        CriterioOrden criterio = orden != null ? orden : CriterioOrden.RELEVANCIA;
        copia.sort(comparador(tipo, criterio));
        if (copia.size() > MAXIMO_RESULTADOS) {
            return List.copyOf(copia.subList(0, MAXIMO_RESULTADOS));
        }
        return List.copyOf(copia);
    }

    private static PaginaFuentes paginar(
            List<ResultadoFuente> lista,
            TipoBusqueda tipo,
            CriterioOrden orden,
            int paginaSolicitada
    ) {
        List<ResultadoFuente> ordenada = ordenar(lista, tipo, orden);
        int total = ordenada.size();
        int totalPaginas = total == 0 ? 0 : (int) Math.ceil(total / (double) TAMANO_PAGINA);
        int pagina = totalPaginas == 0 ? 1 : Math.min(Math.max(paginaSolicitada, 1), totalPaginas);
        int desde = total == 0 ? 0 : (pagina - 1) * TAMANO_PAGINA;
        int hasta = Math.min(desde + TAMANO_PAGINA, total);
        List<ResultadoVisible> visibles = ordenada.subList(desde, hasta).stream()
                .map(ResultadoVisible::desde)
                .toList();
        return new PaginaFuentes(visibles, pagina, TAMANO_PAGINA, total, totalPaginas);
    }

    private static Comparator<ResultadoFuente> comparador(TipoBusqueda tipo, CriterioOrden orden) {
        return switch (orden) {
            case IDENTIFICADOR_ASC -> Comparator.comparing(ResultadoFuente::id, Comparator.nullsLast(String::compareTo));
            case IDENTIFICADOR_DESC -> Comparator.comparing(ResultadoFuente::id, Comparator.nullsLast(String::compareTo)).reversed();
            case RELEVANCIA -> porRelevancia(tipo);
        };
    }

    /**
     * Texto y semántica: mayor puntaje primero.
     * Híbrida: menor posición en la fusión primero (la posición 1 es la más relevante).
     */
    private static Comparator<ResultadoFuente> porRelevancia(TipoBusqueda tipo) {
        Comparator<ResultadoFuente> desempate = Comparator.comparing(ResultadoFuente::id, Comparator.nullsLast(String::compareTo));
        if (tipo == TipoBusqueda.HIBRIDA) {
            return Comparator.comparingInt(ResultadoFuente::posicion).thenComparing(desempate);
        }
        return Comparator.comparingDouble(ResultadoFuente::puntaje).reversed()
                .thenComparingInt(ResultadoFuente::posicion)
                .thenComparing(desempate);
    }

    public record ListadoFuentes(PaginaFuentes faqs, PaginaFuentes politicas) {
    }
}

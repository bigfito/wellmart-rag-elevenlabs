package cloud.bigfito.rag.model.historial;

/**
 * Sanitiza el número de página del historial sin provocar 400 ni desbordar el cálculo del desfase.
 */
public final class PaginasHistorial {

    private PaginasHistorial() {
    }

    public static int desdeParametro(String pagina) {
        if (pagina == null || pagina.isBlank()) {
            return 1;
        }
        try {
            String texto = pagina.trim();
            long valor = Long.parseLong(texto);
            if (valor < 1L) {
                return 1;
            }
            if (valor > Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
            return (int) valor;
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    /**
     * Desfase seguro para {@code skip} en MongoDB: si el producto no cabe en {@code int}, usa la última página.
     */
    public static int desfaseSeguro(int pagina, int tamano, long total) {
        return (paginaEfectiva(pagina, tamano, total) - 1) * tamano;
    }

    public static int paginaEfectiva(int pagina, int tamano, long total) {
        int pedida = Math.max(1, pagina);
        if (total <= 0) {
            return 1;
        }
        int ultima = (int) ((total + tamano - 1) / tamano);
        return Math.min(pedida, ultima);
    }
}
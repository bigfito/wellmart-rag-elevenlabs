package cloud.bigfito.rag.model.catalogo;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;

/**
 * Parámetros de la URL del catálogo. Los valores ausentes o inválidos, también los no numéricos,
 * vuelven a la omisión: página 1, 25 filas, id ascendente y búsqueda híbrida.
 */
public record CriteriosCatalogo(
        String consulta,
        boolean consultaVacia,
        TipoBusqueda tipo,
        OrdenCatalogo orden,
        DireccionCatalogo direccion,
        int tamano,
        int pagina
) {

    public static final int TAMANO_OMISION = 25;
    private static final int PAGINA_MAXIMA = 10_000;

    public boolean buscando() {
        return consulta != null && !consulta.isEmpty();
    }

    /** Quita blancos y separadores Unicode de los extremos, como {@code String.trim} en el navegador. */
    public static String normalizarConsulta(String consulta) {
        if (consulta == null || consulta.isEmpty()) {
            return "";
        }
        int inicio = 0;
        int fin = consulta.length();
        while (inicio < fin && esBlanco(consulta.charAt(inicio))) {
            inicio++;
        }
        while (fin > inicio && esBlanco(consulta.charAt(fin - 1))) {
            fin--;
        }
        return consulta.substring(inicio, fin);
    }

    private static boolean esBlanco(char caracter) {
        return Character.isWhitespace(caracter)
                || Character.getType(caracter) == Character.SPACE_SEPARATOR
                || caracter == '\uFEFF';
    }

    public static CriteriosCatalogo interpretar(
            String consulta,
            String tipo,
            String orden,
            String direccion,
            String tamano,
            String pagina
    ) {
        String texto = normalizarConsulta(consulta);
        boolean vacia = consulta != null && texto.isEmpty();
        boolean buscando = !texto.isEmpty();
        return new CriteriosCatalogo(
                texto,
                vacia,
                tipo(tipo),
                OrdenCatalogo.interpretar(orden, buscando),
                DireccionCatalogo.interpretar(direccion),
                tamano(tamano),
                pagina(pagina)
        );
    }

    public CriteriosCatalogo conOrden(OrdenCatalogo nuevoOrden, DireccionCatalogo nuevaDireccion) {
        return new CriteriosCatalogo(consulta, consultaVacia, tipo, nuevoOrden, nuevaDireccion, tamano, 1);
    }

    public CriteriosCatalogo enPagina(int nuevaPagina) {
        return new CriteriosCatalogo(consulta, consultaVacia, tipo, orden, direccion, tamano, nuevaPagina);
    }

    public CriteriosCatalogo conTipo(TipoBusqueda nuevoTipo) {
        return new CriteriosCatalogo(consulta, consultaVacia, nuevoTipo, orden, direccion, tamano, 1);
    }

    private static TipoBusqueda tipo(String codigo) {
        try {
            return TipoBusqueda.desdeCodigo(codigo);
        } catch (IllegalArgumentException ex) {
            return TipoBusqueda.porOmision();
        }
    }

    private static int tamano(String valor) {
        if (valor == null) {
            return TAMANO_OMISION;
        }
        String limpio = valor.trim();
        if ("25".equals(limpio) || "50".equals(limpio) || "100".equals(limpio)) {
            return Integer.parseInt(limpio);
        }
        return TAMANO_OMISION;
    }

    private static int pagina(String valor) {
        if (valor == null || valor.isBlank()) {
            return 1;
        }
        try {
            int numero = Integer.parseInt(valor.trim());
            if (numero < 1) {
                return 1;
            }
            return Math.min(numero, PAGINA_MAXIMA);
        } catch (NumberFormatException ex) {
            return 1;
        }
    }
}

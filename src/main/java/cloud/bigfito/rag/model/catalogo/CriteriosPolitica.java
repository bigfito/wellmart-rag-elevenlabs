package cloud.bigfito.rag.model.catalogo;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;

public record CriteriosPolitica(
        String consulta,
        boolean consultaVacia,
        TipoBusqueda tipo,
        OrdenPolitica orden,
        DireccionCatalogo direccion,
        int tamano,
        int pagina
) {
    public boolean buscando() {
        return consulta != null && !consulta.isEmpty();
    }

    public static CriteriosPolitica interpretar(
            String consulta, String tipo, String orden, String direccion, String tamano, String pagina
    ) {
        String texto = CriteriosCatalogo.normalizarConsulta(consulta);
        boolean buscando = !texto.isEmpty();
        return new CriteriosPolitica(
                texto,
                consulta != null && texto.isEmpty(),
                tipoDe(tipo),
                OrdenPolitica.interpretar(orden, buscando),
                DireccionCatalogo.interpretar(direccion),
                tamanoDe(tamano),
                paginaDe(pagina)
        );
    }

    private static TipoBusqueda tipoDe(String codigo) {
        try {
            return TipoBusqueda.desdeCodigo(codigo);
        } catch (IllegalArgumentException ex) {
            return TipoBusqueda.porOmision();
        }
    }

    private static int tamanoDe(String valor) {
        if (valor != null) {
            String limpio = valor.trim();
            if ("25".equals(limpio) || "50".equals(limpio) || "100".equals(limpio)) {
                return Integer.parseInt(limpio);
            }
        }
        return 25;
    }

    private static int paginaDe(String valor) {
        if (valor == null || valor.isBlank()) {
            return 1;
        }
        try {
            int numero = Integer.parseInt(valor.trim());
            return numero < 1 ? 1 : Math.min(numero, 10_000);
        } catch (NumberFormatException ex) {
            return 1;
        }
    }
}

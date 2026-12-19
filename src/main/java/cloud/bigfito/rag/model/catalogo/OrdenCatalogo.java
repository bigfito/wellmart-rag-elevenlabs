package cloud.bigfito.rag.model.catalogo;

import java.util.Locale;

/** Columna de orden del catálogo. La relevancia solo aplica cuando hay una búsqueda. */
public enum OrdenCatalogo {

    ID("id"),
    TITULO("titulo"),
    CATEGORIA("categoria"),
    VERIFICACION("verificacion"),
    TAMANO("tamano"),
    ESTADO("estado"),
    RELEVANCIA("relevancia");

    private final String codigo;

    OrdenCatalogo(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    /** Un código ausente o desconocido vuelve al orden por omisión. La relevancia sin búsqueda vuelve al id. */
    public static OrdenCatalogo interpretar(String codigo, boolean buscando) {
        OrdenCatalogo omision = buscando ? RELEVANCIA : ID;
        if (codigo == null || codigo.isBlank()) {
            return omision;
        }
        String limpio = codigo.trim().toLowerCase(Locale.ROOT);
        for (OrdenCatalogo orden : values()) {
            if (orden.codigo.equals(limpio)) {
                return orden == RELEVANCIA && !buscando ? ID : orden;
            }
        }
        return omision;
    }
}

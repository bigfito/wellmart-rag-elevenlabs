package cloud.bigfito.rag.model.catalogo;

import java.util.Locale;

public enum OrdenPolitica {
    ID("id"), TITULO("titulo"), CATEGORIA("categoria"), TIPO("tipo"), VERSION("version"),
    DESDE("desde"), HASTA("hasta"), VERIFICACION("verificacion"), SECCIONES("secciones"),
    TAMANO("tamano"), ESTADO("estado"), RELEVANCIA("relevancia");

    private final String codigo;

    OrdenPolitica(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public static OrdenPolitica interpretar(String codigo, boolean buscando) {
        OrdenPolitica omision = buscando ? RELEVANCIA : ID;
        if (codigo == null || codigo.isBlank()) {
            return omision;
        }
        String limpio = codigo.trim().toLowerCase(Locale.ROOT);
        for (OrdenPolitica orden : values()) {
            if (orden.codigo.equals(limpio)) {
                return orden == RELEVANCIA && !buscando ? ID : orden;
            }
        }
        return omision;
    }
}

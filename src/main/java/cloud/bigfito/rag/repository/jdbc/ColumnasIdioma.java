package cloud.bigfito.rag.repository.jdbc;

import java.util.Locale;

import cloud.bigfito.rag.model.Mensajes;

/** Proyecciones SQL localizadas con fallback al texto español cuando falta una traducción. */
public final class ColumnasIdioma {

    private ColumnasIdioma() {
    }

    public static String nombre() {
        return localizada("nombre");
    }

    public static String linea() {
        return localizada("linea");
    }

    public static String tamano() {
        return localizada("tamano");
    }

    public static String categoria() {
        return localizada("categoria");
    }

    public static String pais() {
        return localizada("pais");
    }

    public static String envioPais() {
        return localizada("envio_pais");
    }

    public static String producto() {
        return localizada("producto");
    }

    private static String localizada(String columna) {
        if (Locale.ENGLISH.equals(Mensajes.idioma())) {
            return "COALESCE(NULLIF(" + columna + "_en, ''), " + columna + ") AS " + columna;
        }
        return columna;
    }
}

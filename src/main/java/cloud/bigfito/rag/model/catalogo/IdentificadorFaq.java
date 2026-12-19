package cloud.bigfito.rag.model.catalogo;

import java.util.regex.Pattern;

/** Identificador de FAQ alineado con el validador de la colección {@code faq}. */
public final class IdentificadorFaq {

    public static final Pattern PATRON = Pattern.compile("^FAQ-(PROD|COMP|DEVO|DESC|FIDE)-[0-9]{3}$");

    private IdentificadorFaq() {
    }

    public static boolean esValido(String id) {
        return id != null && PATRON.matcher(id).matches();
    }
}

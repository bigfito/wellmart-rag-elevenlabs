package cloud.bigfito.rag.model.catalogo;

import java.util.regex.Pattern;

public final class IdentificadorPolitica {
    public static final Pattern PATRON = Pattern.compile("^POL-[A-Z]{3,4}-[0-9]{3}$");

    private IdentificadorPolitica() {
    }

    public static boolean esValido(String id) {
        return id != null && PATRON.matcher(id).matches();
    }
}

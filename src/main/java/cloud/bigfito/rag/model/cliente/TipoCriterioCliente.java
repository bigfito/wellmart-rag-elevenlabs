package cloud.bigfito.rag.model.cliente;

import java.util.Locale;

import cloud.bigfito.rag.model.Mensajes;

/** Campo elegido explícitamente para identificar a un cliente. */
public enum TipoCriterioCliente {
    NOMBRE("nombre"),
    CORREO("correo"),
    NUMERO("numero"),
    TELEFONO("telefono"),
    FOLIO("folio");

    private final String campo;

    TipoCriterioCliente(String campo) {
        this.campo = campo;
    }

    public String campo() {
        return campo;
    }

    public static TipoCriterioCliente desde(String campo) {
        String normalizado = campo == null ? "" : campo.trim().toLowerCase(Locale.ROOT);
        for (TipoCriterioCliente tipo : values()) {
            if (tipo.campo.equals(normalizado)) {
                return tipo;
            }
        }
        throw new IllegalArgumentException(
                Mensajes.texto("validar.tipo"));
    }
}

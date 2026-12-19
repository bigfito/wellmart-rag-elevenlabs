package cloud.bigfito.rag.model.catalogo;

/** Fuente citada por una FAQ. {@code href} nulo significa que se muestra sin enlace, como un SKU. */
public record ReferenciaFuente(String principal, String secundario, String politicaId, String ancla, String href) {

    public boolean enlazada() {
        return href != null;
    }
}

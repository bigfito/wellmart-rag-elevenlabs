package cloud.bigfito.rag.model.pedido;

/** Texto, clase CSS e icono Tabler de un valor operativo. */
public record VistaEstado(String texto, String clase, String icono, boolean conocido) {

    public static VistaEstado de(String texto, String clase, String icono) {
        return new VistaEstado(texto, clase, icono, true);
    }

    public static VistaEstado desconocido(String valor) {
        String texto = valor == null || valor.isBlank() ? "No registrado" : valor;
        return new VistaEstado(texto, "state-badge state-neutral", "info-circle", false);
    }
}

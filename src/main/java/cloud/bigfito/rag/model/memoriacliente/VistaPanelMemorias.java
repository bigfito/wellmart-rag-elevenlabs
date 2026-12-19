package cloud.bigfito.rag.model.memoriacliente;

import java.util.List;

/**
 * Datos del fragmento «memorias-cliente»: las memorias vigentes del cliente, solo lectura (RF-04).
 *
 * @param estado   qué mostrar
 * @param memorias memorias vigentes; vacía salvo en {@link Estado#LISTA}
 */
public record VistaPanelMemorias(Estado estado, List<VistaMemoriaCliente> memorias) {

    public enum Estado {
        /** Consulta general: el panel no se muestra. */
        SIN_CLIENTE,
        /** El cliente no tiene memorias vigentes. */
        VACIO,
        LISTA,
        /** No se pudo leer {@code customer_memory}. */
        ERROR
    }

    public VistaPanelMemorias {
        memorias = memorias == null ? List.of() : List.copyOf(memorias);
    }

    public static VistaPanelMemorias sinCliente() {
        return new VistaPanelMemorias(Estado.SIN_CLIENTE, List.of());
    }

    public static VistaPanelMemorias fallido() {
        return new VistaPanelMemorias(Estado.ERROR, List.of());
    }

    public static VistaPanelMemorias de(List<VistaMemoriaCliente> memorias) {
        return new VistaPanelMemorias(memorias.isEmpty() ? Estado.VACIO : Estado.LISTA, memorias);
    }

    public boolean conCliente() {
        return estado != Estado.SIN_CLIENTE;
    }

    public boolean vacio() {
        return estado == Estado.VACIO;
    }

    public boolean esError() {
        return estado == Estado.ERROR;
    }

    public boolean conMemorias() {
        return estado == Estado.LISTA;
    }
}

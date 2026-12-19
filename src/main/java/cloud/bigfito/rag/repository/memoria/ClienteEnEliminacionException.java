package cloud.bigfito.rag.repository.memoria;

/**
 * La escritura se rechazó porque el cliente tiene una eliminación de RF-33 en curso
 * ({@link ExclusionBorradoCliente}). No se escribió nada; se puede repetir cuando termine la eliminación.
 */
public class ClienteEnEliminacionException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    private final long clienteId;

    public ClienteEnEliminacionException(long clienteId) {
        super("El cliente tiene una eliminación de datos en curso; la escritura se rechazó.");
        this.clienteId = clienteId;
    }

    public long clienteId() {
        return clienteId;
    }
}

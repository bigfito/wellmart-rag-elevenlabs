package cloud.bigfito.rag.model.cliente;

/**
 * PostgreSQL no pudo responder al revalidar un cliente. No significa que el cliente no exista.
 */
public class ExcepcionDatosCliente extends RuntimeException {

    public ExcepcionDatosCliente() {
        super("No se pudo consultar los datos del cliente");
    }
}

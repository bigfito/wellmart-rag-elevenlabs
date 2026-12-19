package cloud.bigfito.rag.model.cliente;

/** Datos de un cliente solo para la pantalla del operador. */
public record ClientePerfil(
        Long clienteId,
        String nombre,
        String apellido,
        String correo,
        String telefono,
        long pedidos
) {

    public String nombreCompleto() {
        return (nombre + " " + apellido).trim();
    }
}

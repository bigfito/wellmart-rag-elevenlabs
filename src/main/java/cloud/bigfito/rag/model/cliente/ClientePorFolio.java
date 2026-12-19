package cloud.bigfito.rag.model.cliente;

/** Resultado de buscar al titular de un pedido por folio, solo para la pantalla. */
public record ClientePorFolio(
        Long clienteId,
        String nombre,
        String apellido,
        String correo,
        String telefono,
        String numeroOrden
) {

    public String nombreCompleto() {
        return (nombre + " " + apellido).trim();
    }
}

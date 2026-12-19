package cloud.bigfito.rag.model.memoriacliente;

/**
 * Valida el número de cliente antes de cualquier consulta a {@code customer_memory}, igual que
 * {@code idClienteValido} de {@code 05-consultas-memoria.js} (RF-44 y auditoría MDB-06).
 */
public final class IdentificadorCliente {

    private IdentificadorCliente() {
    }

    /**
     * Devuelve el número de cliente si es un entero positivo.
     *
     * @throws ExcepcionMemoriaCliente con {@link ExcepcionMemoriaCliente.Codigo#CLIENTE_INVALIDO}
     *                                 si es vacío, cero o negativo
     */
    public static Long validar(Long clienteId) {
        if (clienteId == null) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.CLIENTE_INVALIDO,
                    "Se requiere un customer_id entero positivo y llegó vacío.");
        }
        if (clienteId < 1L) {
            throw new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.CLIENTE_INVALIDO,
                    "customer_id inválido: debe ser mayor que cero.");
        }
        return clienteId;
    }
}

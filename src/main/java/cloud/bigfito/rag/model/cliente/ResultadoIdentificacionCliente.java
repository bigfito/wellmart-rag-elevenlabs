package cloud.bigfito.rag.model.cliente;

import java.util.List;

/** Coincidencias y mensaje presentables tras buscar un cliente. */
public record ResultadoIdentificacionCliente(
        EstadoIdentificacionCliente estado,
        List<ClientePerfil> coincidencias,
        String mensaje
) {

    public ResultadoIdentificacionCliente {
        coincidencias = coincidencias == null ? List.of() : List.copyOf(coincidencias);
    }

    public static ResultadoIdentificacionCliente de(
            EstadoIdentificacionCliente estado,
            List<ClientePerfil> coincidencias,
            String mensaje
    ) {
        return new ResultadoIdentificacionCliente(estado, coincidencias, mensaje);
    }

    public ClientePerfil unico() {
        if (estado != EstadoIdentificacionCliente.UNICO || coincidencias.size() != 1) {
            throw new IllegalStateException("La identificación no tiene una única coincidencia.");
        }
        return coincidencias.getFirst();
    }

    public boolean esUnico() {
        return estado == EstadoIdentificacionCliente.UNICO;
    }

    public boolean esVarios() {
        return estado == EstadoIdentificacionCliente.VARIOS;
    }
}

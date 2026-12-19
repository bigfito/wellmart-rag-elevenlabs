package cloud.bigfito.rag.service.copiloto.herramientas;

import java.time.ZoneId;

/** Respuesta acotada de una herramienta, apta para el modelo y sin datos personales. */
public record ResultadoHerramienta(
        String estado,
        String referencia,
        Object datos,
        String mensaje
) {

    public static ResultadoHerramienta encontrado(String referencia, Object datos, ZoneId zonaHoraria) {
        return new ResultadoHerramienta(
                "ENCONTRADO", referencia, FormateadorDatosHerramienta.paraModelo(datos, zonaHoraria), null
        );
    }

    public static ResultadoHerramienta noEncontrado() {
        return new ResultadoHerramienta(
                "NO_ENCONTRADO", null, null, "No encontrado para el cliente o criterio indicado."
        );
    }

    public static ResultadoHerramienta sinCliente() {
        return new ResultadoHerramienta(
                "SIN_CLIENTE", null, null,
                "Primero identifica al cliente; una consulta general no permite consultar pedidos."
        );
    }

    public static ResultadoHerramienta error() {
        return new ResultadoHerramienta(
                "ERROR", null, null,
                "La consulta transaccional no está disponible; continúa solo con las fuentes documentales."
        );
    }

    public static ResultadoHerramienta limite(int maximo) {
        return new ResultadoHerramienta(
                "LIMITE", null, null,
                "Se alcanzó el máximo de " + maximo + " herramientas en este turno; usa la información ya disponible."
        );
    }
}

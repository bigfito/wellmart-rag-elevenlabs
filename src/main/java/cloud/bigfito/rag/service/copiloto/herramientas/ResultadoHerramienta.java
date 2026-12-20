package cloud.bigfito.rag.service.copiloto.herramientas;

import java.time.ZoneId;

import cloud.bigfito.rag.model.Mensajes;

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
                "NO_ENCONTRADO", null, null, Mensajes.texto("agente.noEncontrado")
        );
    }

    public static ResultadoHerramienta sinCliente() {
        return new ResultadoHerramienta(
                "SIN_CLIENTE", null, null,
                Mensajes.texto("agente.sinCliente")
        );
    }

    public static ResultadoHerramienta error() {
        return new ResultadoHerramienta(
                "ERROR", null, null,
                Mensajes.texto("agente.errorDatos")
        );
    }

    public static ResultadoHerramienta limite(int maximo) {
        return new ResultadoHerramienta(
                "LIMITE", null, null,
                Mensajes.texto("agente.tope", maximo)
        );
    }
}

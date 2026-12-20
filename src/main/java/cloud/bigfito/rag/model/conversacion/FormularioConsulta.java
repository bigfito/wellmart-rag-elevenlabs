package cloud.bigfito.rag.model.conversacion;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import jakarta.validation.constraints.NotBlank;

/**
 * Datos capturados en el formulario de consulta de la pantalla principal.
 */
public record FormularioConsulta(@NotBlank(message = "{chat.vacia}") String consulta, String modo) {

    public static FormularioConsulta vacio() {
        return new FormularioConsulta("", TipoBusqueda.porOmision().codigo());
    }
}

package cloud.bigfito.rag.model.conversacion;

import cloud.bigfito.rag.model.busqueda.TipoBusqueda;

/**
 * Datos capturados en el formulario de consulta de la pantalla principal.
 */
public record FormularioConsulta(String consulta, String modo) {

    public static FormularioConsulta vacio() {
        return new FormularioConsulta("", TipoBusqueda.porOmision().codigo());
    }
}

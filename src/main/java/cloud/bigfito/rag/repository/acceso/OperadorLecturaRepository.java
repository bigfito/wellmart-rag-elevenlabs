package cloud.bigfito.rag.repository.acceso;

import java.util.Optional;

import cloud.bigfito.rag.model.acceso.OperadorRegistrado;

/**
 * Repositorio de solo lectura para consultar operadores autenticables en la colección
 * {@code usuario} con credenciales de aplicación ({@code wellmart_app}, RF-29).
 */
public interface OperadorLecturaRepository {

    /**
     * Busca un operador por su {@code username} ya normalizado en una única consulta por índice.
     *
     * @param usernameNormalizado nombre de usuario en minúsculas y sin espacios en los extremos
     * @return el operador encontrado, o vacío si no existe
     */
    Optional<OperadorRegistrado> buscarPorUsername(String usernameNormalizado);
}

package cloud.bigfito.rag.repository.acceso;

import java.util.List;

import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.model.acceso.ResultadoAltaOperadores;

/**
 * Repositorio dedicado exclusivamente al alta y actualización de operadores en {@code USUARIO}
 * durante la ejecución del perfil {@code seed} con {@code wellmart_alta} (RF-38).
 */
public interface OperadorAltaRepository {

    /**
     * Inserta o actualiza por {@code username} los operadores validados, sin escribir {@code _class}
     * ni atributos ajenos al validador cerrado de {@code USUARIO}.
     *
     * @param operadores lista ya validada y con {@code passwordHash} calculado
     * @return resumen con conteos de inserciones y actualizaciones
     */
    ResultadoAltaOperadores guardarTodos(List<OperadorRegistrado> operadores);
}

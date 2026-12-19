package cloud.bigfito.rag.repository.busqueda;

import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.FiltrosBusqueda;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;

/**
 * Operaciones de recuperación sobre las colecciones {@code faq} y {@code policy} de MongoDB (RF-05 y RF-23).
 */
public interface ConocimientoBusquedaRepository {

    List<ResultadoFuente> buscarPorTexto(
            ColeccionConocimiento coleccion,
            String consulta,
            FiltrosBusqueda filtros,
            int limite
    );

    List<ResultadoFuente> buscarSemantica(
            ColeccionConocimiento coleccion,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    );

    List<ResultadoFuente> buscarHibrida(
            ColeccionConocimiento coleccion,
            String consulta,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite
    );

    /** Híbrida con el tamaño de cada rama. El catálogo de políticas pide más secciones que el chat. */
    List<ResultadoFuente> buscarHibrida(
            ColeccionConocimiento coleccion,
            String consulta,
            List<Double> vectorConsulta,
            FiltrosBusqueda filtros,
            int limite,
            int porRama
    );

    /** Consulta el índice autoEmbed de Atlas con texto NFC, sin vector local (RF-64). */
    List<ResultadoFuente> buscarSemanticaTexto(
            ColeccionConocimiento coleccion, String consulta, FiltrosBusqueda filtros, int limite
    );

    /** Fusiona la consulta autoEmbed y la textual en Atlas con el mismo texto NFC. */
    List<ResultadoFuente> buscarHibridaTexto(
            ColeccionConocimiento coleccion, String consulta, FiltrosBusqueda filtros, int limite, int porRama
    );

    /** Lee una sección de política por su {@code _id} exacto (por ejemplo, {@code POL-ATEN-002#2}). */
    Optional<ResultadoFuente> buscarPoliticaPorId(String id);
}

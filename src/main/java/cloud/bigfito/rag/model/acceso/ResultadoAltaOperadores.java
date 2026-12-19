package cloud.bigfito.rag.model.acceso;

/**
 * Resumen cuantitativo de una ejecución del alta de operadores en el perfil {@code seed} (RF-38).
 *
 * @param insertados operadores nuevos agregados a {@code USUARIO}
 * @param actualizados operadores existentes cuyo nombre y hash fueron actualizados
 * @param totalProcesados total de operadores procesados del archivo
 */
public record ResultadoAltaOperadores(
        int insertados,
        int actualizados,
        int totalProcesados
) {
}

package cloud.bigfito.rag.repository.jdbc;

import java.util.function.Supplier;

import org.slf4j.Logger;

/** Mide la duración de una consulta sin registrar parámetros ni datos personales. */
public final class CronometroJdbc {

    private CronometroJdbc() {
    }

    public static <T> T medir(Logger log, String nombreConsulta, Supplier<T> accion) {
        long inicio = System.nanoTime();
        T resultado = accion.get();
        long milisegundos = (System.nanoTime() - inicio) / 1_000_000L;
        log.debug("Consulta {} completada en {} ms.", nombreConsulta, milisegundos);
        return resultado;
    }
}

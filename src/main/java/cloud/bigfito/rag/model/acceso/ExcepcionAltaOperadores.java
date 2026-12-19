package cloud.bigfito.rag.model.acceso;

import java.util.Objects;

/**
 * Excepción de dominio para errores de configuración, validación o persistencia durante
 * el alta de operadores con el perfil {@code seed} (RF-38).
 * <p>
 * Sus mensajes describen la causa y la acción correctiva sin incluir nunca contraseñas ni hashes.
 */
public class ExcepcionAltaOperadores extends RuntimeException {

    public enum Codigo {
        CONFIGURACION_INCOMPLETA,
        ARCHIVO_NO_VALIDO,
        ARCHIVO_DENTRO_DE_REPOSITORIO,
        JSON_INVALIDO,
        LISTA_VACIA,
        USUARIO_INVALIDO,
        USUARIO_DUPLICADO,
        NOMBRE_MOSTRADO_INVALIDO,
        CONTRASENA_CORTA,
        CONTRASENA_EXCEDE_72_BYTES,
        CREDENCIALES_MONGO_NO_PERMITIDAS,
        FALLO_PERSISTENCIA
    }

    private final Codigo codigo;

    public ExcepcionAltaOperadores(Codigo codigo, String mensaje) {
        super(mensaje);
        this.codigo = Objects.requireNonNull(codigo, "codigo no puede ser nulo");
    }

    public ExcepcionAltaOperadores(Codigo codigo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.codigo = Objects.requireNonNull(codigo, "codigo no puede ser nulo");
    }

    public Codigo codigo() {
        return codigo;
    }
}

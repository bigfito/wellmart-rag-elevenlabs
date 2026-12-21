package cloud.bigfito.rag.config.acceso;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades tipadas y validadas para el control de acceso de operadores,
 * la seguridad de la cookie de sesión, el límite de intentos fallidos y el alta
 * mediante el perfil {@code seed} (RF-29, RF-36, RF-38 y RF-39).
 *
 * @param cookieSegura indica si la cookie {@code JSESSIONID} exige atributo {@code Secure} (HTTPS)
 * @param bcryptCosto factor de costo de BCrypt; el modelo {@code usuario} exige costo 12
 * @param intentos umbrales de bloqueo temporal en memoria ante intentos fallidos
 * @param alta parámetros de conexión y ruta de archivo para el perfil {@code seed}
 */
@Validated
@ConfigurationProperties(prefix = "wellmart.acceso")
public record AccesoProperties(
        boolean cookieSegura,
        @Min(12) @Max(31) int bcryptCosto,
        @NotNull @Valid Intentos intentos,
        @NotNull @Valid Alta alta
) {

    /**
     * Parámetros del límite de intentos fallidos de inicio de sesión (RF-39).
     *
     * @param maximo intentos fallidos consecutivos de una pareja usuario+IP antes de bloquearla
     * @param bloqueo duración del bloqueo temporal
     * @param maximoPorIp intentos fallidos acumulados desde una misma IP dentro de {@code ventanaPorIp} antes de bloquear la IP
     * @param ventanaPorIp ventana deslizante de observación para el bloqueo secundario por IP
     * @param capacidadMaxima cantidad máxima de llaves retenidas en cada estructura en memoria
     */
    public record Intentos(
            @Min(1) int maximo,
            @NotNull Duration bloqueo,
            @Min(1) int maximoPorIp,
            @NotNull Duration ventanaPorIp,
            @Min(16) int capacidadMaxima
    ) {
        public Intentos {
            if (bloqueo != null && (bloqueo.isZero() || bloqueo.isNegative())) {
                throw new IllegalArgumentException("wellmart.acceso.intentos.bloqueo debe ser mayor que cero");
            }
            if (ventanaPorIp != null && (ventanaPorIp.isZero() || ventanaPorIp.isNegative())) {
                throw new IllegalArgumentException("wellmart.acceso.intentos.ventana-por-ip debe ser mayor que cero");
            }
        }
    }

    /**
     * Parámetros de configuración del alta de operadores en el perfil {@code seed} (RF-38).
     *
     * @param uri cadena de conexión de MongoDB con el usuario {@code wellmart_alta}
     * @param archivo ruta del archivo JSON externo con los operadores por registrar
     */
    public record Alta(
            String uri,
            String archivo
    ) {
    }
}

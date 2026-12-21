package cloud.bigfito.rag.service.voz;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Sesiones de voz efímeras de esta instancia. El token nunca se deriva de datos del cliente. */
@Service
public final class RegistroSesionVoz {
    private final SecureRandom aleatorio = new SecureRandom();
    private final LinkedHashMap<String, SesionVozActiva> sesiones = new LinkedHashMap<>();
    private final Clock reloj;
    private final Duration vigencia;

    @Autowired
    public RegistroSesionVoz(Clock reloj) {
        this(reloj, Duration.ofMinutes(30));
    }

    public RegistroSesionVoz(Clock reloj, Duration vigencia) {
        if (!vigencia.isPositive()) {
            throw new IllegalArgumentException("La vigencia debe ser positiva");
        }
        this.reloj = reloj;
        this.vigencia = vigencia;
    }

    /** Conserva el contexto de la sesión web, incluso si aún no se ha elegido un cliente. */
    public synchronized SesionVozActiva emitir(String operador, @Nullable Long clienteId,
                                              @Nullable String conversacionId, Locale locale) {
        Instant ahora = reloj.instant();
        limpiarExpiradas(ahora);
        String token;
        byte[] bytes = new byte[32];
        do {
            aleatorio.nextBytes(bytes);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        } while (sesiones.containsKey(token));
        var sesion = new SesionVozActiva(token, operador, clienteId, conversacionId,
                IdiomaVoz.normalizar(locale.getLanguage()), ahora.plus(vigencia));
        sesiones.put(token, sesion);
        return sesion;
    }

    public synchronized Optional<SesionVozActiva> resolver(@Nullable String token) {
        Instant ahora = reloj.instant();
        limpiarExpiradas(ahora);
        return Optional.ofNullable(sesiones.get(token)).filter(sesion -> sesion.expiracion().isAfter(ahora));
    }

    public synchronized void revocar(@Nullable String token) {
        sesiones.remove(token);
    }

    /** Resuelve y revoca bajo el mismo bloqueo para que solo un webhook pueda cerrar la sesión. */
    public synchronized Optional<SesionVozActiva> consumir(@Nullable String token) {
        var sesion = resolver(token);
        revocar(token);
        return sesion;
    }

    private void limpiarExpiradas(Instant ahora) {
        // El TTL es común. En orden de emisión basta con retirar las primeras entradas vencidas.
        while (!sesiones.isEmpty() && !sesiones.firstEntry().getValue().expiracion().isAfter(ahora)) {
            sesiones.pollFirstEntry();
        }
    }
}

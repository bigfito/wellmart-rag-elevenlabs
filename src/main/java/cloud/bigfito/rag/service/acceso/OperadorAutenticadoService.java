package cloud.bigfito.rag.service.acceso;

import java.util.Optional;

import cloud.bigfito.rag.model.acceso.NormalizadorOperador;
import cloud.bigfito.rag.model.acceso.OperadorPrincipal;
import cloud.bigfito.rag.model.acceso.VistaOperadorActual;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Expone el operador autenticado actual y su {@code username} normalizado para la barra superior
 * y para las fases posteriores que registran el titular de cada conversación y memoria (RF-29).
 */
@Service
public class OperadorAutenticadoService {

    /**
     * Obtiene el {@code username} normalizado del operador en la sesión activa, o vacío si no hay sesión.
     */
    public Optional<String> obtenerUsernameActual() {
        return extraerVistaDeAutenticacion(SecurityContextHolder.getContext().getAuthentication())
                .map(VistaOperadorActual::username);
    }

    /**
     * Devuelve el {@code username} normalizado del operador autenticado o lanza excepción si no hay sesión.
     */
    public String exigirUsernameActual() {
        return obtenerUsernameActual().orElseThrow(
                () -> new IllegalStateException("No existe un operador autenticado en el contexto actual.")
        );
    }

    /**
     * Obtiene los datos listos para presentar en la barra superior ({@code displayName}, {@code username} e iniciales).
     */
    public Optional<VistaOperadorActual> obtenerVistaOperadorActual() {
        return extraerVistaDeAutenticacion(SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * Extrae de forma estática la vista del operador a partir de un {@link Authentication}
     * sin requerir acceso a base de datos.
     */
    public static Optional<VistaOperadorActual> extraerVistaDeAutenticacion(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof OperadorPrincipal op) {
            return Optional.of(new VistaOperadorActual(op.getUsername(), op.displayName(), op.iniciales()));
        }

        String usernameNormalizado = NormalizadorOperador.normalizarUsername(authentication.getName());
        if (usernameNormalizado.isEmpty()) {
            return Optional.empty();
        }
        String iniciales = NormalizadorOperador.calcularIniciales(usernameNormalizado, usernameNormalizado);
        return Optional.of(new VistaOperadorActual(usernameNormalizado, usernameNormalizado, iniciales));
    }
}

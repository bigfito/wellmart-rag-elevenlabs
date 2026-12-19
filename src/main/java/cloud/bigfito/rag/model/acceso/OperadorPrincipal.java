package cloud.bigfito.rag.model.acceso;

import java.io.Serial;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Principal autenticado de un operador de Wellmart ROC almacenado en la sesión HTTP (RF-29).
 * <p>
 * Implementa {@link CredentialsContainer} para borrar el hash BCrypt de la memoria en cuanto
 * Spring Security completa la verificación de credenciales, y nunca expone el hash en {@link #toString()}.
 */
public final class OperadorPrincipal implements UserDetails, CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final List<GrantedAuthority> AUTORIDADES_OPERADOR =
            List.of(new SimpleGrantedAuthority("ROLE_OPERADOR"));

    private final String username;
    private String passwordHash;
    private final String displayName;
    private final String iniciales;

    public OperadorPrincipal(String username, String passwordHash, String displayName) {
        this.username = NormalizadorOperador.normalizarUsername(
                Objects.requireNonNull(username, "username no puede ser nulo")
        );
        this.passwordHash = passwordHash;
        String nombreLimpio = NormalizadorOperador.normalizarDisplayName(displayName);
        this.displayName = nombreLimpio.isEmpty() ? this.username : nombreLimpio;
        this.iniciales = NormalizadorOperador.calcularIniciales(this.displayName, this.username);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return AUTORIDADES_OPERADOR;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    public String displayName() {
        return displayName;
    }

    public String iniciales() {
        return iniciales;
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }

    @Override
    public String toString() {
        return "OperadorPrincipal[username=" + username + ", displayName=" + displayName + "]";
    }
}

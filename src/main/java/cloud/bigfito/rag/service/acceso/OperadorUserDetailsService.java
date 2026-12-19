package cloud.bigfito.rag.service.acceso;

import cloud.bigfito.rag.model.acceso.NormalizadorOperador;
import cloud.bigfito.rag.model.acceso.OperadorPrincipal;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Servicio de carga de operadores para Spring Security (RF-29).
 * <p>
 * Normaliza el nombre de usuario antes de consultar {@code USUARIO} en una sola operación
 * indexada y devuelve un {@link OperadorPrincipal} con el {@code displayName} oficial.
 */
@Service
public class OperadorUserDetailsService implements UserDetailsService {

    private final OperadorLecturaRepository lecturaRepository;

    public OperadorUserDetailsService(OperadorLecturaRepository lecturaRepository) {
        this.lecturaRepository = lecturaRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalizado = NormalizadorOperador.normalizarUsername(username);
        if (normalizado.isEmpty()) {
            throw new UsernameNotFoundException("Credenciales inválidas");
        }

        return lecturaRepository.buscarPorUsername(normalizado)
                .map(op -> new OperadorPrincipal(op.username(), op.passwordHash(), op.displayName()))
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
    }
}

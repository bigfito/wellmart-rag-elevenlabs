package cloud.bigfito.rag.config.voz;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/** Autenticación independiente de la sesión de los operadores. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ElevenLabsProperties.class)
public class ElevenLabsSeguridadConfig {

    private static final String ROL = "ROLE_ELEVENLABS_INTEGRATION";

    /** El filtro se construye aquí para evitar su registro global en el contenedor servlet. */
    @Bean
    @Order(0)
    public SecurityFilterChain elevenLabsFilterChain(HttpSecurity http, ElevenLabsProperties voz) throws Exception {
        return http.securityMatcher("/api/elevenlabs/**")
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .addFilterBefore(new FiltroIntegracion(voz), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(ROL))
                .build();
    }

    private static final class FiltroIntegracion extends OncePerRequestFilter {
        private static final String BEARER = "Bearer ";
        private final ElevenLabsProperties voz;

        FiltroIntegracion(ElevenLabsProperties voz) {
            this.voz = voz;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            if (!autorizada(request)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"error\":\"unauthorized\"}");
                return;
            }

            var contexto = SecurityContextHolder.createEmptyContext();
            contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    "elevenlabs", null, List.of(new SimpleGrantedAuthority(ROL))));
            SecurityContextHolder.setContext(contexto);
            try {
                chain.doFilter(request, response);
            } finally {
                SecurityContextHolder.clearContext();
            }
        }

        private boolean autorizada(HttpServletRequest request) {
            String secreto = voz.webhookSecret();
            if (!voz.habilitado() || secreto == null || secreto.isBlank()) {
                return false;
            }
            byte[] esperado = secreto.getBytes(StandardCharsets.UTF_8);
            String auth = request.getHeader(HttpHeaders.AUTHORIZATION);
            String bearer = auth != null && auth.regionMatches(true, 0, BEARER, 0, BEARER.length())
                    ? auth.substring(BEARER.length()) : null;
            boolean porBearer = coincide(esperado, bearer);
            boolean porCabecera = coincide(esperado, request.getHeader("X-ElevenLabs-Secret"));
            return porBearer || porCabecera;
        }

        private static boolean coincide(byte[] esperado, String valor) {
            return valor != null && MessageDigest.isEqual(esperado, valor.getBytes(StandardCharsets.UTF_8));
        }
    }
}

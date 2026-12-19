package cloud.bigfito.rag.service.acceso;

import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import cloud.bigfito.rag.service.cliente.ClienteService;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import cloud.bigfito.rag.config.acceso.AccesoProperties;
import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.controller.acceso.LoginController;
import cloud.bigfito.rag.controller.acceso.OperadorVistaAdvice;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.acceso.OperadorRegistrado;
import cloud.bigfito.rag.repository.acceso.OperadorLecturaRepository;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas del límite de intentos fallidos en dos niveles (RF-39) con reloj simulado {@link Clock}:
 * <ul>
 *   <li>Bloqueo principal por pareja {@code (usuario normalizado + IP)} tras 5 fallos seguidos por 15 minutos,
 *       permitiendo a otro operador entrar desde la misma IP y al mismo operador entrar desde otra IP.</li>
 *   <li>Desbloqueo de la pareja a los 15 minutos y reinicio del contador de la pareja tras acceso válido.</li>
 *   <li>Bloqueo secundario por IP tras 20 fallos con distintos usuarios en 15 minutos, sin reiniciarse
 *       con un acceso válido intermedio.</li>
 *   <li>Conteo idéntico de usuarios inexistentes y límite máximo de tamaño en memoria.</li>
 * </ul>
 */
@WebMvcTest({LoginController.class, ConversacionController.class, OperadorVistaAdvice.class})
@Import({PresentadorEstados.class, 
        SeguridadConfig.class,
        OperadorUserDetailsService.class,
        OperadorAutenticadoService.class,
        ControlIntentosAccesoService.class
})
class LimiteIntentosAccesoTests {

    private static final Instant INSTANTE_BASE = Instant.parse("2026-12-11T18:00:00Z");
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$";
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RelojSimulado relojSimulado;

    @MockitoBean
    private OperadorLecturaRepository operadorLecturaRepository;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

    @TestConfiguration
    static class RelojYZonaTestConfig {

        @Bean
        RelojSimulado relojSimulado() {
            return new RelojSimulado(INSTANTE_BASE, ZoneOffset.UTC);
        }

        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @BeforeEach
    void reiniciarReloj() {
        relojSimulado.fijar(INSTANTE_BASE);
    }

    @Test
    void cincoFallosDeMariaBloqueanSuParejaUsuarioIpPeroTeresaEntraDesdeLaMismaIpYMariaDesdeOtra() throws Exception {
        String claveMaria = generarClaveAleatoria(16);
        String claveTeresa = generarClaveAleatoria(16);
        String claveErronea = generarClaveAleatoria(16) + "Z";
        when(operadorLecturaRepository.buscarPorUsername(eq("maria.lopez")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "maria.lopez", passwordEncoder.encode(claveMaria), "María López"
                )));
        when(operadorLecturaRepository.buscarPorUsername(eq("teresa.aguilar")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "teresa.aguilar", passwordEncoder.encode(claveTeresa), "Teresa Aguilar"
                )));

        String ipCompartida = "127.0.0.1";
        String otraIp = "10.10.1.99";

        // 4 fallos seguidos de maria.lopez desde 127.0.0.1 -> /login?error
        for (int intento = 1; intento <= 4; intento++) {
            mockMvc.perform(intentoLogin("maria.lopez", claveErronea, ipCompartida))
                    .andExpect(unauthenticated())
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login?error"));
        }

        // 5.º fallo consecutivo (con espacios y mayúsculas) desde 127.0.0.1 -> bloquea la pareja (maria.lopez, 127.0.0.1)
        mockMvc.perform(intentoLogin("  MARIA.LOPEZ  ", claveErronea, ipCompartida))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?locked"));

        // Verifica que /login?locked muestra el estado E del mockup
        String htmlBloqueado = mockMvc.perform(get("/login").param("locked", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Demasiados intentos.")))
                .andExpect(content().string(containsString("Espera 15 minutos y vuelve a intentarlo.")))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(htmlBloqueado).contains("id=\"alert-locked\"").contains("disabled=\"disabled\"");

        // maria.lopez queda bloqueada desde 127.0.0.1 aunque envíe la contraseña correcta
        mockMvc.perform(intentoLogin("  Maria.Lopez ", claveMaria, ipCompartida))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?locked"));

        // teresa.aguilar SÍ puede entrar desde la misma IP compartida (127.0.0.1)
        mockMvc.perform(intentoLogin("teresa.aguilar", claveTeresa, ipCompartida))
                .andExpect(authenticated().withUsername("teresa.aguilar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"));

        // maria.lopez SÍ puede entrar desde otra IP distinta (10.10.1.99)
        mockMvc.perform(intentoLogin("maria.lopez", claveMaria, otraIp))
                .andExpect(authenticated().withUsername("maria.lopez"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"));

        // A los 14 minutos y 59 segundos la pareja (maria.lopez, 127.0.0.1) sigue bloqueada
        relojSimulado.avanzar(Duration.ofMinutes(14).plusSeconds(59));
        mockMvc.perform(intentoLogin("maria.lopez", claveMaria, ipCompartida))
                .andExpect(unauthenticated())
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?locked"));

        // Exactamente a los 15 minutos maria.lopez entra de nuevo desde 127.0.0.1
        relojSimulado.avanzar(Duration.ofSeconds(1));
        mockMvc.perform(intentoLogin("maria.lopez", claveMaria, ipCompartida))
                .andExpect(authenticated().withUsername("maria.lopez"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"));
    }

    @Test
    void accesoCorrectoReiniciaLaParejaUsuarioIp() throws Exception {
        String claveCorrecta = generarClaveAleatoria(16);
        String claveErronea = generarClaveAleatoria(16) + "Y";
        when(operadorLecturaRepository.buscarPorUsername(eq("teresa.aguilar")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "teresa.aguilar", passwordEncoder.encode(claveCorrecta), "Teresa Aguilar"
                )));

        String ipOperador = "10.20.2.15";

        // 4 fallos seguidos de la pareja (teresa.aguilar, 10.20.2.15)
        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(intentoLogin("teresa.aguilar", claveErronea, ipOperador))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
        }

        // Un inicio de sesión válido reinicia la cuenta de esa pareja
        mockMvc.perform(intentoLogin("  TERESA.AGUILAR ", claveCorrecta, ipOperador))
                .andExpect(authenticated().withUsername("teresa.aguilar"))
                .andExpect(redirectedUrl("/home"));

        // Otros 4 fallos seguidos posteriores NO bloquean la pareja (y el total de la IP es 8 < 20)
        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(intentoLogin("teresa.aguilar", claveErronea, ipOperador))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
        }
    }

    @Test
    void veinteFallosConUsuariosDistintosDesdeUnaIpEnQuinceMinutosBloqueanEsaIpSinReiniciarsePorAccesoValido()
            throws Exception {
        String claveValidaRaul = generarClaveAleatoria(16);
        String claveErronea = generarClaveAleatoria(16) + "W";
        when(operadorLecturaRepository.buscarPorUsername(anyString()))
                .thenReturn(Optional.empty());
        when(operadorLecturaRepository.buscarPorUsername(eq("raul.ceballos")))
                .thenReturn(Optional.of(new OperadorRegistrado(
                        "raul.ceballos", passwordEncoder.encode(claveValidaRaul), "Raúl Ceballos"
                )));

        // Caso A: Un usuario inexistente en una pareja (operador.fantasma, 10.30.1.50) se cuenta igual (5 fallos -> locked)
        String ipFantasma = "10.30.1.50";
        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(intentoLogin("  OPERADOR.FANTASMA ", claveErronea, ipFantasma))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
        }
        mockMvc.perform(intentoLogin("operador.fantasma", claveErronea, ipFantasma))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?locked"));

        // Y desde esa misma IP (5 fallos < 20), raul.ceballos sigue pudiendo entrar
        mockMvc.perform(intentoLogin("raul.ceballos", claveValidaRaul, ipFantasma))
                .andExpect(authenticated().withUsername("raul.ceballos"))
                .andExpect(redirectedUrl("/home"));

        // Caso B: 20 fallos con usuarios distintos desde una misma IP en 15 minutos bloquean toda la IP
        String ipAtacante = "10.40.9.99";
        for (int i = 1; i <= 19; i++) {
            mockMvc.perform(intentoLogin("inexistente." + i, claveErronea, ipAtacante))
                    .andExpect(unauthenticated())
                    .andExpect(redirectedUrl("/login?error"));
        }

        // Un acceso válido intermedio desde esa IP NO reinicia el contador secundario de la IP
        mockMvc.perform(intentoLogin("raul.ceballos", claveValidaRaul, ipAtacante))
                .andExpect(authenticated().withUsername("raul.ceballos"))
                .andExpect(redirectedUrl("/home"));

        // El fallo número 20 dentro de los 15 minutos bloquea toda la IP por 15 minutos
        relojSimulado.avanzar(Duration.ofMinutes(14));
        mockMvc.perform(intentoLogin("inexistente.20", claveErronea, ipAtacante))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?locked"));

        // Desde la IP bloqueada se rechaza incluso a raul.ceballos con su contraseña correcta
        mockMvc.perform(intentoLogin("raul.ceballos", claveValidaRaul, ipAtacante))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?locked"));

        // Pero raul.ceballos puede entrar desde otra IP sana
        mockMvc.perform(intentoLogin("raul.ceballos", claveValidaRaul, "10.40.9.100"))
                .andExpect(authenticated().withUsername("raul.ceballos"))
                .andExpect(redirectedUrl("/home"));

        // Pasados 15 minutos desde el bloqueo de la IP, raul.ceballos vuelve a entrar desde ella
        relojSimulado.avanzar(Duration.ofMinutes(15));
        mockMvc.perform(intentoLogin("raul.ceballos", claveValidaRaul, ipAtacante))
                .andExpect(authenticated().withUsername("raul.ceballos"))
                .andExpect(redirectedUrl("/home"));
    }

    @Test
    void ventanaPorIpDescartaFallosAntiguosYAlmacenamientoEnMemoriaRespetaLimiteDeCapacidad() {
        RelojSimulado relojLocal = new RelojSimulado(INSTANTE_BASE, ZoneOffset.UTC);
        AccesoProperties props = new AccesoProperties(
                false,
                12,
                new AccesoProperties.Intentos(5, Duration.ofMinutes(15), 20, Duration.ofMinutes(15), 16),
                new AccesoProperties.Alta(null, null)
        );
        ControlIntentosAccesoService servicio = new ControlIntentosAccesoService(props, relojLocal);

        // 15 fallos desde una misma IP con distintos usuarios no la bloquean
        String ipVentana = "198.51.100.77";
        for (int i = 1; i <= 15; i++) {
            assertThat(servicio.registrarFallo("u.antiguo." + i, ipVentana)).isFalse();
        }
        // Pasan 15 minutos: esos 15 fallos salen de ventanaPorIp, por lo que 10 fallos nuevos tampoco bloquean
        relojLocal.avanzar(Duration.ofMinutes(15));
        for (int i = 1; i <= 10; i++) {
            assertThat(servicio.registrarFallo("u.nuevo." + i, ipVentana)).isFalse();
        }
        assertThat(servicio.estaBloqueado("cualquier.operador", ipVentana)).isFalse();

        // Comprueba cota máxima de memoria (16) en ambas estructuras
        for (int i = 1; i <= 40; i++) {
            servicio.registrarFallo("usuario.prueba." + i, "192.0.2." + i);
            assertThat(servicio.cantidadParejasEnMemoria()).isLessThanOrEqualTo(16);
            assertThat(servicio.cantidadIpsEnMemoria()).isLessThanOrEqualTo(16);
        }

        relojLocal.avanzar(Duration.ofMinutes(15));
        servicio.registrarFallo("usuario.final", "203.0.113.1");
        assertThat(servicio.cantidadParejasEnMemoria()).isEqualTo(1);
        assertThat(servicio.cantidadIpsEnMemoria()).isEqualTo(1);
    }

    private static MockHttpServletRequestBuilder intentoLogin(String username, String password, String ip) {
        return post("/login")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .with(csrf())
                .param("username", username)
                .param("password", password)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                });
    }

    private static String generarClaveAleatoria(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    /**
     * Reloj mutable en memoria para comprobar ventanas temporales de 15 minutos sin esperas reales.
     */
    static final class RelojSimulado extends Clock {

        private Instant instanteActual;
        private final ZoneId zona;

        RelojSimulado(Instant instanteInicial, ZoneId zona) {
            this.instanteActual = instanteInicial;
            this.zona = zona;
        }

        void fijar(Instant nuevoInstante) {
            this.instanteActual = nuevoInstante;
        }

        void avanzar(Duration duracion) {
            this.instanteActual = this.instanteActual.plus(duracion);
        }

        @Override
        public ZoneId getZone() {
            return zona;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new RelojSimulado(instanteActual, zone);
        }

        @Override
        public Instant instant() {
            return instanteActual;
        }
    }
}

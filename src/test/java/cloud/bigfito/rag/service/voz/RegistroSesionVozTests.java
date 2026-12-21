package cloud.bigfito.rag.service.voz;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RegistroSesionVozTests {
    private static final Instant AHORA = Instant.parse("2026-12-20T20:00:00Z");
    private final Clock reloj = Clock.fixed(AHORA, java.time.ZoneOffset.UTC);
    private final RegistroSesionVoz sesiones = new RegistroSesionVoz(reloj);

    @Test
    void emiteIdentificadoresOpacosIndependientesConVigenciaDeMediaHora() {
        var sesion = sesiones.emitir("operador", 10L, "conversacion", Locale.US);
        var otra = sesiones.emitir("operador", 10L, "conversacion", Locale.US);
        assertThat(sesion.sessionToken()).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(otra.sessionToken());
        assertThat(Base64.getUrlDecoder().decode(sesion.sessionToken())).hasSize(32);
        assertThat(sesion.toString()).contains("***").doesNotContain(sesion.sessionToken());
        assertThat(sesion.expiracion()).isEqualTo(AHORA.plus(Duration.ofMinutes(30)));
        assertThat(sesion.locale()).isEqualTo(Locale.ENGLISH);
        assertThat(sesiones.resolver(sesion.sessionToken())).contains(sesion);
        sesiones.revocar(sesion.sessionToken());
        assertThat(sesiones.resolver(sesion.sessionToken())).isEmpty();
        assertThat(sesiones.resolver(otra.sessionToken())).contains(otra);
    }

    @Test
    void caducaEnElInstanteExactoYNoReapareceAlRetrocederElReloj() {
        var simulado = mock(Clock.class);
        when(simulado.instant()).thenReturn(AHORA, AHORA.plusSeconds(4), AHORA.plusSeconds(5), AHORA);
        var registro = new RegistroSesionVoz(simulado, Duration.ofSeconds(5));
        var sesion = registro.emitir("operador", null, null, Locale.ENGLISH);
        assertThat(registro.resolver(sesion.sessionToken())).contains(sesion);
        assertThat(registro.consumir(sesion.sessionToken())).isEmpty();
        assertThat(registro.resolver(sesion.sessionToken())).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> new RegistroSesionVoz(reloj, Duration.ZERO));
    }

    @Test
    void soloUnCierreConcurrentePuedeConsumirLaSesion() throws Exception {
        var sesion = sesiones.emitir("operador", 10L, null, Locale.ENGLISH);
        var inicio = new CountDownLatch(1);
        try (var ejecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            var cierres = java.util.stream.IntStream.range(0, 12)
                    .mapToObj(i -> ejecutor.submit(() -> {
                        inicio.await();
                        return sesiones.consumir(sesion.sessionToken()).isPresent();
                    })).toList();
            inicio.countDown();
            int aceptados = 0;
            for (var cierre : cierres) {
                if (cierre.get()) {
                    aceptados++;
                }
            }
            assertThat(aceptados).isOne();
        }
        assertThat(sesiones.resolver(sesion.sessionToken())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "EN", "en-US", "en_GB"})
    void reconoceIngles(String valor) {
        assertThat(IdiomaVoz.normalizar(valor)).isEqualTo(Locale.ENGLISH);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"es", "es-MX", "inválido", "en-!", "  "})
    void usaEspanolComoReserva(String valor) {
        assertThat(IdiomaVoz.normalizar(valor)).isEqualTo(Locale.forLanguageTag("es"));
        assertThat(sesiones.resolver(valor)).isEmpty();
    }
}

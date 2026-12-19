package cloud.bigfito.rag.config.memoria;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas unitarias de enlace y validación de {@link MemoriaProperties} (RF-03).
 */
class MemoriaPropertiesTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class
            ))
            .withUserConfiguration(MemoriaConfig.class);

    @Test
    void enlazaLosValoresAprobadosDeVentanaYCaducidad() {
        contextRunner
                .withPropertyValues(
                        "wellmart.memoria.compactar-desde-turnos=20",
                        "wellmart.memoria.conservar-turnos=10",
                        "wellmart.memoria.dias-caducidad=30",
                        "wellmart.memoria.longitud-maxima-titulo=120"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    MemoriaProperties props = ctx.getBean(MemoriaProperties.class);
                    assertThat(props.compactarDesdeTurnos()).isEqualTo(20);
                    assertThat(props.conservarTurnos()).isEqualTo(10);
                    assertThat(props.diasCaducidad()).isEqualTo(30);
                    assertThat(props.duracionCaducidad()).isEqualTo(Duration.ofDays(30));
                    assertThat(props.longitudMaximaTitulo()).isEqualTo(120);
                });
    }

    @Test
    void rechazaVentanaIncoherenteOValoresNoPositivos() {
        contextRunner
                .withPropertyValues(
                        "wellmart.memoria.compactar-desde-turnos=10",
                        "wellmart.memoria.conservar-turnos=15"
                )
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.memoria.compactar-desde-turnos=0")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.memoria.conservar-turnos=-1")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.memoria.dias-caducidad=0")
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}

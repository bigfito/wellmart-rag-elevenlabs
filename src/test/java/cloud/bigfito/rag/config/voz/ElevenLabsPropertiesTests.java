package cloud.bigfito.rag.config.voz;

import java.io.IOException;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.StandardEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class ElevenLabsPropertiesTests {

    @EnableConfigurationProperties(ElevenLabsProperties.class)
    static class Configuracion {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class, ValidationAutoConfiguration.class))
            .withUserConfiguration(Configuracion.class)
            .withInitializer(ctx -> ctx.getEnvironment().getPropertySources()
                    .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME));

    private ApplicationContextRunner conYaml() throws IOException {
        var yaml = new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yml")).getFirst();
        return runner.withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addLast(yaml));
    }

    @Test
    void arrancaSinCredencialesConYSinYaml() throws IOException {
        for (var contexto : new ApplicationContextRunner[]{runner, conYaml()}) {
            contexto.run(ctx -> {
                assertThat(ctx).hasNotFailed();
                var voz = ctx.getBean(ElevenLabsProperties.class);
                assertThat(voz.habilitado()).isTrue();
                assertThat(voz.agenteConversacional().habilitado()).isFalse();
                assertThat(voz.apiKey()).isEmpty();
                assertThat(voz.webhookSecret()).isEmpty();
                assertThat(voz.agentId()).isEmpty();
                assertThat(voz.baseUrl()).isEqualTo("https://api.elevenlabs.io");
                assertThat(voz.tiempoMaximo()).isEqualTo(Duration.ofSeconds(15));
                assertThat(voz.tts().modelo()).isEqualTo("eleven_flash_v2_5");
                assertThat(voz.tts().formatoSalida()).isEqualTo("mp3_44100_128");
                assertThat(voz.scribe().modelo()).isEqualTo("scribe_v3_live");
                assertThat(voz.scribe().estrategiaCierre()).isEqualTo("manual");
            });
        }
    }

    @Test
    void permiteActivarElAgenteYCambiarScribe() throws IOException {
        conYaml().withPropertyValues("WELLMART_VOZ_AGENTE_CONVERSACIONAL_HABILITADO=true",
                "ELEVENLABS_SCRIBE_MODEL=scribe_prueba").run(ctx -> {
            var voz = ctx.getBean(ElevenLabsProperties.class);
            assertThat(voz.agenteConversacional().habilitado()).isTrue();
            assertThat(voz.scribe().modelo()).isEqualTo("scribe_prueba");
            assertThat(voz.scribe().estrategiaCierre()).isEqualTo("manual");
        });
    }

    @Test
    void permiteCambiarModeloYRedactaAmbasCredenciales() throws IOException {
        conYaml().withPropertyValues("ELEVENLABS_TTS_MODEL=eleven_v4_turbo",
                "ELEVENLABS_APIKEY=prueba-salida", "ELEVENLABS_WEBHOOK_SECRET=prueba-entrada",
                "ELEVENLABS_DICT_ID_ES=es1", "ELEVENLABS_DICT_VER_EN=en2",
                "WELLMART_VOZ_HABILITADO=false").run(ctx -> {
            var voz = ctx.getBean(ElevenLabsProperties.class);
            assertThat(voz.habilitado()).isFalse();
            assertThat(voz.tts().modelo()).isEqualTo("eleven_v4_turbo");
            assertThat(voz.tts().pronunciationDictionaryIdEs()).isEqualTo("es1");
            assertThat(voz.tts().pronunciationDictionaryVersionEn()).isEqualTo("en2");
            assertThat(voz.apiKey()).isEqualTo("prueba-salida");
            assertThat(voz.webhookSecret()).isEqualTo("prueba-entrada");
            assertThat(voz.toString()).doesNotContain(voz.apiKey(), voz.webhookSecret());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"tiempo-maximo=0s", "tiempo-maximo=-1s", "tts.modelo=desconocido",
            "base-url=http://externo.invalid"})
    void rechazaConfiguracionInvalida(String propiedad) {
        runner.withPropertyValues("wellmart.voz." + propiedad).run(ctx -> assertThat(ctx).hasFailed());
    }
}

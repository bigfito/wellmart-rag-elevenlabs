package cloud.bigfito.rag.config;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.config.embeddings.EmbeddingsProperties;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteConfig;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas unitarias de enlace y validación de {@code wellmart.*} (T2).
 */
class WellmartPropertiesTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class
            ))
            .withUserConfiguration(WellmartConfig.class, MemoriaClienteConfig.class)
            .withPropertyValues(
                    "wellmart.zona-horaria=America/Mexico_City",
                    "wellmart.embeddings.url=http://127.0.0.1:8082/v1/embeddings",
                    "wellmart.embeddings.modelo=voyage-4-nano",
                    "wellmart.embeddings.dimension=1024",
                    "wellmart.embeddings.tiempo-maximo=15s",
                    "wellmart.busqueda.candidatos-vector=200",
                    "wellmart.busqueda.por-busqueda-hibrida=100",
                    "wellmart.busqueda.limite-por-omision=50",
                    "wellmart.busqueda.limite-maximo=200",
                    "wellmart.copiloto.fuentes-por-lista=50",
                    "wellmart.copiloto.tiempo-maximo=180s"
            );

    @Test
    void enlazaPropiedadesValidasYExponeRelojDeCiudadDeMexico() {
        contextRunner.run(ctx -> {
            assertThat(ctx).hasNotFailed();

            EmbeddingsProperties emb = ctx.getBean(EmbeddingsProperties.class);
            assertThat(emb.url()).isEqualTo(URI.create("http://127.0.0.1:8082/v1/embeddings"));
            assertThat(emb.modelo()).isEqualTo("voyage-4-nano");
            assertThat(emb.dimension()).isEqualTo(1024);
            assertThat(emb.tiempoMaximo()).isEqualTo(Duration.ofSeconds(15));

            BusquedaProperties busq = ctx.getBean(BusquedaProperties.class);
            assertThat(busq.modoVector()).isEqualTo(BusquedaProperties.ModoVector.LOCAL);
            assertThat(busq.candidatosVector()).isEqualTo(200);
            assertThat(busq.porBusquedaHibrida()).isEqualTo(100);
            assertThat(busq.limitePorOmision()).isEqualTo(50);
            assertThat(busq.limiteMaximo()).isEqualTo(200);

            CopilotoProperties cop = ctx.getBean(CopilotoProperties.class);
            assertThat(cop.fuentesPorLista()).isEqualTo(50);
            assertThat(cop.tiempoMaximo()).isEqualTo(Duration.ofSeconds(180));
            assertThat(ctx.getBean(MemoriaClienteProperties.class).maximoResultados()).isEqualTo(50);

            Clock clock = ctx.getBean(Clock.class);
            assertThat(clock.getZone()).isEqualTo(ZoneId.of("America/Mexico_City"));
        });
    }

    @Test
    void configuracionComunAmpliaLaRecuperacionSinTopeDeHerramientas() throws Exception {
        var yaml = new YamlPropertySourceLoader()
                .load("app", new ClassPathResource("application.yml")).getFirst();
        assertThat(yaml.getProperty("wellmart.busqueda.candidatos-vector")).isEqualTo(200);
        assertThat(yaml.getProperty("wellmart.busqueda.por-busqueda-hibrida")).isEqualTo(100);
        assertThat(yaml.getProperty("wellmart.busqueda.limite-por-omision")).isEqualTo(50);
        assertThat(yaml.getProperty("wellmart.busqueda.limite-maximo")).isEqualTo(200);
        assertThat(yaml.getProperty("wellmart.copiloto.fuentes-por-lista")).isEqualTo(50);
        assertThat(yaml.getProperty("wellmart.copiloto.tiempo-maximo")).isEqualTo("180s");
        assertThat(yaml.getProperty("wellmart.copiloto.maximo-herramientas")).isEqualTo(0);
        assertThat(yaml.getProperty("wellmart.memoria-cliente.maximo-resultados")).isEqualTo(50);
    }

    @Test
    void perfilAtlasConfiguraBusquedaYUmbralesSoloParaConocimiento() throws Exception {
        var atlas = new YamlPropertySourceLoader()
                .load("atlas", new ClassPathResource("application-atlas.yml")).getFirst();
        assertThat(atlas.getProperty("spring.mongodb.uri")).isEqualTo("${MONGODB_ATLAS_URI}");
        assertThat(atlas.getProperty("spring.mongodb.database")).isEqualTo("wellmart");
        assertThat(atlas.getProperty("wellmart.mongodb.seleccion-servidor")).isEqualTo("10s");
        assertThat(atlas.getProperty("wellmart.mongodb.conexion")).isEqualTo("5s");
        assertThat(atlas.getProperty("wellmart.mongodb.lectura")).isEqualTo("20s");
        assertThat(atlas.getProperty("wellmart.historial.modo-vector")).isNull();
        assertThat(atlas.getProperty("wellmart.memoria-cliente.modo-vector")).isNull();
        contextRunner.withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(atlas))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(BusquedaProperties.class).modoVector())
                            .isEqualTo(BusquedaProperties.ModoVector.ATLAS_AUTO_EMBED);
                    var umbral = ctx.getBean(CopilotoProperties.class).umbralRelevancia();
                    assertThat(umbral.texto()).isZero();
                    assertThat(umbral.semantica()).isEqualTo(0.667);
                    assertThat(umbral.hibrida()).isEqualTo(0.667);
                });
    }

    @Test
    void rechazaDimensionDeEmbeddingsFueraDeRango() {
        contextRunner
                .withPropertyValues("wellmart.embeddings.dimension=0")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.embeddings.dimension=4096")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void rechazaUrlOTiempoMaximoInvalidosEnEmbeddings() {
        contextRunner
                .withPropertyValues("wellmart.embeddings.url=ftp://127.0.0.1/embeddings")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.embeddings.tiempo-maximo=0s")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void rechazaLimitesIncoherentesEnBusqueda() {
        contextRunner
                .withPropertyValues("wellmart.busqueda.limite-por-omision=60", "wellmart.busqueda.limite-maximo=50")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.busqueda.candidatos-vector=10", "wellmart.busqueda.por-busqueda-hibrida=20")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void rechazaConfiguracionInvalidaDelCopilotoOZonaHoraria() {
        contextRunner
                .withPropertyValues("wellmart.memoria-cliente.maximo-resultados=0")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.copiloto.fuentes-por-lista=0")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.copiloto.tiempo-maximo=-5s")
                .run(ctx -> assertThat(ctx).hasFailed());

        contextRunner
                .withPropertyValues("wellmart.zona-horaria=Zona/Inexistente")
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}

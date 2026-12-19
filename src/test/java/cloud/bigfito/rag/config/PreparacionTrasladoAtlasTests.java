package cloud.bigfito.rag.config;

import java.io.IOException;
import java.net.URI;

import cloud.bigfito.rag.config.acceso.AccesoProperties;
import cloud.bigfito.rag.config.acceso.AltaOperadoresSeedConfig;
import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.config.embeddings.EmbeddingsProperties;
import cloud.bigfito.rag.repository.acceso.MongoOperadorAltaRepository;
import cloud.bigfito.rag.service.acceso.AltaOperadoresService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/** RF-64, opción B. Carga los dos YAML sin importar .env, crear clientes o resolver DNS. */
class PreparacionTrasladoAtlasTests {

    private static final String HOST = "WELLMART_ATLAS_HOST=ejemplo.mongodb.net";
    private static final String APLICACION = AtlasDePrueba.uri("wellmart_app", AtlasDePrueba.clave());
    private static final String ALTA = AtlasDePrueba.uri("wellmart_alta", AtlasDePrueba.clave()) + "?tls=true";

    @TestConfiguration
    @EnableConfigurationProperties(AccesoProperties.class)
    static class PropiedadesAcceso {
    }

    private ApplicationContextRunner contexto(String perfiles, String alta) {
        return new ApplicationContextRunner()
                .withUserConfiguration(WellmartConfig.class, ValidacionAtlas.class,
                        ValidationAutoConfiguration.class, PropiedadesAcceso.class)
                .withPropertyValues("spring.profiles.active=" + perfiles,
                        "MONGODB_ATLAS_URI=" + APLICACION, "MONGODB_ATLAS_ALTA_URI=" + alta,
                        "WELLMART_ALTA_ARCHIVO=", "MONGODB_DATABASE=otra",
                        "POSTGRES_COPILOT_USER=wellmart_copilot", "POSTGRES_PORT=5432", "POSTGRES_DB=wellmart")
                .withInitializer(ctx -> {
                    var fuentes = ctx.getEnvironment().getPropertySources();
                    fuentes.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                    fuentes.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    var loader = new YamlPropertySourceLoader();
                    try {
                        for (String archivo : new String[]{"application-atlas.yml", "application.yml"}) {
                            fuentes.addLast(loader.load(archivo, new ClassPathResource(archivo)).getFirst());
                        }
                    } catch (IOException ex) {
                        throw new IllegalStateException("No se pudieron cargar las propiedades del ensayo.", ex);
                    }
                });
    }

    @Test
    void conocimientoEnAtlasConPostgresYVectoresOperativosLocales() {
        contexto("atlas", "").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            var entorno = ctx.getEnvironment();
            assertThat(entorno.getProperty("spring.mongodb.database")).isEqualTo("wellmart");
            assertThat(entorno.getProperty("spring.mongodb.uri")).isEqualTo(APLICACION);
            assertThat(entorno.getProperty("spring.mongodb.ssl.enabled", Boolean.class)).isTrue();
            assertThat(ctx.getBean(BusquedaProperties.class).modoVector())
                    .isEqualTo(BusquedaProperties.ModoVector.ATLAS_AUTO_EMBED);
            var operativo = ctx.getBean(EmbeddingsProperties.class);
            assertThat(operativo.modelo()).isEqualTo("voyage-4-nano");
            assertThat(operativo.dimension()).isEqualTo(1024);
            assertThat(operativo.url()).isEqualTo(URI.create("http://127.0.0.1:8082/v1/embeddings"));
            assertThat(entorno.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://localhost:5432/wellmart");
            assertThat(entorno.getProperty("spring.datasource.username")).isEqualTo("wellmart_copilot");
            assertThat(ctx.getBean(AccesoProperties.class).alta().uri()).isEmpty();
        });
    }

    @Test
    void atlasSoloNoInstalaNingunComponenteDeAltaAunqueSeProporcioneSuUri() {
        contexto("atlas", ALTA)
                .withUserConfiguration(AltaOperadoresSeedConfig.class, AltaOperadoresService.class,
                        MongoOperadorAltaRepository.class)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed()
                            .doesNotHaveBean(AltaOperadoresSeedConfig.class)
                            .doesNotHaveBean(AltaOperadoresService.class)
                            .doesNotHaveBean(MongoOperadorAltaRepository.class);
                    assertThat(ctx.getEnvironment().getProperty("spring.mongodb.uri")).isEqualTo(APLICACION);
                });
    }

    @Test
    void seedRecibeLaUriSeparadaSinSustituirLaDeAplicacion() {
        contexto("atlas,seed", ALTA).withUserConfiguration(MongoOperadorAltaRepository.class)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed().hasSingleBean(MongoOperadorAltaRepository.class);
                    assertThat(ctx.getBean(AccesoProperties.class).alta().uri()).isEqualTo(ALTA);
                    assertThat(ctx.getEnvironment().getProperty("spring.mongodb.uri")).isEqualTo(APLICACION);
                });
    }

    @Test
    void rechazaAltaAusenteCuandoSeSolicitaSeed() {
        contexto("atlas,seed", "").run(ctx -> assertThat(ctx.getStartupFailure())
                .hasMessageContaining("MONGODB_ATLAS_ALTA_URI").hasNoCause());
    }

    @Test
    void rechazaUriEfectivaInseguraAunqueElYamlActiveTls() {
        contexto("atlas", "").withPropertyValues("spring.mongodb.uri=" + APLICACION + "?tls=false")
                .run(ctx -> assertThat(ctx.getStartupFailure())
                        .hasMessageContaining("MONGODB_ATLAS_URI").hasNoCause());
    }

    @Test
    void conHostFijadoPermiteAplicacionYAltaSeparadasEnElMismoDestino() {
        contexto("atlas", "").withPropertyValues(HOST).run(ctx -> assertThat(ctx).hasNotFailed());
        contexto("atlas,seed", ALTA).withPropertyValues("WELLMART_ATLAS_HOST=EJEMPLO.MONGODB.NET")
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @Test
    void rechazaHostPresenteVacioOMalFormado() {
        for (String host : new String[]{"", " ", "ejemplo.mongodb.net/", "ejemplo.mongodb.net:27017",
                "ejemplo.mongodb.net.ejemplo.org", "marcador-privado@ejemplo.mongodb.net", APLICACION}) {
            rechazo(contexto("atlas", "").withPropertyValues("WELLMART_ATLAS_HOST=" + host), "WELLMART_ATLAS_HOST");
        }
    }

    @Test
    void rechazaOtroClusterOCuentaInclusoSiEsSrvConTls() {
        for (String uri : new String[]{ALTA, APLICACION.replace("ejemplo.", "otro.ejemplo."),
                APLICACION.replace("app:", "app_extra:"), "mongodb+srv://ejemplo.mongodb.net/wellmart",
                APLICACION.replace("app:", "alta:"), APLICACION + "?tls=false"}) {
            rechazo(contexto("atlas", "").withPropertyValues(HOST, "spring.mongodb.uri=" + uri), "MONGODB_ATLAS_URI");
        }
        for (String uri : new String[]{APLICACION, ALTA.replace("ejemplo.", "otro."),
                ALTA.replace("alta:", "app:"), ALTA + "&tlsInsecure=true"}) {
            rechazo(contexto("atlas,seed", uri).withPropertyValues(HOST), "MONGODB_ATLAS_ALTA_URI");
        }
    }

    @Test
    void rechazaAltaHeredadaDeDotenvEnProcesoNormalYEnSeedSiEsLocal() {
        String local = "mongodb://wellmart_alta@localhost:27017/wellmart";
        rechazo(contexto("atlas", local).withPropertyValues(HOST), "MONGODB_ATLAS_ALTA_URI");
        rechazo(contexto("atlas,seed", local).withPropertyValues(HOST), "MONGODB_ATLAS_ALTA_URI");
        rechazo(contexto("atlas", ALTA).withPropertyValues(HOST), "MONGODB_ATLAS_ALTA_URI");
        contexto("atlas", local).withPropertyValues(HOST, "MONGODB_ATLAS_ALTA_URI=")
                .run(ctx -> assertThat(ctx).hasNotFailed());
        contexto("atlas,seed", local).withPropertyValues(HOST, "MONGODB_ATLAS_ALTA_URI=" + ALTA)
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @Test
    void rechazaSobrescriturasDeLasPropiedadesDelCorte() {
        rechazo(contexto("atlas", "").withPropertyValues(HOST, "spring.mongodb.database=otra"), "base wellmart");
        rechazo(contexto("atlas", "").withPropertyValues(HOST, "spring.mongodb.username=administrador"),
                "spring.mongodb.username");
        rechazo(contexto("atlas", "").withPropertyValues(HOST, "spring.mongodb.ssl.enabled=false"), "ssl.enabled");
        rechazo(contexto("atlas", "").withPropertyValues(HOST, "wellmart.busqueda.modo-vector=local"), "modo-vector");
        rechazo(contexto("atlas", "").withPropertyValues(HOST, "wellmart.busqueda.modoVector=local"), "modo-vector");
    }

    private static void rechazo(ApplicationContextRunner prueba, String propiedad) {
        prueba.run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(propiedad).hasNoCause();
            assertThat(ctx.getStartupFailure().getMessage()).doesNotContain("marcador-privado", "mongodb+srv://",
                    "mongodb://", "ejemplo.mongodb.net");
        });
    }
}

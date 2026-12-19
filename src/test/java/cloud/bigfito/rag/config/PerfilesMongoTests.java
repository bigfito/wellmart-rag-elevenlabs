package cloud.bigfito.rag.config;

import java.nio.charset.StandardCharsets;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import cloud.bigfito.rag.config.memoria.MemoriaConfig;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ByteArrayResource;

import static org.assertj.core.api.Assertions.assertThat;

class PerfilesMongoTests {

    private static final String LOCAL = "mongodb://localhost:27017/wellmart?directConnection=true";
    private static final String CLAVE = AtlasDePrueba.clave();
    private static final String REMOTO = AtlasDePrueba.uri("wellmart_app", CLAVE);

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withInitializer(ctx -> {
                var fuentes = ctx.getEnvironment().getPropertySources();
                fuentes.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                fuentes.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                new ConfigDataApplicationContextInitializer().initialize(ctx);
            })
            .withUserConfiguration(ValidacionLocal.class, ValidacionAtlas.class)
            // Leer los YAML del JAR sin la configuración de laboratorio de src/test/resources/config.
            .withPropertyValues("spring.config.location=classpath:/", "WELLMART_ATLAS_HOST=ejemplo.mongodb.net",
                    "MONGODB_ATLAS_ALTA_URI=", "MONGODB_URI=" + LOCAL, "MONGODB_ALTA_URI=" + LOCAL);

    @Test
    void porOmisionUsaAtlasSinRecurrirAlLaboratorio() {
        contexto.withPropertyValues("MONGODB_ATLAS_URI=" + REMOTO)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    var env = ctx.getEnvironment();
                    assertThat(env.getActiveProfiles()).isEmpty();
                    assertThat(env.getDefaultProfiles()).containsExactly("atlas");
                    assertThat(env.getProperty("spring.mongodb.uri")).isEqualTo(REMOTO);
                    assertThat(env.getProperty("spring.mongodb.database")).isEqualTo("wellmart");
                    assertThat(env.getProperty("spring.mongodb.ssl.enabled")).isEqualTo("true");
                    assertThat(env.getProperty("wellmart.busqueda.modo-vector")).isEqualTo("atlas-auto-embed");
                    // Subfase B: el perfil atlas activa a la vez el modo de títulos y memorias y sus dos umbrales.
                    assertThat(env.getProperty("wellmart.memoria.modo-vector")).isEqualTo("atlas-auto-embed");
                    // YAML lee 0.70 como número: la propiedad llega como "0.7".
                    assertThat(env.getProperty("wellmart.historial.puntaje-minimo", Double.class)).isEqualTo(0.70);
                    assertThat(env.getProperty("wellmart.memoria-cliente.puntaje-minimo")).isEqualTo("0.68");
                });
        rechazar("MONGODB_ATLAS_URI", "MONGODB_ATLAS_URI=" + LOCAL);
        rechazar("MONGODB_ATLAS_URI", "MONGODB_ATLAS_URI=");
        rechazar("MONGODB_ATLAS_URI", "MONGODB_ATLAS_URI=${URI_AUSENTE_RF64}");
        rechazar("MONGODB_ATLAS_URI", "MONGODB_ATLAS_URI=" + REMOTO, "WELLMART_ATLAS_HOST=otro.mongodb.net");
        rechazar("MONGODB_ATLAS_PASSWORD", "MONGODB_ATLAS_URI=" + AtlasDePrueba.uri("wellmart_app", ""));
        rechazar("atlas o local", "spring.profiles.active=dev");
        rechazar("atlas o local", "spring.profiles.active=seed");
    }

    @Test
    void localExplicitoAdmitePuertoAlternativo() {
        contexto.withPropertyValues("spring.profiles.active=local", "MONGODB_URI=mongodb://127.0.0.1:27187/wellmart",
                        "MONGODB_ATLAS_URI=" + REMOTO)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getEnvironment().getProperty("wellmart.busqueda.modo-vector")).isEqualTo("local");
                    assertThat(ctx.getEnvironment().getProperty("spring.mongodb.uri")).contains("27187");
                });
    }

    @Test
    void atlasExplicitoResuelveLaPlantillaDeDotenvSinMezclarCredencialesLocales() {
        String claveCodificada = CLAVE + "%2B%40%3A%25";
        contexto.withPropertyValues("spring.profiles.active=atlas",
                "spring.config.additional-location=file:./.env.example[.properties]",
                "MONGODB_ATLAS_PASSWORD=" + claveCodificada).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            var env = ctx.getEnvironment();
            assertThat(env.matchesProfiles("local")).isFalse();
            assertThat(env.getProperty("spring.mongodb.uri")).isEqualTo(
                    AtlasDePrueba.uri("wellmart_app", claveCodificada) + "?authSource=admin&tls=true");
            assertThat(env.getProperty("wellmart.acceso.alta.uri")).isEmpty();
            assertThat(env.getProperty("spring.mongodb.ssl.enabled")).isEqualTo("true");
            assertThat(env.getProperty("wellmart.busqueda.modo-vector")).isEqualTo("atlas-auto-embed");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"local,atlas", "atlas,local", "local,seed,atlas"})
    void noMezclaPerfiles(String perfiles) {
        rechazar("excluyentes", "spring.profiles.active=" + perfiles);
    }

    @Test
    void localRechazaDestinoRemotoInclusoEnAlta() {
        rechazar("MONGODB_URI", "spring.profiles.active=local", "MONGODB_URI=" + REMOTO);
        rechazar("MONGODB_URI", "spring.profiles.active=local", "MONGODB_URI=mongodb://remoto.invalid/wellmart");
        rechazar("MONGODB_ALTA_URI", "spring.profiles.active=local,seed", "MONGODB_ALTA_URI=" + REMOTO);
        rechazar("modo-vector", "spring.profiles.active=local", "MONGODB_URI=" + LOCAL,
                "wellmart.busqueda.modo-vector=atlas-auto-embed");
    }

    @Test
    void localRechazaElModoAtlasDeTitulosYMemorias() {
        rechazar("wellmart.memoria.modo-vector=local", "spring.profiles.active=local", "MONGODB_URI=" + LOCAL,
                "wellmart.memoria.modo-vector=atlas-auto-embed");
        contexto.withPropertyValues("spring.profiles.active=local", "wellmart.memoria.modo-vector=local")
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "atlas-auto-embed"})
    void atlasArrancaConCualquierModoDeTitulosYMemorias(String modo) {
        contexto.withPropertyValues("MONGODB_ATLAS_URI=" + REMOTO, "wellmart.memoria.modo-vector=" + modo)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getEnvironment().getProperty("wellmart.memoria.modo-vector")).isEqualTo(modo);
                });
        contexto.withPropertyValues("spring.profiles.active=atlas", "MONGODB_ATLAS_URI=" + REMOTO,
                        "wellmart.memoria.modo-vector=" + modo)
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @Test
    void elModoDeTitulosYMemoriasSeEnlazaDesdeYaml() throws Exception {
        var yaml = new YamlPropertySourceLoader().load("memoria", new ByteArrayResource("""
                wellmart:
                  memoria:
                    modo-vector: atlas-auto-embed
                """.getBytes(StandardCharsets.UTF_8))).getFirst();
        var enlace = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ConfigurationPropertiesAutoConfiguration.class, ValidationAutoConfiguration.class))
                .withUserConfiguration(MemoriaConfig.class);

        enlace.withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(yaml)).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            MemoriaProperties propiedades = ctx.getBean(MemoriaProperties.class);
            assertThat(propiedades.modoVector()).isEqualTo(ModoVector.ATLAS_AUTO_EMBED);
            assertThat(propiedades.vectoresDeAtlas()).isTrue();
            assertThat(propiedades.compactarDesdeTurnos()).isEqualTo(20);
        });
        enlace.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(MemoriaProperties.class).modoVector()).isEqualTo(ModoVector.LOCAL);
        });
        enlace.withPropertyValues("wellmart.memoria.modo-vector=otro").run(ctx -> assertThat(ctx).hasFailed());
    }

    private void rechazar(String motivo, String... valores) {
        contexto.withPropertyValues(valores).run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).hasMessageContaining(motivo).hasNoCause();
            assertThat(ctx.getStartupFailure().getMessage())
                    .doesNotContain(CLAVE, "marcador-privado", "mongodb://", "mongodb+srv://");
        });
    }
}

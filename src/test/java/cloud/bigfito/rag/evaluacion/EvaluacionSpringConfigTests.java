package cloud.bigfito.rag.evaluacion;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** La configuración de evaluación solo se registra explícitamente, nunca por exploración. */
class EvaluacionSpringConfigTests {

    private static final String HOST = "prueba.example.mongodb.net";

    private static MockEnvironment entorno(String usuario, String host, String ruta) {
        var env = new MockEnvironment();
        env.setActiveProfiles("atlas");
        String uri = "mongodb+srv://" + usuario + ":" + "dato-ficticio" + "@" + host + ruta;
        return env.withProperty("RF41_ATLAS_HOST", HOST).withProperty("spring.mongodb.uri", uri);
    }

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(EvaluacionSpringConfig.class)
            .withBean(MongoTemplate.class, () -> mock(MongoTemplate.class));

    @Test
    void atlasRegistraSuClienteYRechazaLaCuentaOperativaAntesDeConectar() {
        var env = entorno("wellmart_app", HOST, "/?authSource=admin&tls=true");
        contexto.withInitializer(ctx -> ctx.setEnvironment(env))
                .run(ctx -> assertThat(ctx.getStartupFailure())
                        .hasRootCauseInstanceOf(IllegalStateException.class)
                        .hasRootCauseMessage("RF-41 en Atlas requiere la cuenta exclusiva wellmart_rf41 y su host de prueba."));
    }

    @Test
    void localDejaElClienteYLaFabricaEnManosDeBoot() {
        contexto.withPropertyValues("spring.profiles.active=local")
                .run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean(MongoClient.class)
                        .doesNotHaveBean(MongoDatabaseFactory.class));
    }

    @Test
    void laFabricaSeleccionaSoloLaBaseDeEnsayo() {
        var cliente = mock(MongoClient.class);
        var base = mock(MongoDatabase.class);
        when(cliente.getDatabase("wellmart_rf41")).thenReturn(base);
        var env = entorno("wellmart_rf41", HOST, "/?authSource=admin&tls=true");
        var fabrica = new EvaluacionSpringConfig().baseEvaluacionAtlas(cliente, env);
        assertThat(fabrica.getMongoDatabase()).isSameAs(base);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/wellmart?authSource=admin&tls=true", "/?authSource=admin&tls=false",
            "/?authSource=admin&tls=true&tlsInsecure=true", "/otra", "/mal%XX"})
    void rechazaDestinosAjenoOInseguroSinMostrarCredenciales(String ruta) {
        var env = entorno("wellmart_rf41", HOST, ruta);
        assertThatThrownBy(() -> EvaluacionSpringConfig.validarConexionDePrueba(env))
                .isInstanceOf(IllegalStateException.class).hasNoCause().hasMessageNotContaining("dato-ficticio");
    }

    @Test
    void rechazaCuentaOperativaHostDistintoYCambiosDeUsuario() {
        String ruta = "/?authSource=admin&tls=true";
        for (var env : java.util.List.of(entorno("wellmart_app", HOST, ruta),
                entorno("wellmart_rf41", "otro.mongodb.net", ruta),
                entorno("wellmart_rf41", HOST, ruta).withProperty("spring.mongodb.username", "wellmart_app"))) {
            assertThatThrownBy(() -> EvaluacionSpringConfig.validarConexionDePrueba(env))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void bloqueaLaBaseOperativaAntesDelPrimerTurnoYConservaElLaboratorio() {
        var env = new MockEnvironment();
        var template = mock(MongoTemplate.class);
        env.setActiveProfiles("local");
        EvaluacionSpringConfig.comprobarBase(env, template);
        verifyNoInteractions(template);
        env.setActiveProfiles("atlas");
        var db = mock(MongoDatabase.class);
        when(template.getDb()).thenReturn(db);
        when(db.getName()).thenReturn("wellmart", "wellmart_rf41");
        assertThatThrownBy(() -> EvaluacionSpringConfig.comprobarBase(env, template))
                .isInstanceOf(IllegalStateException.class);
        EvaluacionSpringConfig.comprobarBase(env, template);
    }

    @Test
    void noEsDescubiertaComoComponenteDeLaAplicacion() {
        assertThat(EvaluacionSpringConfig.class.isAnnotationPresent(Configuration.class)).isFalse();
        assertThat(EvaluacionSpringConfig.class.isAnnotationPresent(Component.class)).isFalse();
    }
}

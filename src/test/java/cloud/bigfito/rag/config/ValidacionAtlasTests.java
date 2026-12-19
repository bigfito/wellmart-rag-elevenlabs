package cloud.bigfito.rag.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Comprueba la validación de arranque con destinos ficticios, sin MongoDB ni DNS. */
class ValidacionAtlasTests {

    private static final String SRV = "mongodb+srv://ejemplo.mongodb.net";
    private static final String LOCAL = "mongodb://localhost:27017/wellmart?directConnection=true";
    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(ValidacionAtlas.class);

    @ParameterizedTest
    @ValueSource(strings = {
            "", LOCAL, "mongodb://ejemplo.mongodb.net/wellmart", "mongodb+srv://localhost/wellmart",
            "mongodb+srv://falsomongodb.net/", "mongodb+srv://ejemplo.mongodb.net.example.org/",
            SRV + ":27017/wellmart", SRV + "/otra", SRV + "/wellmart?directConnection=true",
            SRV + "/?TLS=false", SRV + "/?ssl=FALSE", SRV + "/?tls=true&tls=false",
            SRV + "/?retryWrites=true;directConnection=%74rue", SRV + "/?tlsInsecure=true",
            "mongodb+srv://marcador-privado%@ejemplo.mongodb.net/"
    })
    void rechazaDestinoInvalidoParaAplicacionYAltaSinExponerLaUri(String uri) {
        comprobarRechazo("atlas", uri, "", "MONGODB_ATLAS_URI");
        comprobarRechazo("atlas,seed", SRV, uri, "MONGODB_ATLAS_ALTA_URI");
    }

    private void comprobarRechazo(String perfiles, String app, String alta, String variable) {
        contexto.withPropertyValues("spring.profiles.active=" + perfiles,
                        "spring.mongodb.uri=" + app, "wellmart.acceso.alta.uri=" + alta)
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure()).isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining(variable).hasNoCause();
                    assertThat(ctx.getStartupFailure().getMessage())
                            .doesNotContain("marcador-privado", "mongodb+srv://", "mongodb://");
                });
    }

    @Test
    void rechazaVariableAusenteYBaseSobrescrita() {
        contexto.withPropertyValues("spring.profiles.active=atlas", "spring.mongodb.uri=${URI_AUSENTE_RF64}")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasMessageContaining("MONGODB_ATLAS_URI").hasNoCause());
        contexto.withPropertyValues("spring.profiles.active=atlas", "spring.mongodb.uri=" + SRV,
                        "spring.mongodb.database=otra")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasMessageContaining("base wellmart"));
    }

    @Test
    void admiteSrvConOSinBaseYValidaAltaSoloEnSeedConAtlas() {
        contexto.withPropertyValues("spring.profiles.active=atlas", "spring.mongodb.uri=" + SRV,
                        "wellmart.acceso.alta.uri=" + LOCAL)
                .run(ctx -> assertThat(ctx).hasNotFailed());
        contexto.withPropertyValues("spring.profiles.active=seed,atlas",
                        "spring.mongodb.uri=" + SRV + "/wellmart?retryWrites=true&w=majority",
                        "wellmart.acceso.alta.uri=" + SRV + "/?tls=true&directConnection=false")
                .run(ctx -> assertThat(ctx).hasNotFailed());
        contexto.withPropertyValues("spring.profiles.active=seed", "spring.mongodb.uri=" + LOCAL,
                        "wellmart.acceso.alta.uri=" + LOCAL)
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }
}

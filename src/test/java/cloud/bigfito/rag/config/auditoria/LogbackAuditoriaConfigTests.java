package cloud.bigfito.rag.config.auditoria;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.Appender;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy;
import ch.qos.logback.core.util.FileSize;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.ResultadoAuditoria;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/** Comprueba la configuración real de {@code logback-spring.xml}, sin arrancar los servicios de la aplicación. */
@SpringBootTest(classes = LogbackAuditoriaConfigTests.Vacia.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class LogbackAuditoriaConfigTests {

    @Configuration(proxyBeanMethods = false)
    static class Vacia {
    }

    private final Logger auditoria = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private final Logger raiz = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

    @Test
    void laBitacoraTieneSuArchivoYConsolaSinPasarAlLogPrincipal() {
        assertThat(auditoria.getLevel()).isEqualTo(Level.INFO);
        assertThat(auditoria.isAdditive()).isFalse();
        assertThat(auditoria.getAppender("AUDITORIA_FILE")).isInstanceOf(RollingFileAppender.class);
        assertThat(auditoria.getAppender("CONSOLE")).isSameAs(raiz.getAppender("CONSOLE")).isNotNull();
        assertThat(auditoria.getAppender("FILE")).isNull();
        assertThat(raiz.getAppender("AUDITORIA_FILE")).isNull();
    }

    @Test
    void laRotacionCumpleElContrato() {
        comprobar(auditoria.getAppender("AUDITORIA_FILE"), "auditoria-operativa.log", 14);
    }

    @Test
    void elLogPrincipalConservaSuConfiguracion() {
        comprobar(raiz.getAppender("FILE"), "rag-mongodb-atlas-11labs.log", 7);
        assertThat(((Logger) LoggerFactory.getLogger("cloud.bigfito.rag")).getLevel()).isNotNull();
    }

    @Test
    void cadaEventoOcupaUnaLineaDelArchivo() throws Exception {
        String marca = "prueba-" + UUID.randomUUID();
        new AuditoriaOperativaService().registrar(
                EventoAuditoria.PEDIDOS_LISTADOS, ResultadoAuditoria.OK, Map.of("referencia", marca));
        auditoria.info("directo {}\r\nevento=FALSO", marca);

        Path archivo = Path.of(((RollingFileAppender<?>) auditoria.getAppender("AUDITORIA_FILE")).getFile());
        List<String> lineas = Files.readAllLines(archivo, StandardCharsets.UTF_8);

        assertThat(lineas).filteredOn(linea -> linea.contains(marca)).hasSize(2)
                .allMatch(linea -> linea.matches("fecha=\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}-06:00 .*"))
                .first().asString().contains(" evento=PEDIDOS_LISTADOS categoria=PEDIDOS resultado=OK ");
        assertThat(lineas).noneMatch(linea -> linea.startsWith("evento=FALSO"));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "-, -, target/logs/auditoria-operativa.log",
            "'', target/logs/rag-mongodb-atlas-11labs.log, target/logs/auditoria-operativa.log",
            "-, /tmp/rag-mongodb-atlas-11labs.log, /tmp/auditoria-operativa.log",
            "-, app.log, auditoria-operativa.log",
            "/var/log/aud.log, /tmp/app.log, /var/log/aud.log"
    })
    void laRutaSigueAlLogPrincipalSalvoQueSeConfigure(String configurada, String principal, String esperada) {
        RutaArchivoAuditoria ruta = new RutaArchivoAuditoria();
        ruta.setConfigurada(configurada);
        ruta.setLogPrincipal(principal);

        assertThat(ruta.getPropertyValue()).isEqualTo(esperada);
    }

    private static void comprobar(Appender<ILoggingEvent> appender, String archivo, int dias) {
        assertThat(appender).isInstanceOf(RollingFileAppender.class);
        RollingFileAppender<ILoggingEvent> rotativo = (RollingFileAppender<ILoggingEvent>) appender;
        assertThat(rotativo.isStarted()).isTrue();
        assertThat(Path.of(rotativo.getFile())).endsWith(Path.of("target", "logs", archivo));
        assertThat(rotativo.getRollingPolicy()).isInstanceOf(SizeAndTimeBasedRollingPolicy.class);
        SizeAndTimeBasedRollingPolicy<?> politica = (SizeAndTimeBasedRollingPolicy<?>) rotativo.getRollingPolicy();
        assertThat(politica.getMaxHistory()).isEqualTo(dias);
        assertThat(tamano(politica, "maxFileSize")).isEqualTo(10L * FileSize.MB_COEFFICIENT);
        assertThat(tamano(politica, "totalSizeCap")).isEqualTo(100L * FileSize.MB_COEFFICIENT);
    }

    private static long tamano(SizeAndTimeBasedRollingPolicy<?> politica, String campo) {
        return ((FileSize) ReflectionTestUtils.getField(politica, campo)).getSize();
    }
}

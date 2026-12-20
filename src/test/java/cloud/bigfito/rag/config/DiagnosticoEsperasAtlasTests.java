package cloud.bigfito.rag.config;

import java.net.ConnectException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoSocketOpenException;
import com.mongodb.MongoSocketReadTimeoutException;
import com.mongodb.MongoSocketWriteTimeoutException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClients;
import com.mongodb.connection.ClusterId;
import com.mongodb.connection.ConnectionDescription;
import com.mongodb.connection.ServerId;
import com.mongodb.event.CommandFailedEvent;
import com.mongodb.event.ServerHeartbeatFailedEvent;
import com.mongodb.event.ServerHeartbeatSucceededEvent;
import com.mongodb.event.ServerMonitorListener;
import org.bson.BsonDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class DiagnosticoEsperasAtlasTests {

    private static final ServerAddress SERVIDOR = new ServerAddress("servidor-privado.invalid");
    private static final ConnectionDescription CONEXION =
            new ConnectionDescription(new ServerId(new ClusterId(), SERVIDOR));
    private static final long DURACION = TimeUnit.MILLISECONDS.toNanos(372);
    private static final String DATOS_PRIVADOS =
            "mongodb://usuario:contraseña-privada@servidor-privado.invalid/base\nmensaje-privado";

    private final Logger logger = (Logger) LoggerFactory.getLogger(DiagnosticoEsperasAtlas.class);
    private final ListAppender<ILoggingEvent> registros = new ListAppender<>();
    private long ahoraNanos;
    private final DiagnosticoEsperasAtlas diagnostico = new DiagnosticoEsperasAtlas(() -> ahoraNanos);

    @BeforeEach
    void capturar() {
        registros.start();
        logger.addAppender(registros);
    }

    @AfterEach
    void terminar() {
        logger.detachAppender(registros);
        registros.stop();
    }

    @Test
    void soloElPerfilAtlasInstalaAmbosObservadoresSinCambiarLosTiempos() {
        var contexto = new ApplicationContextRunner().withUserConfiguration(DiagnosticoEsperasAtlas.class);
        contexto.run(ctx -> assertThat(ctx).doesNotHaveBean(DiagnosticoEsperasAtlas.class));
        contexto.withPropertyValues("spring.profiles.active=atlas").run(ctx -> {
            var builder = MongoClientSettings.builder();
            new TiemposMongo().tiemposDelCliente(Duration.ofSeconds(10), Duration.ofSeconds(5),
                    Duration.ofSeconds(20)).customize(builder);
            var inicial = builder.build();
            var observador = ctx.getBean(MongoClientSettingsBuilderCustomizer.class);
            observador.customize(builder);
            var finalizado = builder.build();
            assertThat(finalizado.getCommandListeners()).containsExactly((DiagnosticoEsperasAtlas) observador);
            assertThat(finalizado.getServerSettings().getServerMonitorListeners())
                    .containsExactly((DiagnosticoEsperasAtlas) observador);
            assertThat(finalizado.getClusterSettings()).isEqualTo(inicial.getClusterSettings());
            assertThat(finalizado.getSocketSettings()).isEqualTo(inicial.getSocketSettings());
            assertThat(finalizado.getHeartbeatSocketSettings()).isEqualTo(inicial.getHeartbeatSocketSettings());
        });
    }

    @Test
    void atlasConservaAdvertenciasDelClusterYLosTiemposConfigurados() throws Exception {
        var atlas = new YamlPropertySourceLoader()
                .load("atlas", new ClassPathResource("application-atlas.yml")).getFirst();
        assertThat(atlas.getProperty("logging.level.org.mongodb.driver.cluster")).isEqualTo("WARN");
        assertThat(atlas.getProperty("wellmart.mongodb.seleccion-servidor")).isEqualTo("10s");
        assertThat(atlas.getProperty("wellmart.mongodb.conexion")).isEqualTo("5s");
        assertThat(atlas.getProperty("wellmart.mongodb.lectura")).isEqualTo("20s");
    }

    @Test
    void distingueComandoYMonitorSinIncluirDatosDelEventoNiDeLaCausa() {
        var espera = new MongoSocketReadTimeoutException("consulta-privada", SERVIDOR,
                new SocketTimeoutException("contraseña-privada"));
        diagnostico.commandFailed(comando("aggregate", new IllegalStateException("uri-privada", espera)));
        diagnostico.commandFailed(comando("nombre-privado\ntexto", espera));
        diagnostico.serverHeartbeatFailed(new ServerHeartbeatFailedEvent(
                CONEXION.getConnectionId(), DURACION, true, new SocketTimeoutException("mensaje-privado")));

        assertThat(registros.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                "RF-49 atlas espera agotada canal=comando operacion=aggregate duracionMs=372",
                "RF-49 atlas espera agotada canal=comando operacion=otro duracionMs=372",
                "RF-49 atlas espera agotada canal=monitor operacion=latido duracionMs=372");
        assertThat(registros.list).allSatisfy(evento -> assertThat(evento.getThrowableProxy()).isNull());
    }

    static Stream<Throwable> fallosDeApertura() {
        var apertura = new ConnectException(DATOS_PRIVADOS);
        var ciclo = new IllegalStateException(DATOS_PRIVADOS, apertura);
        apertura.initCause(ciclo);
        return Stream.of(new MongoSocketOpenException(DATOS_PRIVADOS, SERVIDOR),
                new ConnectException(DATOS_PRIVADOS),
                new IllegalStateException(DATOS_PRIVADOS, new MongoSocketOpenException(DATOS_PRIVADOS, SERVIDOR)),
                new IllegalStateException(DATOS_PRIVADOS, new ConnectException(DATOS_PRIVADOS)),
                ciclo);
    }

    @ParameterizedTest(name = "apertura {index}")
    @MethodSource("fallosDeApertura")
    void soloElMonitorAvisaDeLaAperturaSinExponerDatos(Throwable error) {
        diagnostico.commandFailed(comando("find", error));
        assertThat(registros.list).isEmpty();
        diagnostico.serverHeartbeatFailed(latidoFallido(error));

        assertThat(registros.list).singleElement().satisfies(evento -> {
            assertThat(evento.getLevel()).isEqualTo(Level.WARN);
            assertThat(evento.getFormattedMessage()).isEqualTo(
                    "atlas fallo=apertura_conexion canal=monitor operacion=latido duracionMs=372");
            assertThat(evento.getThrowableProxy()).isNull();
        });
    }

    @Test
    void elSilencioSeCuentaDesdeElAvisoAunqueElFalloSeRepita() {
        var fallo = latidoFallido(new MongoSocketOpenException(DATOS_PRIVADOS, SERVIDOR,
                new ConnectException(DATOS_PRIVADOS)));
        diagnostico.serverHeartbeatFailed(fallo);
        ahoraNanos = TimeUnit.MINUTES.toNanos(1) - 1;
        diagnostico.serverHeartbeatFailed(fallo);
        assertThat(registros.list).hasSize(1);
        ahoraNanos++;
        diagnostico.serverHeartbeatFailed(fallo);
        diagnostico.serverHeartbeatFailed(fallo);
        assertThat(registros.list).hasSize(2);
    }

    @Test
    void soloLaRecuperacionDelMismoNodoPermiteOtroAvisoInmediato() {
        var fallo = latidoFallido(new ConnectException(DATOS_PRIVADOS));
        var servidor = CONEXION.getConnectionId().getServerId();
        var otro = new ServerId(servidor.getClusterId(), new ServerAddress("otro.invalid"));
        diagnostico.serverHeartbeatFailed(fallo);
        diagnostico.serverHeartbeatSucceeded(latidoExitoso(otro));
        diagnostico.serverHeartbeatFailed(fallo);
        assertThat(registros.list).hasSize(1);

        diagnostico.serverHeartbeatSucceeded(latidoExitoso(servidor));
        diagnostico.serverHeartbeatFailed(fallo);
        assertThat(registros.list).hasSize(2);
    }

    static Stream<Throwable> esperasAgotadas() {
        return Stream.of(new SocketTimeoutException(DATOS_PRIVADOS), new MongoTimeoutException(DATOS_PRIVADOS),
                new MongoSocketReadTimeoutException(DATOS_PRIVADOS, SERVIDOR, new Exception()),
                new MongoSocketWriteTimeoutException(DATOS_PRIVADOS, SERVIDOR, new Exception()));
    }

    @ParameterizedTest(name = "espera {index}")
    @MethodSource("esperasAgotadas")
    void laEsperaAgotadaTienePrioridadInclusoDuranteElSilencio(Throwable espera) {
        diagnostico.serverHeartbeatFailed(latidoFallido(new ConnectException(DATOS_PRIVADOS)));
        registros.list.clear();
        var fallo = new MongoSocketOpenException(DATOS_PRIVADOS, SERVIDOR, espera);
        diagnostico.commandFailed(comando("find", fallo));
        diagnostico.serverHeartbeatFailed(latidoFallido(fallo));
        assertThat(registros.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                "RF-49 atlas espera agotada canal=comando operacion=find duracionMs=372",
                "RF-49 atlas espera agotada canal=monitor operacion=latido duracionMs=372");
        assertThat(registros.list).allSatisfy(evento -> assertThat(evento.getThrowableProxy()).isNull());
    }

    @Test
    void ignoraFallosSinEsperaAgotadaAunqueElMensajeDigaTimeout() {
        var otro = new IllegalStateException("SocketTimeoutException");
        diagnostico.commandFailed(comando("find", otro));
        diagnostico.serverHeartbeatFailed(new ServerHeartbeatFailedEvent(CONEXION.getConnectionId(), DURACION,
                false, otro));
        assertThat(registros.list).isEmpty();
    }

    @Test
    void unaConexionLocalSinRespuestaProduceUnAvisoDelMonitorSinEjecutarComandos() throws Exception {
        // El puerto acepta conexiones en la cola del sistema pero nunca responde al saludo del driver.
        try (var puerto = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            var recibido = new CountDownLatch(1);
            var local = new ServerAddress("127.0.0.1", puerto.getLocalPort());
            var builder = MongoClientSettings.builder()
                    .applyToClusterSettings(cluster -> cluster.hosts(List.of(local)))
                    .applyToSocketSettings(socket -> socket.connectTimeout(250, TimeUnit.MILLISECONDS));
            diagnostico.customize(builder);
            builder.applyToServerSettings(server -> server.addServerMonitorListener(new ServerMonitorListener() {
                @Override
                public void serverHeartbeatFailed(ServerHeartbeatFailedEvent evento) {
                    recibido.countDown();
                }
            }));
            try (var cliente = MongoClients.create(builder.build())) {
                assertThat(recibido.await(5, TimeUnit.SECONDS)).isTrue();
            }
            assertThat(registros.list).isNotEmpty().extracting(ILoggingEvent::getFormattedMessage)
                    .allMatch(mensaje -> mensaje.matches(
                            "RF-49 atlas espera agotada canal=monitor operacion=latido duracionMs=[1-9][0-9]*"));
        }
    }

    private static ServerHeartbeatFailedEvent latidoFallido(Throwable error) {
        return new ServerHeartbeatFailedEvent(CONEXION.getConnectionId(), DURACION, false, error);
    }

    private static ServerHeartbeatSucceededEvent latidoExitoso(ServerId servidor) {
        return new ServerHeartbeatSucceededEvent(new ConnectionDescription(servidor).getConnectionId(),
                new BsonDocument(), DURACION, false);
    }

    private static CommandFailedEvent comando(String nombre, Throwable error) {
        return new CommandFailedEvent(null, 1L, 1, CONEXION, "base-privada", nombre, DURACION, error);
    }
}

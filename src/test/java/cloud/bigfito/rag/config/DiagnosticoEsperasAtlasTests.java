package cloud.bigfito.rag.config;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoSocketReadTimeoutException;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClients;
import com.mongodb.connection.ClusterId;
import com.mongodb.connection.ConnectionDescription;
import com.mongodb.connection.ServerId;
import com.mongodb.event.CommandFailedEvent;
import com.mongodb.event.ServerHeartbeatFailedEvent;
import com.mongodb.event.ServerMonitorListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class DiagnosticoEsperasAtlasTests {

    private static final ServerAddress SERVIDOR = new ServerAddress("servidor-privado.invalid");
    private static final ConnectionDescription CONEXION =
            new ConnectionDescription(new ServerId(new ClusterId(), SERVIDOR));
    private static final long DURACION = TimeUnit.MILLISECONDS.toNanos(372);

    private final Logger logger = (Logger) LoggerFactory.getLogger(DiagnosticoEsperasAtlas.class);
    private final ListAppender<ILoggingEvent> registros = new ListAppender<>();
    private final DiagnosticoEsperasAtlas diagnostico = new DiagnosticoEsperasAtlas();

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

    private static CommandFailedEvent comando(String nombre, Throwable error) {
        return new CommandFailedEvent(null, 1L, 1, CONEXION, "base-privada", nombre, DURACION, error);
    }
}

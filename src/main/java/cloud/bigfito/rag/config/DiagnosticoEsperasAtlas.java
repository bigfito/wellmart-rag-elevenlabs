package cloud.bigfito.rag.config;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import com.mongodb.MongoClientSettings;
import com.mongodb.MongoSocketOpenException;
import com.mongodb.MongoSocketReadTimeoutException;
import com.mongodb.MongoSocketWriteTimeoutException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.connection.ServerId;
import com.mongodb.event.CommandFailedEvent;
import com.mongodb.event.CommandListener;
import com.mongodb.event.ServerHeartbeatFailedEvent;
import com.mongodb.event.ServerHeartbeatSucceededEvent;
import com.mongodb.event.ServerMonitorListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Distingue las esperas de comandos y latidos y limita los avisos de apertura del monitor.
 * Nunca registra la excepción, el servidor, el documento ni nombres arbitrarios del evento.
 */
@Component
@Profile("atlas")
final class DiagnosticoEsperasAtlas implements MongoClientSettingsBuilderCustomizer, CommandListener,
        ServerMonitorListener {

    private static final Logger log = LoggerFactory.getLogger(DiagnosticoEsperasAtlas.class);
    private static final long SILENCIO_NANOS = TimeUnit.MINUTES.toNanos(1);

    private enum Fallo { ESPERA_AGOTADA, APERTURA, OTRO }

    private final LongSupplier relojNanos;
    private final Map<ServerId, Long> avisosApertura = new HashMap<>();

    DiagnosticoEsperasAtlas() {
        this(System::nanoTime);
    }

    DiagnosticoEsperasAtlas(LongSupplier relojNanos) {
        this.relojNanos = relojNanos;
    }

    @Override
    public void customize(MongoClientSettings.Builder builder) {
        builder.addCommandListener(this)
                .applyToServerSettings(server -> server.addServerMonitorListener(this));
    }

    @Override
    public void commandFailed(CommandFailedEvent evento) {
        if (clasificar(evento.getThrowable()) == Fallo.ESPERA_AGOTADA) {
            String operacion = switch (evento.getCommandName()) {
                case "find", "aggregate", "getMore", "insert", "update", "delete", "findAndModify",
                     "commitTransaction", "abortTransaction", "distinct", "count" -> evento.getCommandName();
                case null, default -> "otro";
            };
            registrar("comando", operacion, evento.getElapsedTime(TimeUnit.MILLISECONDS));
        }
    }

    @Override
    public void serverHeartbeatFailed(ServerHeartbeatFailedEvent evento) {
        Fallo fallo = clasificar(evento.getThrowable());
        if (fallo == Fallo.ESPERA_AGOTADA) {
            registrar("monitor", "latido", evento.getElapsedTime(TimeUnit.MILLISECONDS));
        } else if (fallo == Fallo.APERTURA && correspondeAvisar(evento.getConnectionId().getServerId())) {
            log.warn("atlas fallo=apertura_conexion canal=monitor operacion=latido duracionMs={}",
                    evento.getElapsedTime(TimeUnit.MILLISECONDS));
        }
    }

    @Override
    public synchronized void serverHeartbeatSucceeded(ServerHeartbeatSucceededEvent evento) {
        avisosApertura.remove(evento.getConnectionId().getServerId());
    }

    // Cada nodo tiene su propio monitor. Un latido sano de otro nodo no debe levantar el silencio.
    private synchronized boolean correspondeAvisar(ServerId servidor) {
        long ahora = relojNanos.getAsLong();
        // También descarta los nodos retirados de la topología que nunca volvieron a responder.
        avisosApertura.values().removeIf(ultimo -> ahora - ultimo >= SILENCIO_NANOS);
        return avisosApertura.putIfAbsent(servidor, ahora) == null;
    }

    private static Fallo clasificar(Throwable causa) {
        Fallo fallo = Fallo.OTRO;
        // Evita bloquear un hilo del driver si la cadena de causas es cíclica.
        for (int nivel = 0; causa != null && nivel < 16; nivel++, causa = causa.getCause()) {
            if (causa instanceof SocketTimeoutException || causa instanceof MongoTimeoutException
                    || causa instanceof MongoSocketReadTimeoutException || causa instanceof MongoSocketWriteTimeoutException) {
                return Fallo.ESPERA_AGOTADA;
            }
            if (causa instanceof MongoSocketOpenException || causa instanceof ConnectException) {
                // RF-49 tiene prioridad si la apertura envuelve una espera agotada.
                fallo = Fallo.APERTURA;
            }
        }
        return fallo;
    }

    private static void registrar(String canal, String operacion, long duracionMs) {
        log.warn("RF-49 atlas espera agotada canal={} operacion={} duracionMs={}", canal, operacion, duracionMs);
    }
}

package cloud.bigfito.rag.config;

import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

import com.mongodb.MongoClientSettings;
import com.mongodb.MongoSocketReadTimeoutException;
import com.mongodb.MongoSocketWriteTimeoutException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.event.CommandFailedEvent;
import com.mongodb.event.CommandListener;
import com.mongodb.event.ServerHeartbeatFailedEvent;
import com.mongodb.event.ServerMonitorListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Distingue las esperas de un comando de las del monitor de topología del cliente de Spring.
 * Nunca registra la excepción, el servidor, el documento ni nombres arbitrarios del evento.
 */
@Component
@Profile("atlas")
final class DiagnosticoEsperasAtlas implements MongoClientSettingsBuilderCustomizer, CommandListener,
        ServerMonitorListener {

    private static final Logger log = LoggerFactory.getLogger(DiagnosticoEsperasAtlas.class);

    @Override
    public void customize(MongoClientSettings.Builder builder) {
        builder.addCommandListener(this)
                .applyToServerSettings(server -> server.addServerMonitorListener(this));
    }

    @Override
    public void commandFailed(CommandFailedEvent evento) {
        if (esEsperaAgotada(evento.getThrowable())) {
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
        if (esEsperaAgotada(evento.getThrowable())) {
            registrar("monitor", "latido", evento.getElapsedTime(TimeUnit.MILLISECONDS));
        }
    }

    private static boolean esEsperaAgotada(Throwable causa) {
        // Evita bloquear un hilo del driver si la cadena de causas es cíclica.
        for (int nivel = 0; causa != null && nivel < 16; nivel++, causa = causa.getCause()) {
            if (causa instanceof SocketTimeoutException || causa instanceof MongoTimeoutException
                    || causa instanceof MongoSocketReadTimeoutException || causa instanceof MongoSocketWriteTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static void registrar(String canal, String operacion, long duracionMs) {
        log.warn("RF-49 atlas espera agotada canal={} operacion={} duracionMs={}", canal, operacion, duracionMs);
    }
}

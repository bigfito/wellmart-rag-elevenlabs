package cloud.bigfito.rag.service.acceso;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import cloud.bigfito.rag.config.acceso.AccesoProperties;
import cloud.bigfito.rag.model.acceso.NormalizadorOperador;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Control en memoria del límite de intentos fallidos de inicio de sesión en dos niveles (RF-39):
 * <ul>
 *   <li><b>Bloqueo principal por pareja {@code (usuario normalizado + IP)}:</b> tras {@code maximo}
 *       (5) fallos seguidos, bloquea esa pareja durante {@code bloqueo} (15 minutos), rechazando
 *       incluso la contraseña correcta. Un acceso válido reinicia únicamente esa pareja. Los
 *       usuarios inexistentes se cuentan igual.</li>
 *   <li><b>Bloqueo secundario por {@code IP}:</b> tras {@code maximoPorIp} (20) fallos desde una
 *       misma IP dentro de {@code ventanaPorIp} (15 minutos), bloquea toda la IP durante
 *       {@code bloqueo} (15 minutos). Un acceso válido no reinicia este contador.</li>
 * </ul>
 * Ambas estructuras en memoria están acotadas por {@code capacidadMaxima} con purga de entradas
 * vencidas y desalojo LRU.
 */
@Service
public class ControlIntentosAccesoService {

    private static final Logger log = LoggerFactory.getLogger(ControlIntentosAccesoService.class);

    private final int maximoPorPareja;
    private final Duration duracionBloqueo;
    private final int maximoPorIp;
    private final Duration ventanaPorIp;
    private final int capacidadMaxima;
    private final Clock clock;

    private final LinkedHashMap<ParejaUsuarioIp, RegistroPareja> porPareja;
    private final LinkedHashMap<String, RegistroVentanaIp> porIp;

    @Autowired
    public ControlIntentosAccesoService(
            AccesoProperties properties,
            ObjectProvider<Clock> clockProvider
    ) {
        this(properties, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    public ControlIntentosAccesoService(AccesoProperties properties, Clock clock) {
        this.maximoPorPareja = properties.intentos().maximo();
        this.duracionBloqueo = properties.intentos().bloqueo();
        this.maximoPorIp = properties.intentos().maximoPorIp();
        this.ventanaPorIp = properties.intentos().ventanaPorIp();
        this.capacidadMaxima = properties.intentos().capacidadMaxima();
        this.clock = clock;
        this.porPareja = crearMapaAcotado(this.capacidadMaxima);
        this.porIp = crearMapaAcotado(this.capacidadMaxima);
    }

    /**
     * Indica si la pareja {@code (usuario normalizado + IP)} o la dirección {@code IP}
     * tienen un bloqueo temporal activo en este instante.
     */
    public synchronized boolean estaBloqueado(String usernameCrudo, String ipCruda) {
        Instant ahora = Instant.now(clock);
        String username = NormalizadorOperador.normalizarUsername(usernameCrudo);
        String ip = normalizarIp(ipCruda);

        boolean parejaBloqueada = tieneBloqueoParejaVigente(new ParejaUsuarioIp(username, ip), ahora);
        boolean ipBloqueada = !ip.isEmpty() && tieneBloqueoIpVigente(ip, ahora);
        return parejaBloqueada || ipBloqueada;
    }

    /**
     * Registra un intento fallido tanto en la pareja {@code (usuario normalizado + IP)}
     * como en la ventana secundaria de la dirección {@code IP}.
     *
     * @return {@code true} si con este fallo quedó bloqueada la pareja o la IP
     */
    public synchronized boolean registrarFallo(String usernameCrudo, String ipCruda) {
        Instant ahora = Instant.now(clock);
        String username = NormalizadorOperador.normalizarUsername(usernameCrudo);
        String ip = normalizarIp(ipCruda);

        boolean bloqueoPareja = incrementarFallosPareja(new ParejaUsuarioIp(username, ip), ahora);
        boolean bloqueoIp = !ip.isEmpty() && incrementarFallosIp(ip, ahora);

        if (bloqueoPareja || bloqueoIp) {
            log.warn(
                    "Bloqueo temporal de acceso activado por {} minutos (bloqueoPareja={}, bloqueoIp={}, ip={}).",
                    duracionBloqueo.toMinutes(),
                    bloqueoPareja,
                    bloqueoIp,
                    ip
            );
        }
        return bloqueoPareja || bloqueoIp;
    }

    /**
     * Reinicia el contador de fallos de la pareja {@code (usuario normalizado + IP)} tras un acceso válido,
     * sin reiniciar el contador secundario acumulado de la dirección {@code IP}.
     */
    public synchronized void registrarExito(String usernameCrudo, String ipCruda) {
        String username = NormalizadorOperador.normalizarUsername(usernameCrudo);
        String ip = normalizarIp(ipCruda);
        porPareja.remove(new ParejaUsuarioIp(username, ip));
    }

    /** Cantidad actual de parejas {@code (usuario + IP)} retenidas en memoria. */
    public synchronized int cantidadParejasEnMemoria() {
        return porPareja.size();
    }

    /** Cantidad actual de direcciones IP retenidas en memoria. */
    public synchronized int cantidadIpsEnMemoria() {
        return porIp.size();
    }

    private boolean tieneBloqueoParejaVigente(ParejaUsuarioIp pareja, Instant ahora) {
        RegistroPareja registro = porPareja.get(pareja);
        if (registro == null) {
            return false;
        }
        if (haCaducadoPareja(registro, ahora)) {
            porPareja.remove(pareja);
            return false;
        }
        return registro.bloqueadoHasta() != null && ahora.isBefore(registro.bloqueadoHasta());
    }

    private boolean tieneBloqueoIpVigente(String ip, Instant ahora) {
        RegistroVentanaIp registro = porIp.get(ip);
        if (registro == null) {
            return false;
        }
        if (registro.bloqueadoHasta != null) {
            if (ahora.isBefore(registro.bloqueadoHasta)) {
                return true;
            }
            porIp.remove(ip);
            return false;
        }
        descartarFallosFueraDeVentana(registro.marcasFallos, ahora);
        if (registro.marcasFallos.isEmpty()) {
            porIp.remove(ip);
        }
        return false;
    }

    private boolean incrementarFallosPareja(ParejaUsuarioIp pareja, Instant ahora) {
        RegistroPareja previo = porPareja.get(pareja);
        if (previo != null && haCaducadoPareja(previo, ahora)) {
            porPareja.remove(pareja);
            previo = null;
        }
        if (previo != null && previo.bloqueadoHasta() != null && ahora.isBefore(previo.bloqueadoHasta())) {
            return true;
        }
        if (previo == null && porPareja.size() >= capacidadMaxima) {
            purgarParejasCaducadas(ahora);
        }

        int nuevoConteo = (previo == null ? 0 : previo.fallos()) + 1;
        Instant bloqueadoHasta = nuevoConteo >= maximoPorPareja ? ahora.plus(duracionBloqueo) : null;
        porPareja.put(pareja, new RegistroPareja(nuevoConteo, ahora, bloqueadoHasta));
        return bloqueadoHasta != null;
    }

    private boolean incrementarFallosIp(String ip, Instant ahora) {
        RegistroVentanaIp registro = porIp.get(ip);
        if (registro != null && registro.bloqueadoHasta != null) {
            if (ahora.isBefore(registro.bloqueadoHasta)) {
                return true;
            }
            porIp.remove(ip);
            registro = null;
        }

        if (registro == null) {
            if (porIp.size() >= capacidadMaxima) {
                purgarIpsCaducadas(ahora);
            }
            registro = new RegistroVentanaIp(new ArrayDeque<>(Math.min(maximoPorIp, 32)), null);
        } else {
            descartarFallosFueraDeVentana(registro.marcasFallos, ahora);
        }

        registro.marcasFallos.addLast(ahora);
        if (registro.marcasFallos.size() >= maximoPorIp) {
            registro.bloqueadoHasta = ahora.plus(duracionBloqueo);
            registro.marcasFallos.clear();
        }
        porIp.put(ip, registro);
        return registro.bloqueadoHasta != null;
    }

    private void descartarFallosFueraDeVentana(Deque<Instant> marcas, Instant ahora) {
        Instant corte = ahora.minus(ventanaPorIp);
        while (!marcas.isEmpty() && !marcas.peekFirst().isAfter(corte)) {
            marcas.removeFirst();
        }
    }

    private boolean haCaducadoPareja(RegistroPareja registro, Instant ahora) {
        if (registro.bloqueadoHasta() != null) {
            return !ahora.isBefore(registro.bloqueadoHasta());
        }
        return !ahora.isBefore(registro.ultimoFallo().plus(duracionBloqueo));
    }

    private boolean haCaducadoIp(RegistroVentanaIp registro, Instant ahora) {
        if (registro.bloqueadoHasta != null) {
            return !ahora.isBefore(registro.bloqueadoHasta);
        }
        descartarFallosFueraDeVentana(registro.marcasFallos, ahora);
        return registro.marcasFallos.isEmpty();
    }

    private void purgarParejasCaducadas(Instant ahora) {
        Iterator<Map.Entry<ParejaUsuarioIp, RegistroPareja>> it = porPareja.entrySet().iterator();
        while (it.hasNext()) {
            if (haCaducadoPareja(it.next().getValue(), ahora)) {
                it.remove();
            }
        }
    }

    private void purgarIpsCaducadas(Instant ahora) {
        Iterator<Map.Entry<String, RegistroVentanaIp>> it = porIp.entrySet().iterator();
        while (it.hasNext()) {
            if (haCaducadoIp(it.next().getValue(), ahora)) {
                it.remove();
            }
        }
    }

    private static String normalizarIp(String ip) {
        return ip == null ? "" : ip.trim();
    }

    private static <K, V> LinkedHashMap<K, V> crearMapaAcotado(int capacidadMaxima) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > capacidadMaxima;
            }
        };
    }

    private record ParejaUsuarioIp(String username, String ip) {
    }

    private record RegistroPareja(int fallos, Instant ultimoFallo, Instant bloqueadoHasta) {
    }

    private static final class RegistroVentanaIp {
        private final Deque<Instant> marcasFallos;
        private Instant bloqueadoHasta;

        private RegistroVentanaIp(Deque<Instant> marcasFallos, Instant bloqueadoHasta) {
            this.marcasFallos = marcasFallos;
            this.bloqueadoHasta = bloqueadoHasta;
        }
    }
}

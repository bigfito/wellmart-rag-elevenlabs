package cloud.bigfito.rag.service.voz;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** Bandeja en memoria para revisión humana. Solo admite resúmenes que superen el filtro de privacidad. */
@Service
public final class PropuestasVozService {
    private record Titular(String operador, Long clienteId) {}

    public record Propuesta(String id, String resumen) {
        @Override
        public String toString() {
            return "Propuesta[id=" + id + ", resumen=***]";
        }
    }

    private final @Nullable MemoriaClienteService memoria;
    private final Map<Titular, Map<String, Propuesta>> pendientes = new HashMap<>();

    public PropuestasVozService(@Nullable MemoriaClienteService memoria) {
        this.memoria = memoria;
    }

    /** La validación puede consultar el repositorio, así que se hace fuera del bloqueo de la bandeja. */
    public Optional<Propuesta> proponer(String operador, Long clienteId, String resumen) {
        String limpio = resumen.strip();
        if (memoria == null || limpio.isEmpty() || memoria.motivoDeRechazoDelResumen(clienteId, limpio).isPresent()) {
            return Optional.empty();
        }
        var propuesta = new Propuesta(UUID.randomUUID().toString(), limpio);
        synchronized (this) {
            pendientes.computeIfAbsent(new Titular(operador, clienteId), clave -> new LinkedHashMap<>())
                    .put(propuesta.id(), propuesta);
        }
        return Optional.of(propuesta);
    }

    public synchronized List<Propuesta> consultar(String operador, Long clienteId) {
        var bandeja = pendientes.get(new Titular(operador, clienteId));
        return bandeja == null ? List.of() : List.copyOf(bandeja.values());
    }

    /** Retira una propuesta del titular para revisión o descarte, sin persistirla. */
    public synchronized Optional<Propuesta> consumir(String operador, Long clienteId, String propuestaId) {
        var titular = new Titular(operador, clienteId);
        var bandeja = pendientes.get(titular);
        if (bandeja == null) {
            return Optional.empty();
        }
        var retirada = bandeja.remove(propuestaId);
        if (bandeja.isEmpty()) {
            pendientes.remove(titular);
        }
        return Optional.ofNullable(retirada);
    }
}

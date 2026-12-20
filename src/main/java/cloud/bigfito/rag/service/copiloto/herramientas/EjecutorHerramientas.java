package cloud.bigfito.rag.service.copiloto.herramientas;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.service.actividad.ActividadTurno;
import cloud.bigfito.rag.service.actividad.NotificadorActividad;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/** Contexto, límite y degradación común de las herramientas transaccionales. */
@Component
public class EjecutorHerramientas {

    private static final Logger log = LoggerFactory.getLogger(EjecutorHerramientas.class);
    private static final String IDIOMA = "wellmart.idioma";
    private static final String CLIENTE_ID = "wellmart.clienteId";
    private static final String CONTADOR = "wellmart.contadorHerramientas";
    private static final String REGISTRO = "wellmart.registroHerramientas";

    private final int maximo;

    public EjecutorHerramientas(@Value("${wellmart.copiloto.maximo-herramientas:3}") int maximo) {
        this.maximo = Math.max(1, maximo);
    }

    public int maximo() {
        return maximo;
    }

    /** Crea el contexto de un turno; el ID proviene del servidor, nunca del modelo. */
    public ToolContext nuevoContexto(Long clienteId, RegistroHerramientas registro) {
        Map<String, Object> valores = new HashMap<>();
        if (clienteId != null) {
            valores.put(CLIENTE_ID, clienteId);
        }
        valores.put(IDIOMA, Mensajes.idioma());
        valores.put(CONTADOR, new ContadorHerramientas(maximo));
        valores.put(REGISTRO, registro);
        return new ToolContext(valores);
    }

    public Long clienteId(ToolContext contexto) {
        return contexto.getContext().get(CLIENTE_ID) instanceof Long id ? id : null;
    }

    ResultadoHerramienta pedidoSinCliente(ToolContext contexto) {
        registro(contexto).marcarSinCliente();
        return Mensajes.conIdioma(idioma(contexto), ResultadoHerramienta::sinCliente);
    }

    public ResultadoHerramienta ejecutar(
            ToolContext contexto,
            String nombre,
            Supplier<ResultadoHerramienta> consulta
    ) {
        return Mensajes.conIdioma(idioma(contexto), () -> ejecutarEnIdioma(contexto, nombre, consulta));
    }

    private static java.util.Locale idioma(ToolContext contexto) {
        return contexto.getContext().get(IDIOMA) instanceof java.util.Locale locale ? locale : Mensajes.idioma();
    }

    private ResultadoHerramienta ejecutarEnIdioma(ToolContext contexto, String nombre,
            Supplier<ResultadoHerramienta> consulta) {
        if (ActividadTurno.actual().cancelado()) {
            return ResultadoHerramienta.error();
        }
        ContadorHerramientas contador = (ContadorHerramientas) contexto.getContext().get(CONTADOR);
        if (contador == null || !contador.intentar()) {
            return ResultadoHerramienta.limite(maximo);
        }
        NotificadorActividad actividad = ActividadTurno.actual();
        actividad.iniciar("order_tool", "Consultando pedidos o productos");
        try {
            ResultadoHerramienta resultado = consulta.get();
            if ("ERROR".equals(resultado.estado())) {
                registro(contexto).registrarFallo(nombre);
                actividad.fallar("order_tool", "No se pudo consultar pedidos o productos");
            } else {
                registro(contexto).registrarLlamada(nombre, resultado);
                actividad.completar("order_tool", "Pedidos o productos consultados");
            }
            return resultado;
        } catch (DataAccessException ex) {
            registro(contexto).registrarFallo(nombre);
            actividad.fallar("order_tool", "No se pudo consultar pedidos o productos");
            log.error("Fallo controlado en herramienta {}: {}", nombre, ex.getMessage());
            return ResultadoHerramienta.error();
        }
    }

    public void registrar(ToolContext contexto, String referencia, Object datos) {
        registro(contexto).registrar(referencia, datos);
    }

    private RegistroHerramientas registro(ToolContext contexto) {
        return (RegistroHerramientas) contexto.getContext().get(REGISTRO);
    }
}

package cloud.bigfito.rag.service.copiloto.herramientas;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Resultados realmente obtenidos en el turno para validar citas DATO en RF-08. */
public final class RegistroHerramientas {

    private final ZoneId zonaHoraria;
    private final Map<String, String> resultados = new LinkedHashMap<>();
    private final List<String> llamadas = new ArrayList<>();
    private boolean pedidoSinCoincidencia;
    private boolean falloDetallePedido;

    /** Conserva la zona de México cuando el llamador de prueba no trae otra. */
    public RegistroHerramientas() {
        this(ZoneId.of("America/Mexico_City"));
    }

    public RegistroHerramientas(ZoneId zonaHoraria) {
        this.zonaHoraria = zonaHoraria;
    }

    public void registrar(String referencia, Object datos) {
        if (referencia != null && datos != null) {
            resultados.put(referencia, String.valueOf(FormateadorDatosHerramienta.paraModelo(datos, zonaHoraria)));
        }
    }

    void registrarLlamada(String nombre, ResultadoHerramienta resultado) {
        llamadas.add(nombre);
        if (PedidoHerramientas.DETALLE_PEDIDO.equals(nombre) && "NO_ENCONTRADO".equals(resultado.estado())) {
            pedidoSinCoincidencia = true;
        }
    }

    public void registrarFallo(String nombre) {
        llamadas.add("fallo:" + nombre);
        if (PedidoHerramientas.DETALLE_PEDIDO.equals(nombre)) {
            falloDetallePedido = true;
        }
    }

    /** Un folio ajeno y uno inexistente producen la misma señal sin guardar el folio. */
    public boolean pedidoSinCoincidencia() {
        return pedidoSinCoincidencia;
    }

    /** Se distingue el fallo de la consulta filtrada que terminó sin coincidencias. */
    public boolean falloDetallePedido() {
        return falloDetallePedido;
    }

    public Map<String, String> resultados() {
        return Map.copyOf(resultados);
    }

    public List<String> llamadas() {
        return List.copyOf(llamadas);
    }
}

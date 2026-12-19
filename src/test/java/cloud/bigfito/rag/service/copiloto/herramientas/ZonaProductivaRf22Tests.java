package cloud.bigfito.rag.service.copiloto.herramientas;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.FormateadorMarcaWellmart;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * RF-22. Pedido, chat, herramienta y respaldo deben mostrar el mismo instante
 * en la zona efectiva. En D0 la herramienta y el respaldo ignoraban esa zona.
 */
@ExtendWith(MockitoExtension.class)
class ZonaProductivaRf22Tests {

    private static final Instant INSTANTE = Instant.parse("2026-12-11T05:30:00Z");
    private static final OffsetDateTime FECHA = OffsetDateTime.parse("2026-12-11T05:30:00Z");
    private static final ZoneId NUEVA_YORK = ZoneId.of("America/New_York");
    private static final String VISIBLE = "11 dic 2026, 00:30:00 EST (UTC\u221205:00)";

    @Mock
    private CopilotoPedidoRepository repository;

    @Test
    void pedidoChatHerramientaYRespaldoCoinciden() {
        String pedido = FormateadorMarcaWellmart.formatearInstante(FECHA, NUEVA_YORK);
        String chat = VistaTurno.desde(respuesta(), NUEVA_YORK).instanteFormateado();

        EjecutorHerramientas ejecutor = new EjecutorHerramientas(3);
        PedidoHerramientas herramientas = new PedidoHerramientas(repository, ejecutor, NUEVA_YORK);
        RegistroHerramientas registro = new RegistroHerramientas(NUEVA_YORK);
        when(repository.pedidoPorFolio("WM-0010", 1L)).thenReturn(Optional.of(detalle()));
        ToolContext contexto = ejecutor.nuevoContexto(1L, registro);

        ResultadoHerramienta resultado = herramientas.detallePedido("WM-0010", contexto);

        assertThat(pedido).isEqualTo(VISIBLE);
        assertThat(chat).isEqualTo(VISIBLE);
        assertThat(((Map<?, ?>) resultado.datos()).get("fechaOrden")).isEqualTo(VISIBLE);
        assertThat(registro.resultados().get("pedido:WM-0010")).contains(VISIBLE);
    }

    private static RespuestaCopiloto respuesta() {
        return new RespuestaCopiloto(
                EstadoRespuestaCopiloto.SIN_INFORMACION,
                "hora",
                TipoBusqueda.HIBRIDA,
                INSTANTE,
                List.of(), List.of(), List.of(),
                "Sin fuentes para esta consulta.",
                null,
                List.of(), List.of(),
                new ResultadosBusqueda("hora", TipoBusqueda.HIBRIDA, List.of(), List.of())
        );
    }

    private static PedidoDetalle detalle() {
        return new PedidoDetalle(
                "WM-0010", 1L, "enviado", "web", "MX", "MXN", "domicilio",
                FECHA, "STORE-1", "Wellmart Centro", "CDMX",
                new BigDecimal("1200.00"), new BigDecimal("0.00"), new BigDecimal("50.00"),
                new BigDecimal("1250.00"), null, "pagado", "Paquetería Demo", "CE-00042",
                null, null, null, 0L, 0L, new BigDecimal("0.00")
        );
    }

}

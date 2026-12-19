package cloud.bigfito.rag.model.conversacion.rastro;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConstructorRastroTests {

    private static final Instant HORA = Instant.parse("2026-12-10T18:00:00Z");

    @Test
    @DisplayName("los pasos del evento se ven con sus tres estados")
    void losPasosDelEventoSeVenConSusTresEstados() {
        VistaRastro rastro = ConstructorRastro.desde("t1", List.of(evento("t1", Map.of(
                "steps", List.of(
                        Map.of("step", "knowledge_search", "at", HORA.toString(), "status", "ok"),
                        Map.of("step", "short_term_memory", "at", HORA.toString(), "status", "empty"),
                        Map.of("step", "answer", "at", HORA.plusSeconds(2).toString(), "status", "error", "detail", "Pedido WM-0016")
                )
        ), null)));

        assertThat(rastro.pasos()).extracting(VistaPaso::nombreVisible)
                .contains("Búsqueda de conocimiento", "Memoria de corto plazo", "Respuesta");
        assertThat(rastro.pasos()).extracting(VistaPaso::estado)
                .contains(EstadoPaso.OK, EstadoPaso.VACIO, EstadoPaso.ERROR);
        assertThat(rastro.pasos().get(2).detalle()).contains("WM-••16").doesNotContain("WM-0016");
        assertThat(rastro.textoDuracion()).isEqualTo("2.0 s");
    }

    @Test
    @DisplayName("el rastro muestra «detalle del pedido» en el detalle de order_tool")
    void elRastroMuestraDetalleDelPedidoEnElDetalleDeOrderTool() {
        VistaRastro rastro = ConstructorRastro.desde("t1", List.of(evento("t1", Map.of(
                "steps", List.of(
                        Map.of("step", "order_tool", "at", HORA.toString(), "status", "ok",
                                "detail", "Herramientas consultadas: detalle_pedido")
                )
        ), null)));

        assertThat(rastro.pasos()).singleElement().satisfies(paso -> {
            assertThat(paso.nombreVisible()).isEqualTo("Consulta de pedido");
            assertThat(paso.detalle()).isEqualTo("Herramientas consultadas: detalle del pedido");
        });
    }

    @Test
    @DisplayName("la híbrida conserva la posición de cada búsqueda")
    void laHibridaConservaLaPosicionDeCadaBusqueda() {
        VistaRastro rastro = ConstructorRastro.desde("t1", List.of(evento("t1", Map.of(
                "retrieved", List.of(Map.of("id", "POL-ENVI-004#1", "collection", "policy", "rank_text", 1, "rank_semantic", 2)),
                "sources", List.of("POL-ENVI-004#1")
        ), null)));

        assertThat(rastro.fuentesConsultadas()).hasSize(1);
        assertThat(rastro.fuentesConsultadas().getFirst().etiqueta()).isEqualTo("POL-ENVI-004, sección 1");
        assertThat(rastro.fuentesCitadas().getFirst().origen()).isEqualTo("Texto y semántica");
    }

    @Test
    @DisplayName("un error y un escalamiento se muestran, y las memorias solo si existen")
    void unErrorYUnEscalamientoSeMuestran() {
        VistaRastro conDatos = ConstructorRastro.desde("t1", List.of(evento("t1", Map.of(
                "memory_ids", List.of("mem-corta-7"),
                "escalation", Map.of("required", true, "channel", "Supervisión", "reason", "correo ana.solis@correo.demo")
        ), "model_error")));
        VistaRastro sinDatos = ConstructorRastro.desde("t2", List.of(evento("t2", Map.of(), null)));

        assertThat(conDatos.error()).contains("no pudo completar");
        assertThat(conDatos.escalamiento().canal()).isEqualTo("Supervisión");
        assertThat(conDatos.escalamiento().motivo()).contains("correo oculto").doesNotContain("ana.solis@");
        assertThat(conDatos.memoriasUsadas()).containsExactly("mem-corta-7");
        assertThat(sinDatos.escalamiento()).isNull();
        assertThat(sinDatos.memoriasUsadas()).isEmpty();
        assertThat(sinDatos.error()).isNull();
    }

    @Test
    @DisplayName("si hay más identificadores de turno que turnos no se asigna un rastro equivocado")
    void siHayMasIdentificadoresQueTurnosNoSeAsignaUnRastroEquivocado() {
        VistaRastro correcto = ConstructorRastro.desde("t1", List.of());
        List<VistaRastro> emparejados = ConstructorRastro.emparejar(
                1, List.of("t1", "t2"), Map.of("t1", correcto, "t2", ConstructorRastro.desde("t2", List.of())));

        assertThat(emparejados).containsExactly((VistaRastro) null);
    }

    private static EventoRastro evento(String turnId, Map<String, Object> metadata, String motivo) {
        return new EventoRastro(1, motivo == null ? "MESSAGE" : "TURN_FAILED", "ASSISTANT", HORA, motivo, turnId, metadata);
    }
}

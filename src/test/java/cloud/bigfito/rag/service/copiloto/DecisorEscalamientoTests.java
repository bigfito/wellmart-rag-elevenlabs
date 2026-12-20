package cloud.bigfito.rag.service.copiloto;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.copiloto.Escalamiento;
import cloud.bigfito.rag.model.copiloto.MotivoEscalamiento;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link DecisorEscalamiento} con el servicio de búsqueda simulado (RF-21).
 */
class DecisorEscalamientoTests {

    private static final String TEXTO_DESTINOS_2 =
            "Escala a Seguridad y Prevención de Fraude (seguridad@wellmart.example) "
            + "o a Calidad y Seguridad de Producto (calidad@wellmart.example).";
    private static final String TEXTO_DESTINOS_3 =
            "Escala a Soporte de Fidelidad Círculo Aura (aura@wellmart.example) "
            + "o a Supervisión de Operaciones y Reembolsos (supervision@wellmart.example).";

    private BusquedaConocimientoService busquedaService;
    private DecisorEscalamiento decisor;

    @BeforeEach
    void configurar() {
        busquedaService = mock(BusquedaConocimientoService.class);
        decisor = new DecisorEscalamiento(busquedaService);
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(politica("POL-ATEN-002#2", TEXTO_DESTINOS_2, false)));
        when(busquedaService.politicaVigente("POL-ATEN-002#3"))
                .thenReturn(Optional.of(politica("POL-ATEN-002#3", TEXTO_DESTINOS_3, false)));
    }

    @Test
    void losDiezCodigosProducenSuMotivoYDestino() {
        for (MotivoEscalamiento motivo : MotivoEscalamiento.values()) {
            Optional<Escalamiento> resultado = decisor.decidir(motivo.codigo(), List.of());
            assertThat(resultado).as("código %s", motivo.codigo()).isPresent();
            Escalamiento escalamiento = resultado.get();
            assertThat(escalamiento.motivo()).isEqualTo(motivo.motivo());
            if (motivo.seccion() == null) {
                assertThat(escalamiento.canal()).isNull();
                assertThat(escalamiento.equipo()).isNull();
                assertThat(escalamiento.correo()).isNull();
                assertThat(escalamiento.seccion()).isNull();
            } else {
                assertThat(escalamiento.seccion()).isEqualTo(motivo.seccion());
                assertThat(escalamiento.canal()).isEqualTo(motivo.equipo() + " (" + motivo.correo() + ")");
            }
        }
    }

    @Test
    void codigoNuloVacioODesconocidoSinCitasNoEscala() {
        assertThat(decisor.decidir(null, List.of())).isEmpty();
        assertThat(decisor.decidir("", List.of())).isEmpty();
        assertThat(decisor.decidir("   ", List.of())).isEmpty();
        assertThat(decisor.decidir("codigo_inexistente", List.of())).isEmpty();
    }

    @Test
    void elCodigoDelModeloMandaSobreLaCitaMarcada() {
        Optional<Escalamiento> resultado = decisor.decidir("puntos", List.of(citaMarcada("POL-SEGU-001#1")));
        assertThat(resultado).isPresent();
        assertThat(resultado.get().motivo()).isEqualTo("una discrepancia de puntos o Bonos Aura");
        assertThat(resultado.get().canal()).isEqualTo("Soporte de Fidelidad Círculo Aura (aura@wellmart.example)");
    }

    @Test
    void citaMarcadaSinCodigoEscalaConRevisionHumanaYSuDestino() {
        for (String id : List.of("POL-SEGU-002#1", "POL-PAGO-003#2")) {
            Optional<Escalamiento> resultado = decisor.decidir(null, List.of(citaMarcada(id)));
            assertThat(resultado).as("cita %s", id).isPresent();
            assertThat(resultado.get().motivo()).isEqualTo("una política citada pide revisión humana");
            assertThat(resultado.get().canal())
                    .isEqualTo("Seguridad y Prevención de Fraude (seguridad@wellmart.example)");
        }
        for (String id : List.of("POL-USO-001#1", "POL-INGR-002#3")) {
            Optional<Escalamiento> resultado = decisor.decidir(null, List.of(citaMarcada(id)));
            assertThat(resultado).as("cita %s", id).isPresent();
            assertThat(resultado.get().motivo()).isEqualTo("una política citada pide revisión humana");
            assertThat(resultado.get().canal())
                    .isEqualTo("Calidad y Seguridad de Producto (calidad@wellmart.example)");
        }
    }

    @Test
    void citaMarcadaDeOtraPoliticaEscalaSinDestino() {
        for (String id : List.of("POL-DEVO-001#2", "POL-ATEN-002#1")) {
            Optional<Escalamiento> resultado = decisor.decidir(null, List.of(citaMarcada(id)));
            assertThat(resultado).as("cita %s", id).isPresent();
            assertThat(resultado.get().motivo()).isEqualTo("una política citada pide revisión humana");
            assertThat(resultado.get().canal()).isNull();
            assertThat(resultado.get().seccion()).isNull();
        }
    }

    @Test
    void citaSinMarcarNoEscala() {
        assertThat(decisor.decidir(null, List.of(politica("POL-SEGU-001#1", "Texto oficial.", false)))).isEmpty();
    }

    @Test
    void seccionNoVigenteEscalaSinDestino() {
        when(busquedaService.politicaVigente("POL-ATEN-002#2")).thenReturn(Optional.empty());
        Optional<Escalamiento> resultado = decisor.decidir("fraude", List.of());
        assertThat(resultado).isPresent();
        assertThat(resultado.get().motivo()).isEqualTo("posible fraude");
        assertThat(resultado.get().canal()).isNull();
        assertThat(resultado.get().equipo()).isNull();
    }

    @Test
    void seccionSinElCorreoEscalaSinDestino() {
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(politica("POL-ATEN-002#2",
                        "Escala a Seguridad y Prevención de Fraude.", false)));
        Optional<Escalamiento> resultado = decisor.decidir("fraude", List.of());
        assertThat(resultado).isPresent();
        assertThat(resultado.get().canal()).isNull();
    }

    @Test
    void seccionSinElEquipoEscalaSinDestino() {
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(politica("POL-ATEN-002#2",
                        "Escribe a seguridad@wellmart.example para reportar el caso.", false)));
        Optional<Escalamiento> resultado = decisor.decidir("fraude", List.of());
        assertThat(resultado).isPresent();
        assertThat(resultado.get().motivo()).isEqualTo("posible fraude");
        assertThat(resultado.get().canal()).isNull();
        assertThat(resultado.get().equipo()).isNull();
    }

    @Test
    void excepcionAlLeerLaSeccionEscalaSinDestinoYNuncaFalla() {
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenThrow(new RuntimeException("MongoDB no disponible"));
        Optional<Escalamiento> resultado = decisor.decidir("fraude", List.of());
        assertThat(resultado).isPresent();
        assertThat(resultado.get().motivo()).isEqualTo("posible fraude");
        assertThat(resultado.get().canal()).isNull();
    }

    private static ResultadoFuente citaMarcada(String id) {
        return politica(id, "Texto oficial de " + id, true);
    }

    private static ResultadoFuente politica(String id, String texto, boolean requiereEscalamiento) {
        String docId = id.substring(0, id.indexOf('#'));
        int seccion = Integer.parseInt(id.substring(id.indexOf('#') + 1));
        return new ResultadoFuente(
                1, 0.92d, id, ColeccionConocimiento.POLICY, docId, seccion,
                "Política " + docId, "Sección " + seccion, texto, null, texto,
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, requiereEscalamiento, new OrigenHibrido(1, 1, 0.92d)
        );
    }

    @Test
    void soloExponeElCanalDocumentadoEnLaPoliticaInglesa() {
        Mensajes.conIdioma(Locale.US, () -> {
            String id = "POL-ATEN-002#3";
            var destino = new ResultadoFuente(1, 0.92d, id, ColeccionConocimiento.POLICY, "POL-ATEN-002", 3,
                    "Support", "Escalation", "Support", null,
                    "Operations and Refund Supervisors at supervision@wellmart.example",
                    "policy", "customer_care", 1, "global", "en", "2026-12-10", null, null,
                    "active", 1, false, null);
            when(busquedaService.politicaVigente(id)).thenReturn(Optional.of(destino), Optional.empty());
            var aviso = decisor.decidir("reembolso", List.of()).orElseThrow();
            assertThat(aviso.motivo()).isEqualTo("a refund discrepancy");
            assertThat(aviso.canal()).contains("Operations and Refund Supervisors", "supervision@wellmart.example");
            assertThat(decisor.decidir("reembolso", List.of()).orElseThrow().canal()).isNull();
            return null;
        });
    }
}

package cloud.bigfito.rag.model.conversacion;

import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas unitarias del resumen del aviso de escalamiento (RF-21).
 */
class VistaAvisoEscalamientoTests {

    private static final String CANAL = "Seguridad y Prevención de Fraude (seguridad@wellmart.example)";

    @Test
    void conFuentesYDestinoResumeConsultaPedidoDatosMotivoDestinoYFuentes() {
        VistaTurno turno = turno(EstadoRespuestaCopiloto.CON_FUENTES,
                "¿Puedo devolver el pedido WM-2024-0010?",
                List.of(
                        new VistaFrase("Tienes 30 días naturales desde la entrega.", true, "POL-DEVO-001-2",
                                "POL-DEVO-001, sección 2", "plazo de 30 días", false, null),
                        VistaFrase.desde(FraseRespuesta.dato("El pedido WM-2024-0010 fue entregado.", "pedido:WM-2024-0010"))),
                List.of(cita("POL-DEVO-001, sección 2")),
                null);

        VistaAvisoEscalamiento aviso = VistaAvisoEscalamiento.desde(turno, "posible fraude", CANAL);

        assertThat(aviso.motivo()).isEqualTo("posible fraude");
        assertThat(aviso.canal()).isEqualTo(CANAL);
        assertThat(aviso.resumen()).isEqualTo(
                "Consulta: ¿Puedo devolver el pedido WM-2024-0010?\n"
                + "Pedido relacionado: WM-2024-0010\n"
                + "Datos comprobados: Tienes 30 días naturales desde la entrega. El pedido WM-2024-0010 fue entregado.\n"
                + "Motivo: posible fraude\n"
                + "Destino: " + CANAL + "\n"
                + "Fuentes: POL-DEVO-001, sección 2");
    }

    @Test
    void sinInformacionYSinDestinoOmiteLasLineasSinValor() {
        VistaTurno turno = turno(EstadoRespuestaCopiloto.SIN_INFORMACION,
                "¿Hay excepción para productos abiertos?",
                List.of(), List.of(),
                "No tengo información suficiente para confirmar esta condición.");

        VistaAvisoEscalamiento aviso = VistaAvisoEscalamiento.desde(turno, "una política citada pide revisión humana", null);

        assertThat(aviso.canal()).isNull();
        assertThat(aviso.resumen()).isEqualTo(
                "Consulta: ¿Hay excepción para productos abiertos?\n"
                + "Motivo: una política citada pide revisión humana\n"
                + "Datos que faltan: No tengo información suficiente para confirmar esta condición.");
    }

    @Test
    void conFuentesSinDestinoNoInventaLaLineaDestino() {
        VistaTurno turno = turno(EstadoRespuestaCopiloto.CON_FUENTES,
                "¿Puedo devolver el pedido?",
                List.of(new VistaFrase("Tienes 30 días naturales desde la entrega.", true, "POL-DEVO-001-2",
                        "POL-DEVO-001, sección 2", "plazo de 30 días", false, null)),
                List.of(cita("POL-DEVO-001, sección 2")),
                null);

        String resumen = VistaAvisoEscalamiento.desde(turno, "posible fraude", null).resumen();

        assertThat(resumen)
                .contains("Motivo: posible fraude")
                .contains("Fuentes: POL-DEVO-001, sección 2")
                .doesNotContain("Destino:");
    }

    @Test
    void sinFrasesDePedidoTomaElFolioCompletoDeLaConsulta() {
        VistaTurno turno = turno(EstadoRespuestaCopiloto.CON_FUENTES,
                "¿El pedido WM-2024-0099 sigue en reparto?",
                List.of(new VistaFrase("El reparto sigue en curso.", true, "POL-ENVI-004-1",
                        "POL-ENVI-004, sección 1", "reparto en curso", false, null)),
                List.of(cita("POL-ENVI-004, sección 1")),
                null);

        String resumen = VistaAvisoEscalamiento.desde(turno, "posible fraude", CANAL).resumen();

        assertThat(resumen).contains("Pedido relacionado: WM-2024-0099");
        assertThat(resumen).doesNotContain("WM-••");
    }

    @Test
    void enLaConsultaOcultaTelefonoYCorreoSalvoElDominioDelEquipo() {
        VistaTurno turno = turno(EstadoRespuestaCopiloto.CON_FUENTES,
                "Cliente al +52 55 1234 5678 o cliente@gmail.com; copia a equipo@wellmart.example",
                List.of(), List.of(), null);

        String resumen = VistaAvisoEscalamiento.desde(turno, "posible fraude", null).resumen();

        assertThat(resumen)
                .contains("teléfono oculto")
                .contains("correo oculto")
                .contains("equipo@wellmart.example")
                .doesNotContain("+52 55 1234 5678")
                .doesNotContain("cliente@gmail.com");
    }

    @Test
    void datosComprobadosUsaSoloLasFrasesDeLaRespuestaDirecta() {
        VistaTurno turno = new VistaTurno(EstadoRespuestaCopiloto.CON_FUENTES, "consulta", "Híbrida",
                "2026-12-11T20:00:00Z", "11 dic 2026, 14:00:00 CST",
                List.of(frase("Tienes 30 días naturales desde la entrega.")),
                List.of(frase("Detalle adicional uno."), frase("Detalle adicional dos.")),
                List.of(frase("Condición uno.")),
                null, null, "", List.of(), List.of(), List.of(), List.of());

        String resumen = VistaAvisoEscalamiento.desde(turno, "posible fraude", null).resumen();

        assertThat(resumen)
                .contains("Datos comprobados: Tienes 30 días naturales desde la entrega.")
                .doesNotContain("Detalle adicional")
                .doesNotContain("Condición uno");
    }

    @Test
    void sinRespuestaDirectaDatosComprobadosUsaLasDosPrimerasDeDetalles() {
        VistaTurno turno = new VistaTurno(EstadoRespuestaCopiloto.CON_FUENTES, "consulta", "Híbrida",
                "2026-12-11T20:00:00Z", "11 dic 2026, 14:00:00 CST",
                List.of(),
                List.of(frase("Detalle uno."), frase("Detalle dos."), frase("Detalle tres.")),
                List.of(),
                null, null, "", List.of(), List.of(), List.of(), List.of());

        String resumen = VistaAvisoEscalamiento.desde(turno, "posible fraude", null).resumen();

        assertThat(resumen)
                .contains("Datos comprobados: Detalle uno. Detalle dos.")
                .doesNotContain("Detalle tres.");
    }

    private static VistaFrase frase(String texto) {
        return new VistaFrase(texto, true, "POL-DEVO-001-2", "POL-DEVO-001, sección 2", "cita", false, null);
    }

    private static VistaTurno turno(
            EstadoRespuestaCopiloto estado,
            String consulta,
            List<VistaFrase> frases,
            List<VistaFuente> citas,
            String mensaje
    ) {
        return new VistaTurno(estado, consulta, "Híbrida", "2026-12-11T20:00:00Z", "11 dic 2026, 14:00:00 CST",
                frases, List.of(), List.of(), mensaje, null, "", citas, List.of(), List.of(), List.of());
    }

    private static VistaFuente cita(String etiqueta) {
        return new VistaFuente(1, "POL-DEVO-001#2", "POL-DEVO-001-2", etiqueta, "Política de devoluciones",
                null, null, null, "Política oficial (nivel 1)", null, null, null, null, null, "Vigente", null, null);
    }

    @Test
    void recuperaFoliosDeDatosEnAmbosIdiomasAntesDeUsarLaConsulta() {
        var turno = turno(EstadoRespuestaCopiloto.CON_FUENTES, "WM-9999",
                List.of(VistaFrase.desde(FraseRespuesta.dato("First", "order:WM-0016")),
                        VistaFrase.desde(FraseRespuesta.dato("Second", "pedido:WM-2024-0010")),
                        VistaFrase.desde(FraseRespuesta.dato("Repeat", "pedido:WM-0016")),
                        VistaFrase.desde(FraseRespuesta.dato("Invalid", "order:WM-0002-extra"))), List.of(), null);
        var resumen = Mensajes.conIdioma(Locale.US,
                () -> VistaAvisoEscalamiento.desde(turno, "fraude", null).resumen());
        assertThat(resumen).contains("Related order: WM-0016, WM-2024-0010").containsOnlyOnce("WM-0016")
                .doesNotContain("WM-0002");
    }
}

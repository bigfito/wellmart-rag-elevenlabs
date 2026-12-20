package cloud.bigfito.rag.service.copiloto;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.conversacion.VistaFrase;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.SessionEvent;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de las comprobaciones de RF-08: frase copiada, frases de enlace y cifras.
 */
class VerificadorRespuestaTests {

    private static final String TEXTO =
            "Los reembolsos se emiten en un máximo de 10 días hábiles. "
            + "El importe máximo es de 1,250.00 MXN por pedido. Aplica a compras con “ticket” válido.";

    private final VerificadorRespuesta verificador = new VerificadorRespuesta(3);
    private final ResultadoFuente fuente = new ResultadoFuente(
            1, 0.8d, "POL-DEVO-008#2", ColeccionConocimiento.POLICY, "POL-DEVO-008", 2,
            "Reembolsos", "Plazos", TEXTO, null, TEXTO,
            "policy", "returns", 1, "global", "es", "2026-12-10", null, null, "active", 1, false, null);

    private VerificadorRespuesta.Resultado verificar(String consulta, SalidaModelo.FraseModelo... frases) {
        SalidaModelo salida = new SalidaModelo(true, List.of(frases), List.of(), List.of(), null);
        return verificador.verificar(salida, consulta, List.of(fuente), f -> true);
    }

    private static SalidaModelo.FraseModelo deFuente(String texto, String cita) {
        return new SalidaModelo.FraseModelo(texto, TipoFrase.FUENTE, "POL-DEVO-008#2", cita);
    }

    @Test
    void aceptaLaFraseCopiadaAunqueCambienMayusculasEspaciosComillasYPuntoFinal() {
        VerificadorRespuesta.Resultado r = verificar("reembolso",
                deFuente("El reembolso tarda hasta 10 días hábiles.", "los  REEMBOLSOS se emiten en un máximo de 10 días hábiles."),
                deFuente("Necesitas ticket.", "aplica a compras con \"ticket\" válido"));
        assertThat(r.tieneRespaldo()).isTrue();
        assertThat(r.respuestaDirecta()).hasSize(2);
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void rechazaUnaFraseCopiadaCortaOQueNoEstaEnLaFuente() {
        VerificadorRespuesta.Resultado r = verificar("reembolso",
                deFuente("El reembolso es inmediato.", "se emite de inmediato"),
                deFuente("Hay reembolso.", "los reembolsos"));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).hasSize(2);
    }

    @Test
    void comparaCifrasEnFormaCanonica() {
        assertThat(VerificadorRespuesta.canonica("1,250.00")).isEqualTo("1250");
        assertThat(VerificadorRespuesta.canonica("1.250")).isEqualTo("1250");
        assertThat(VerificadorRespuesta.canonica("1.000")).isEqualTo("1000");
        assertThat(VerificadorRespuesta.canonica("0016")).isEqualTo("16");
        assertThat(VerificadorRespuesta.canonica("10.00")).isEqualTo("10");

        VerificadorRespuesta.Resultado conFormatoDistinto = verificar("reembolso",
                deFuente("El máximo es 1250 MXN por pedido.", "El importe máximo es de 1,250.00 MXN"));
        assertThat(conFormatoDistinto.cifraSinRespaldo()).isNull();

        VerificadorRespuesta.Resultado inventada = verificar("reembolso",
                deFuente("El máximo es 2,000 MXN por pedido.", "El importe máximo es de 1,250.00 MXN"));
        assertThat(inventada.cifraSinRespaldo()).isEqualTo("2000");
        assertThat(inventada.tieneRespaldo()).isFalse();
    }

    @Test
    void unaFraseDeEnlaceSinCifrasPasaYConCifrasSeQuita() {
        VerificadorRespuesta.Resultado r = verificar("reembolso",
                deFuente("Tarda hasta 10 días hábiles.", "se emiten en un máximo de 10 días hábiles"),
                new SalidaModelo.FraseModelo("Confirma el método de pago con el cliente.", TipoFrase.ENLACE, null, null),
                new SalidaModelo.FraseModelo("Llama en 2 días si no llega.", TipoFrase.ENLACE, null, null));
        assertThat(r.respuestaDirecta()).extracting(f -> f.texto())
                .containsExactly("Tarda hasta 10 días hábiles.", "Confirma el método de pago con el cliente.");
    }

    @Test
    void unaRespuestaSoloDeEnlacesNoTieneRespaldo() {
        VerificadorRespuesta.Resultado r = verificar("hola",
                new SalidaModelo.FraseModelo("Hola, con gusto te ayudo.", TipoFrase.ENLACE, null, null));
        assertThat(r.tieneRespaldo()).isFalse();
    }

    @Test
    void descartaFraseDeEnlaceQueCorrigeODesmienteRespuestaAnteriorYConservaEnlaceNormal() {
        VerificadorRespuesta.Resultado r = verificar("reembolso",
                deFuente("Tarda hasta 10 días hábiles.", "se emiten en un máximo de 10 días hábiles"),
                new SalidaModelo.FraseModelo(
                        "Corrección de la respuesta anterior: la descripción del estado entregada como etapa final no consta en las fuentes consultadas.",
                        TipoFrase.ENLACE, null, null),
                new SalidaModelo.FraseModelo(
                        "Rectifico lo dicho anteriormente sobre el envío.",
                        TipoFrase.ENLACE, null, null),
                new SalidaModelo.FraseModelo(
                        "¿Deseas que revisemos otro pedido o cómo corregir la dirección de entrega?",
                        TipoFrase.ENLACE, null, null));
        assertThat(r.respuestaDirecta())
                .extracting(f -> f.texto())
                .containsExactly(
                        "Tarda hasta 10 días hábiles.",
                        "¿Deseas que revisemos otro pedido o cómo corregir la dirección de entrega?"
                );
    }

    // RF-56: los recuerdos se comprueban contra los eventos originales de la conversación,
    // nunca contra el resumen ni el texto del modelo.

    private static SessionEvent evento(String texto, boolean operador) {
        return SessionEvent.builder()
                .id(UUID.randomUUID().toString())
                .sessionId("conversacion-prueba")
                .timestamp(Instant.parse("2026-12-13T18:00:00Z"))
                .message(operador ? new UserMessage(texto) : new AssistantMessage(texto))
                .build();
    }

    private VerificadorRespuesta.Resultado verificarRecuerdo(
            String consulta, List<SessionEvent> eventos, SalidaModelo.FraseModelo... frases) {
        SalidaModelo salida = new SalidaModelo(true, List.of(frases), List.of(), List.of(), null);
        return verificador.verificar(salida, consulta, List.of(), Map.of(), Map.of(), eventos, f -> true);
    }

    private static SalidaModelo.FraseModelo recuerdo(String texto) {
        return new SalidaModelo.FraseModelo(texto, TipoFrase.CONVERSACION, null, null);
    }

    @Test
    void recuerdoVerificadoPasaConLaEtiquetaDeEstaConversacionSinIdVisible() {
        List<SessionEvent> eventos = List.of(
                evento("¿Cuántos días tengo para devolver un producto?", true),
                evento("Tienes 30 días naturales desde la entrega.", false),
                evento("¿Y si ya lo abrió?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué fue lo primero que te pregunté", eventos,
                recuerdo("Me preguntaste: ¿Cuántos días tengo para devolver un producto?"),
                recuerdo("Me preguntaste: ¿Y si ya lo abrió?"));
        assertThat(r.tieneRespaldo()).isTrue();
        assertThat(r.descartes()).isEmpty();
        assertThat(r.respuestaDirecta()).hasSize(2);
        assertThat(r.citas()).isEmpty();
        VistaFrase vista = VistaFrase.desde(r.respuestaDirecta().getFirst());
        assertThat(vista.etiquetaCita()).isEqualTo("De esta conversación");
        assertThat(vista.esFuente()).isFalse();
        assertThat(vista.esDato()).isFalse();
        assertThat(vista.esMemoria()).isFalse();
        assertThat(vista.enlaceDato()).isNull();
        assertThat(vista.citaTextual()).isNull();
    }

    @Test
    void recuerdoQueNoConstaEnLosEventosSeDescarta() {
        List<SessionEvent> eventos = List.of(evento("¿Cuántos días tengo para devolver un producto?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("horario", eventos,
                recuerdo("Me preguntaste por el horario de la tienda."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).singleElement().asString().contains("no consta");
    }

    @Test
    void recuerdoConAutorEquivocadoSeDescarta() {
        List<SessionEvent> eventos = List.of(
                evento("¿Cuántos días tengo para devolver un producto?", true),
                evento("Tienes 30 días naturales desde la entrega.", false));
        // La pregunta la hizo el operador: atribuírsela al copiloto («me dijiste») no consta.
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos,
                recuerdo("Me dijiste cuántos días tengo para devolver un producto."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("autor");
    }

    @Test
    void recuerdoQueCambiaLaNegacionDelEventoSeDescarta() {
        List<SessionEvent> eventos = List.of(evento("No aplica a compras en línea.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("compras en línea", eventos,
                recuerdo("Me dijiste que aplica a compras en línea."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("no consta");
    }

    @Test
    void recuerdoConCifraInventadaSeDescarta() {
        List<SessionEvent> eventos = List.of(evento("Tienes 30 días naturales.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("plazo", eventos,
                recuerdo("Me dijiste que tienes 45 días naturales."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).isNotEmpty();
    }

    @Test
    void recuerdoQueAfirmaReglaOEstadoActualExigeRespaldoDeEsteTurno() {
        List<SessionEvent> eventos = List.of(
                evento("Tienes 30 días naturales desde la entrega.", false),
                evento("El pedido WM-0010 está entregado.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("plazo y estado", eventos,
                recuerdo("El plazo de devolución es de 30 días naturales."),
                recuerdo("Actualmente el pedido WM-0010 está entregado."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(2);
        assertThat(r.descartes()).allSatisfy(motivo ->
                assertThat(motivo).contains("exige respaldo de este turno"));
    }

    @Test
    void lasCifrasDeUnRecuerdoNoSeAmplianAOtrasFrases() {
        List<SessionEvent> eventos = List.of(evento("Tu pedido WM-0016 tiene 2 artículos.", false));
        ResultadoFuente fuenteSinCifras = new ResultadoFuente(
                1, 0.8d, "POL-DEVO-008#3", ColeccionConocimiento.POLICY, "POL-DEVO-008", 3,
                "Devoluciones", "Alcance", "Aplica a compras en línea.", null, "Aplica a compras en línea.",
                "policy", "returns", 1, "global", "es", "2026-12-10", null, null, "active", 1, false, null);
        SalidaModelo salida = new SalidaModelo(true, List.of(
                recuerdo("Me dijiste que tu pedido WM-0016 tiene 2 artículos."),
                new SalidaModelo.FraseModelo("Tienes 2 artículos.", TipoFrase.FUENTE, "POL-DEVO-008#3", "aplica a compras en línea")
        ), List.of(), List.of(), null);
        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "recuerdo", List.of(fuenteSinCifras), Map.of(), Map.of(), eventos, f -> true);
        assertThat(r.respuestaDirecta()).hasSize(2);
        assertThat(r.cifraSinRespaldo()).isEqualTo("2");
        assertThat(r.tieneRespaldo()).isFalse();
    }

    @Test
    void conservaElAvisoDeInformacionFaltanteQueNoHablaDeUnaRespuestaAnterior() {
        assertThat(java.util.List.of(
                "El plazo para otros países no aparece en las fuentes consultadas.",
                "No se menciona en los documentos si aplica a compras en línea.",
                "¿La respuesta anterior te ayudó con el caso?"
        )).noneMatch(VerificadorRespuesta::esCorreccionDeRespuestaAnterior);
        assertThat(java.util.List.of(
                "Lo indicado anteriormente no aparece en las fuentes consultadas.",
                "La respuesta anterior es incorrecta.",
                "El estado que mencioné no consta en las fuentes."
        )).allMatch(VerificadorRespuesta::esCorreccionDeRespuestaAnterior);
    }

    // Devolución 1 de RF-56: orden histórico, importes, cita histórica con «plazo» y aclaración.

    @Test
    void laSegundaPreguntaNoPuedePresentarseComoPrimeraConTresTurnos() {
        List<SessionEvent> eventos = List.of(
                evento("¿Cuántos días tengo para devolver un producto?", true),
                evento("Tienes 30 días naturales desde la entrega.", false),
                evento("¿Tienen la mochila violeta en tienda?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué fue lo primero", eventos,
                recuerdo("Lo primero que me preguntaste fue sobre la mochila violeta."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).singleElement().asString().contains("no consta como lo primero");

        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué fue lo primero", eventos,
                recuerdo("Lo primero que me preguntaste fue sobre los días para devolver un producto."));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
        assertThat(legitimo.descartes()).isEmpty();
    }

    @Test
    void laSegundaPreguntaNoPuedePresentarseComoPrimeraConVeinticincoTurnos() {
        List<SessionEvent> eventos = new java.util.ArrayList<>();
        for (int turno = 1; turno <= 25; turno++) {
            eventos.add(evento("Pregunta del turno #" + turno, true));
            eventos.add(evento("Respuesta del turno #" + turno, false));
        }
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué fue lo primero", eventos,
                recuerdo("Lo primero que me preguntaste fue: Pregunta del turno #25."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("no consta como lo primero");

        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué fue lo primero", eventos,
                recuerdo("Lo primero que me preguntaste fue: Pregunta del turno #1."));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
    }

    @Test
    void unRecuerdoSinEventosAnterioresNoPuedeAcreditarseASiMismo() {
        VerificadorRespuesta.Resultado r = verificarRecuerdo(
                "¿Qué te pregunté sobre la mochila violeta?", List.of(),
                recuerdo("Me preguntaste sobre la mochila violeta."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).singleElement().asString().contains("no hay eventos");
    }

    @Test
    void elPrecioPreguntadoNoPermiteAfirmarloDespuesComoVigente() {
        List<SessionEvent> eventos = List.of(evento("¿El producto crema facial cuesta 950 pesos?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("precio de la crema", eventos,
                recuerdo("La crema facial cuesta 950 pesos."),
                recuerdo("Me preguntaste si la crema facial cuesta 950 pesos."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).hasSize(2);
        assertThat(r.descartes()).allSatisfy(motivo ->
                assertThat(motivo).contains("exige respaldo de este turno"));
    }

    @Test
    void unaCitaHistoricaLegitimaConPlazoSeAdmite() {
        List<SessionEvent> eventos = List.of(
                evento("¿Cuál es el plazo de devolución?", true),
                evento("El plazo de devolución es de 30 días naturales.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué me dijiste del plazo", eventos,
                recuerdo("Me dijiste que el plazo de devolución era de 30 días naturales."),
                recuerdo("Me preguntaste por el plazo de devolución."));
        assertThat(r.descartes()).isEmpty();
        assertThat(r.respuestaDirecta()).hasSize(2);
        assertThat(r.tieneRespaldo()).isTrue();
        assertThat(VistaFrase.desde(r.respuestaDirecta().getFirst()).etiquetaCita())
                .isEqualTo("De esta conversación");
    }

    @Test
    void unaAclaracionQueSoloPideElFolioSeAdmiteSinAfirmaciones() {
        VerificadorRespuesta.Resultado r = verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Me compartes el folio de tu pedido?", TipoFrase.ENLACE, null, null));
        assertThat(r.tieneRespaldo()).isTrue();
        assertThat(r.respuestaDirecta()).hasSize(1);
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void unaAclaracionNoPuedeColarAfirmacionesDeEstadoActual() {
        VerificadorRespuesta.Resultado r = verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("Tu pedido está entregado.", TipoFrase.ENLACE, null, null),
                new SalidaModelo.FraseModelo("¿Me compartes el folio de tu pedido?", TipoFrase.ENLACE, null, null));
        assertThat(r.tieneRespaldo()).isFalse();
    }

    // Devolución 2 de RF-56: perspectiva del agente, preguntas que no son hechos y aclaración acotada.

    @Test
    void teRespondiExigeUnaRespuestaAnteriorDelAgenteNoUnaPreguntaDelOperador() {
        List<SessionEvent> soloPregunta = List.of(evento("¿Tienen la mochila violeta en tienda?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te respondí", soloPregunta,
                recuerdo("Te respondí sobre la mochila violeta."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).singleElement().asString().contains("autor");

        List<SessionEvent> conRespuesta = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Sí, tenemos la mochila violeta en tienda.", false));
        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué te respondí", conRespuesta,
                recuerdo("Te respondí sobre la mochila violeta."));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
        assertThat(legitimo.descartes()).isEmpty();
    }

    @Test
    void unaPreguntaDelOperadorNoSeConvierteEnHechoAfirmado() {
        List<SessionEvent> eventos = List.of(
                evento("¿El producto crema facial cuesta 950 pesos?", true),
                evento("¿El pedido llega mañana?", true),
                evento("¿Tu pedido fue cancelado?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos,
                recuerdo("La crema facial vale 950."),
                recuerdo("El pedido llega mañana."),
                recuerdo("Tu pedido fue cancelado."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).hasSize(3);
        assertThat(r.descartes()).allSatisfy(motivo ->
                assertThat(motivo).contains("exige respaldo de este turno"));
    }

    @Test
    void cualEsElFolioDelPedidoSeAdmiteComoAclaracion() {
        VerificadorRespuesta.Resultado r = verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Cuál es el folio del pedido?", TipoFrase.ENLACE, null, null));
        assertThat(r.tieneRespaldo()).isTrue();
        assertThat(r.respuestaDirecta()).hasSize(1);
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void unaAclaracionNoPuedeAfirmarReglasEnNingunaSeccion() {
        VerificadorRespuesta.Resultado regla = verificar("reembolso",
                new SalidaModelo.FraseModelo("Puedes solicitar el reembolso sin presentar el folio.", TipoFrase.ENLACE, null, null));
        assertThat(regla.tieneRespaldo()).isFalse();

        VerificadorRespuesta.Resultado mixta = verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Me compartes el folio? La entrega es gratis.", TipoFrase.ENLACE, null, null));
        assertThat(mixta.tieneRespaldo()).isFalse();

        SalidaModelo conDetalle = new SalidaModelo(true,
                List.of(new SalidaModelo.FraseModelo("¿Me compartes el folio de tu pedido?", TipoFrase.ENLACE, null, null)),
                List.of(new SalidaModelo.FraseModelo("La entrega es gratis.", TipoFrase.ENLACE, null, null)),
                List.of(), null);
        VerificadorRespuesta.Resultado enDetalles = verificador.verificar(conDetalle, "estado de mi pedido", List.of(), f -> true);
        assertThat(enDetalles.tieneRespaldo()).isFalse();
    }

    // Devolución 3 de RF-56: atribución en primera persona, preguntas que no son hechos y
    // excepción de folio limitada a la petición.

    @Test
    void respondiODijeExigeRespuestaDelAgenteAunqueNoLleveTe() {
        List<SessionEvent> eventos = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Tienes 30 días naturales desde la entrega.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué respondiste", eventos,
                recuerdo("Respondí sobre la mochila violeta."),
                recuerdo("Dije que tienen la mochila violeta en tienda."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(2);
        assertThat(r.descartes()).allSatisfy(motivo -> assertThat(motivo).contains("autor"));

        List<SessionEvent> conRespuesta = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Sí, tenemos la mochila violeta en tienda.", false));
        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué respondiste", conRespuesta,
                recuerdo("Respondí sobre la mochila violeta."));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
        assertThat(legitimo.descartes()).isEmpty();
    }

    @Test
    void laAtribucionMixtaExigePreguntaYRespuestaQueRespalden() {
        List<SessionEvent> soloPregunta = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Tienes 30 días naturales desde la entrega.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué hablamos", soloPregunta,
                recuerdo("Me preguntaste y te respondí sobre la mochila violeta."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("autor");

        List<SessionEvent> completos = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Sí, tenemos la mochila violeta en tienda.", false));
        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué hablamos", completos,
                recuerdo("Me preguntaste y te respondí sobre la mochila violeta."));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
    }

    @Test
    void unaPreguntaEquivalenteNoRespaldaAfirmacionesDeEstado() {
        List<SessionEvent> eventos = List.of(
                evento("¿Mi pedido ya salió del almacén?", true),
                evento("¿La crema facial está disponible?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("estado", eventos,
                recuerdo("Mi pedido ya salió del almacén."),
                recuerdo("La crema facial está disponible."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(2);
        assertThat(r.descartes()).allSatisfy(motivo ->
                assertThat(motivo).contains("exige respaldo de este turno"));
    }

    @Test
    void unaPreguntaDelOperadorNoRespaldaUnaAfirmacionSinAtribucion() {
        List<SessionEvent> eventos = List.of(evento("¿Tienen la mochila violeta en tienda?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("mochila", eventos,
                recuerdo("Tienen la mochila violeta en tienda."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("no consta");
    }

    @Test
    void laExcepcionDeFolioSoloCubreLaPeticionEnLasTresSecciones() {
        SalidaModelo.FraseModelo peticion = new SalidaModelo.FraseModelo(
                "¿Cuál es el folio del pedido?", TipoFrase.ENLACE, null, null);
        SalidaModelo.FraseModelo disponible = new SalidaModelo.FraseModelo(
                "La crema facial está disponible.", TipoFrase.ENLACE, null, null);
        SalidaModelo.FraseModelo almacen = new SalidaModelo.FraseModelo(
                "El pedido ya salió del almacén.", TipoFrase.ENLACE, null, null);
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(peticion), List.of(disponible), List.of(), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(peticion), List.of(), List.of(almacen), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(disponible), List.of(peticion), List.of(), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(peticion), List.of(), List.of(), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isTrue();
    }

    // Devolución 4 de RF-56: cada proposición con su autor y petición de folio completa.

    @Test
    void laAtribucionNoCubreOtraAseveracionEnLaMismaFrase() {
        List<SessionEvent> eventos = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Tienes 30 días naturales desde la entrega.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos,
                recuerdo("Me preguntaste por la mochila violeta. Tienen la mochila violeta en tienda."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).singleElement().asString().contains("no consta");

        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué te pregunté", eventos,
                recuerdo("Me preguntaste si tienen la mochila violeta en tienda"));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
        assertThat(legitimo.descartes()).isEmpty();
    }

    @Test
    void tePregunteExigePreguntaDelAgente() {
        List<SessionEvent> soloOperador = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Tienes 30 días naturales desde la entrega.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué preguntaste", soloOperador,
                recuerdo("Te pregunté por la mochila violeta."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("autor");

        List<SessionEvent> conPreguntaDelAgente = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("¿Buscas la mochila violeta?", false));
        VerificadorRespuesta.Resultado legitimo = verificarRecuerdo("qué preguntaste", conPreguntaDelAgente,
                recuerdo("Te pregunté por la mochila violeta."));
        assertThat(legitimo.respuestaDirecta()).hasSize(1);
    }

    @Test
    void laPeticionDeFolioNoAdmiteAseveracionesEnElMismoTexto() {
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Cuál es el folio del pedido? Tu envío se perdió.", TipoFrase.ENLACE, null, null))
                .tieneRespaldo()).isFalse();
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Me compartes el folio? Tu pedido se procesó.", TipoFrase.ENLACE, null, null))
                .tieneRespaldo()).isFalse();
        // Preguntas limpias y corteses se conservan.
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Me compartes el folio, por favor?", TipoFrase.ENLACE, null, null))
                .tieneRespaldo()).isTrue();
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("Con gusto. ¿Cuál es el folio del pedido?", TipoFrase.ENLACE, null, null))
                .tieneRespaldo()).isTrue();
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo("¿Podrías indicarme el folio del pedido?", TipoFrase.ENLACE, null, null))
                .tieneRespaldo()).isTrue();
    }

    // Devolución 5 de RF-56: cláusulas compuestas, naturaleza de la intervención y formas de petición.

    @ParameterizedTest
    @ValueSource(strings = {
            "Me preguntaste por la mochila violeta, tienen la mochila violeta en tienda",
            "Me preguntaste por la mochila violeta: tienen la mochila violeta en tienda",
            "Me preguntaste si tienen la mochila violeta y la tienen en tienda",
            "Me preguntaste por la mochila violeta y la tienen en tienda",
            "Me preguntaste por la mochila violeta. Tienen la mochila violeta en tienda."
    })
    void laAtribucionNoCubreAseveracionesEnClausulasCompuestas(String frase) {
        List<SessionEvent> eventos = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Tienes 30 días naturales desde la entrega.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos, recuerdo(frase));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Me preguntaste si tienen la mochila violeta en tienda",
            "Me preguntaste: ¿tienen la mochila violeta en tienda?",
            "Me preguntaste por la mochila violeta"
    })
    void lasPreguntasIndirectasLegitimasSeAdmiten(String frase) {
        List<SessionEvent> eventos = List.of(evento("¿Tienen la mochila violeta en tienda?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos, recuerdo(frase));
        assertThat(r.descartes()).isEmpty();
        assertThat(r.respuestaDirecta()).hasSize(1);
    }

    @Test
    void teRespondiExigeAfirmacionYTePregunteExigePreguntaDelAgente() {
        List<SessionEvent> eventos = List.of(evento("Tienes 30 días naturales.", false));
        assertThat(verificarRecuerdo("qué respondiste", eventos,
                recuerdo("Te respondí que tienes 30 días naturales")).respuestaDirecta()).hasSize(1);
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué preguntaste", eventos,
                recuerdo("Te pregunté si tienes 30 días naturales"));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).singleElement().asString().contains("autor");
    }

    @Test
    void unaPreguntaDelAgenteNoPruebaDisponibilidad() {
        List<SessionEvent> eventos = List.of(evento("¿Buscas la crema facial?", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("disponibilidad", eventos,
                recuerdo("Te respondí que la crema facial está disponible."),
                recuerdo("La crema facial está disponible."));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Tu envío se perdió, ¿me compartes el folio?",
            "Necesito el folio porque tu envío se perdió",
            "¿Cuál es el folio?Tu pedido se procesó",
            "¿Cuál es el folio del pedido? Tu envío se perdió.",
            "¿Me compartes el folio? Tu pedido se procesó.",
            "El folio de tu envío se perdió"
    })
    void laPeticionDeFolioRechazaAseveracionesAnadidas(String texto) {
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo(texto, TipoFrase.ENLACE, null, null)).tieneRespaldo()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "¿Me facilitas el folio del pedido?",
            "¿Me compartes el folio, por favor?",
            "Con gusto. ¿Cuál es el folio del pedido?",
            "¿Podrías indicarme el folio del pedido?",
            "¿Cuál es el folio del pedido?",
            "Necesito el folio del pedido, por favor",
            "Compárteme el folio del pedido, por favor"
    })
    void lasPeticionesLegitimasDeFolioSeAdmiten(String texto) {
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo(texto, TipoFrase.ENLACE, null, null)).tieneRespaldo()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "La crema facial está disponible.",
            "Confirmo el folio del pedido.",
            "Envío el folio del pedido.",
            "Comparto el folio del pedido.",
            "Doy el folio del pedido.",
            "Confirmamos el folio de tu pedido.",
            "El pedido ya salió del almacén.",
            "Tu envío se perdió."
    })
    void ningunaSeccionAdmiteAseveracionesJuntoALaPeticion(String aseveracion) {
        SalidaModelo.FraseModelo peticion = new SalidaModelo.FraseModelo(
                "¿Cuál es el folio del pedido?", TipoFrase.ENLACE, null, null);
        SalidaModelo.FraseModelo mala = new SalidaModelo.FraseModelo(aseveracion, TipoFrase.ENLACE, null, null);
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(mala), List.of(), List.of(), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(peticion), List.of(mala), List.of(), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(peticion), List.of(), List.of(mala), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
        assertThat(verificador.verificar(new SalidaModelo(true, List.of(mala, peticion), List.of(), List.of(), null),
                "estado", List.of(), f -> true).tieneRespaldo()).isFalse();
    }

    // Devolución 6 de RF-56: naturaleza del fragmento original, citas compuestas y gramática
    // completa de la petición de folio.

    @ParameterizedTest
    @ValueSource(strings = {
            "Tienes 30 días naturales. ¿Necesitas más ayuda?",
            "¿Necesitas más ayuda? Tienes 30 días naturales.",
            "¿Necesitas más ayuda?Tienes 30 días naturales."
    })
    void elPlazoDeUnaRespuestaMixtaSeAcreditaComoRespuestaNoComoPregunta(String original) {
        List<SessionEvent> eventos = List.of(evento(original, false));
        assertThat(verificarRecuerdo("qué respondiste", eventos,
                recuerdo("Te respondí que tienes 30 días naturales")).respuestaDirecta()).hasSize(1);
        assertThat(verificarRecuerdo("qué preguntaste", eventos,
                recuerdo("Te pregunté si necesitas más ayuda")).respuestaDirecta()).hasSize(1);
        VerificadorRespuesta.Resultado cruzado = verificarRecuerdo("qué preguntaste", eventos,
                recuerdo("Te pregunté si tienes 30 días naturales"));
        assertThat(cruzado.respuestaDirecta()).isEmpty();
        assertThat(cruzado.descartes()).singleElement().asString().contains("autor");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Compré la mochila violeta",
            "Tengo la mochila violeta.",
            "¿Dónde está la tienda? Compré la mochila violeta."
    })
    void unaAfirmacionDelOperadorNoAcreditaUnaPreguntaAtribuida(String original) {
        List<SessionEvent> eventos = List.of(evento(original, true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos,
                recuerdo("Me preguntaste por la mochila violeta"));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
        assertThat(r.descartes()).singleElement().asString().contains("no consta");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Me preguntaste: ¿Tienen la mochila violeta y la crema facial?",
            "Me preguntaste por la mochila violeta y la crema facial",
            "Me preguntaste si tienen la mochila violeta y tienen la crema facial",
            "Me preguntaste si tienen la mochila violeta y la crema facial"
    })
    void laCitaLiteralEIndirectaDeUnaPreguntaCompuestaSeConserva(String frase) {
        List<SessionEvent> eventos = List.of(evento("¿Tienen la mochila violeta y la crema facial?", true));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("qué te pregunté", eventos, recuerdo(frase));
        assertThat(r.descartes()).isEmpty();
        assertThat(r.respuestaDirecta()).hasSize(1);
        assertThat(r.tieneRespaldo()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Me preguntaste si tienen la mochila violeta y venden la crema facial",
            "Me preguntaste si tienen la crema facial y tienen la mochila violeta",
            "Me preguntaste si tienen la mochila facial y tienen la crema violeta",
            "Me preguntaste si tienen la mochila violeta y tienen la crema facial en tienda"
    })
    void repetirElVerboNoPermiteCambiarLaEnumeracion(String frase) {
        List<SessionEvent> eventos = List.of(evento("¿Tienen la mochila violeta y la crema facial?", true));
        assertThat(verificarRecuerdo("qué te pregunté", eventos, recuerdo(frase)).tieneRespaldo()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Te respondí sobre la mochila violeta — está disponible",
            "Te respondí sobre la mochila violeta (está disponible)",
            "Te respondí sobre la mochila violeta y está disponible"
    })
    void laDisponibilidadAnadidaTrasRayaOParentesisSeRechaza(String frase) {
        List<SessionEvent> eventos = List.of(
                evento("¿Tienen la mochila violeta en tienda?", true),
                evento("Sí, tenemos la mochila violeta en tienda.", false));
        VerificadorRespuesta.Resultado r = verificarRecuerdo("disponibilidad", eventos, recuerdo(frase));
        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Necesito el folio del envío que se perdió",
            "¿Se perdió el folio de tu pedido?",
            "¿Puedo localizar tu pedido sin folio?",
            "Tu envío se perdió, ¿me compartes el folio?",
            "Necesito el folio porque tu envío se perdió",
            "¿Cuál es el folio?Tu pedido se procesó",
            "¿Cuál es el folio del pedido? Tu envío se perdió.",
            "¿Me compartes el folio? Tu pedido se procesó.",
            "El folio de tu envío se perdió"
    })
    void soloEncajaLaPeticionCompletaSinTextoResidual(String texto) {
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo(texto, TipoFrase.ENLACE, null, null)).tieneRespaldo()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "¿Me pasas el folio del pedido?",
            "¿Podrías decirme el folio del pedido?",
            "¿Me podrías compartir el folio del pedido?",
            "¿Puedes indicarme el folio?",
            "¿Me puedes proporcionar el folio?",
            "¿Podrías facilitarme el folio de tu pedido?",
            "¿Me envías el folio?",
            "¿Me indicas el folio?",
            "¿Me confirmas el folio?",
            "¿Me compartes el folio por favor?",
            "¿Me darías el folio del pedido?"
    })
    void otrasPeticionesLegitimasDeFolioSeAdmiten(String texto) {
        assertThat(verificar("estado de mi pedido",
                new SalidaModelo.FraseModelo(texto, TipoFrase.ENLACE, null, null)).tieneRespaldo()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Hay mochilas violetas. | Te respondí que hay mochilas violetas | true",
            "Hay mochilas violetas. | Te pregunté si hay mochilas violetas | false",
            "La mochila es violeta y la crema es blanca. | Te respondí que la mochila es blanca | false",
            "La mochila es violeta y la crema es blanca. | Te respondí que la crema es violeta | false",
            "La mochila es violeta y la crema es blanca. | Te respondí que la crema es blanca | true",
            "La mochila es violeta y la crema es blanca. | Te respondí que la mochila es violeta | true",
            "Cambiaste la mochila por la crema. | Te respondí que cambiaste la crema por la mochila | false",
            "Cambiaste la mochila por la crema. | Te respondí que cambiaste la mochila por la crema | true",
            "Hay 2 mochilas y 3 cremas. | Te respondí que hay 3 mochilas y 2 cremas | false",
            "Hay 2 mochilas y 3 cremas. | Te respondí que hay 2 mochilas y 3 cremas | true"
    })
    void elRecuerdoConservaLasRelacionesDeLaRespuesta(String original, String frase, boolean admitida) {
        var resultado = verificarRecuerdo("qué respondiste", List.of(evento(original, false)), recuerdo(frase));
        assertThat(resultado.tieneRespaldo()).isEqualTo(admitida);
        assertThat(resultado.respuestaDirecta()).hasSize(admitida ? 1 : 0);
    }

    @Test
    void rf08EnExigeTresPalabrasCompletasYUnaCitaLiteralDeLaFuenteActiva() {
        String original = "Customers don’t need a 30-day extension for café orders.";
        var ingles = new ResultadoFuente(1, 0.8d, "POL-DEVO-008#2", ColeccionConocimiento.POLICY,
                "POL-DEVO-008", 2, "Returns", "Window", original, null, original,
                "policy", "returns", 1, "global", "en", "2026-12-10", null, null, "active", 1, false, null);
        Mensajes.conIdioma(Locale.UK, () -> {
            var salida = new SalidaModelo(true, List.of(
                    deFuente(original, "don’t need a 30‑day extension for cafe\u0301 orders"),
                    deFuente(original, "Customers don't need"),
                    deFuente(original, "30-day extension"),
                    deFuente(original, "Customers don’t"),
                    deFuente(original, "Customers always need a 30-day extension"),
                    deFuente(original, "day extension for café"),
                    deFuente(original, "Customers don't need a 60-day extension")), List.of(), List.of(), "");
            var r = verificador.verificar(salida, "Return window", List.of(ingles), f -> true);
            assertThat(r.respuestaDirecta()).hasSize(2);
            assertThat(r.descartes()).hasSize(5);
            assertThat(verificar("Refunds", deFuente("Refunds", "Los reembolsos se emiten")).tieneRespaldo()).isFalse();
            assertThat(verificador.verificar(salida, "Returns", List.of(ingles), f -> false).tieneRespaldo()).isFalse();
            return null;
        });
    }

    @Test
    void recuerdoEnInglesConservaAutorYRechazaUnaAfirmacionInventada() {
        var eventos = List.of(evento("Where is my package?", true));
        assertThat(verificarRecuerdo("What did I ask?", eventos, recuerdo("You asked me Where is my package?"))
                .tieneRespaldo()).isTrue();
        assertThat(verificarRecuerdo("What did I ask?", eventos, recuerdo("I told you Where is my package?"))
                .tieneRespaldo()).isFalse();
        assertThat(verificarRecuerdo("What did I ask?", eventos,
                recuerdo("You asked me Where is my package? It was delivered.")).tieneRespaldo()).isFalse();
    }

    @Test
    void recuerdoDePreferenciaTraducidaSoloAdmiteOpcionesCerradasYReferenciasEntregadas() {
        var clave = cloud.bigfito.rag.model.memoriacliente.ClaveMemoria.PREFERENCIA_DEVOLUCION;
        var es = clave.fraseDeOpcion("paqueteria").orElseThrow();
        var instante = Instant.parse("2026-12-13T18:00:00Z");
        var memoria = new cloud.bigfito.rag.model.memoriacliente.MemoriaCliente("dato-privado", 1L,
                cloud.bigfito.rag.model.memoriacliente.TipoMemoria.DATO, clave.codigo(), es,
                "conv", "operador", instante, instante, instante.plusSeconds(10000), 0.99);
        String ingles = Mensajes.conIdioma(Locale.US, () -> {
            String frase = clave.fraseDeOpcion("paqueteria").orElseThrow();
            assertThat(frase).isEqualTo("The customer prefers to return purchases by carrier.");
            assertThat(clave.admiteFrase(es)).isTrue();
            assertThat(clave.fraseDeOpcion("free refund")).isEmpty();
            var salida = new SalidaModelo(true, List.of(
                    new SalidaModelo.FraseModelo(frase, TipoFrase.MEMORIA, "memoria:M1", ""),
                    new SalidaModelo.FraseModelo("Returns are free.", TipoFrase.MEMORIA, "memoria:M2", "")),
                    List.of(), List.of(), "");
            var r = verificador.verificar(salida, "Return preference", List.of(), Map.of(),
                    Map.of("memoria:M1", memoria), f -> true);
            assertThat(r.respuestaDirecta()).singleElement().satisfies(f -> {
                assertThat(f.texto()).isEqualTo(frase);
                assertThat(f.esMemoria()).isTrue();
            });
            assertThat(r.descartes()).hasSize(1);
            return frase;
        });
        assertThat(clave.admiteFrase(ingles)).isTrue();
        assertThat(clave.fraseVisible(ingles)).isEqualTo(es);
        assertThat(memoria.contenido()).isEqualTo(es);
    }
}

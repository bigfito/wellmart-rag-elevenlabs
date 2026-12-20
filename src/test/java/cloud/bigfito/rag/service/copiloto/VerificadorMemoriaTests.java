package cloud.bigfito.rag.service.copiloto;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas del verificador con frases de tipo MEMORIA (RF-04 y RF-08).
 */
class VerificadorMemoriaTests {

    private static final String TEXTO_POL =
            "Puedes acudir dentro del plazo de 30 días naturales desde la entrega a la tienda física del mismo país.";
    private final VerificadorRespuesta verificador = new VerificadorRespuesta(3);
    private final ResultadoFuente politica = politica("POL-DEVO-002#4", TEXTO_POL);
    private final Map<String, MemoriaCliente> memorias = Map.of(
            "memoria:M1", memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país."),
            "memoria:M2", new MemoriaCliente("mem2-real-2", 910001L, TipoMemoria.RESUMEN, null,
                    "Consultó por recoger en la tienda sus 2 pedidos en línea.", "mem2-s", "prueba.it.mem",
                    Instant.parse("2026-12-01T18:00:00Z"), Instant.parse("2026-12-01T18:00:00Z"),
                    Instant.parse("2027-12-01T18:00:00Z"), 0.8d));

    @Test
    void unaFraseDeMemoriaConUnaReferenciaEntregadaPasaYGuardaElIdentificadorReal() {
        VerificadorRespuesta.Resultado r = verificar(
                frase("El cliente prefiere devolver sus compras en la tienda física de su país.", "memoria:M1"));

        assertThat(r.respuestaDirecta()).singleElement().satisfies(f -> {
            assertThat(f.esMemoria()).isTrue();
            assertThat(f.idMemoria()).isEqualTo("mem2-real-1");
            assertThat(f.texto()).isEqualTo(
                    "El cliente prefiere devolver sus compras en la tienda física de su país.");
        });
        assertThat(r.tieneRespaldo()).as("una memoria sola respalda la respuesta").isTrue();
    }

    @Test
    void unaReferenciaDeMemoriaQueNoSeEntregoEnEsteTurnoSeDescarta() {
        VerificadorRespuesta.Resultado r = verificar(
                frase("El cliente prefiere devolver sus compras en la tienda física de su país.", "memoria:M7"),
                frase("El cliente prefiere devolver sus compras en la tienda física de su país.", "mem2-real-1"));

        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(2).allSatisfy(d -> assertThat(d).contains("no se entregó en este turno"));
    }

    @Test
    void unaCifraQueNoEstaEnLaMemoriaSeSustituyePorSuContenido() {
        VerificadorRespuesta.Resultado r = verificar(
                frase("En una conversación anterior consultó por recoger en la tienda sus 2 pedidos.", "memoria:M2"),
                frase("El cliente prefiere devolver sus compras en la tienda física en 30 días.", "memoria:M1"));

        assertThat(r.respuestaDirecta()).hasSize(2);
        assertThat(r.respuestaDirecta().get(1).texto())
                .isEqualTo("Prefiere devolver sus compras en la tienda física de su país.");
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void dosSustitucionesDeLaMismaMemoriaSeMuestranUnaSolaVez() {
        VerificadorRespuesta.Resultado r = verificar(
                frase("Según la política, el cliente puede devolver en la tienda.", "memoria:M1"),
                frase("Como dice POL-DEVO-002, prefiere la tienda.", "memoria:M1"));

        assertThat(r.respuestaDirecta()).singleElement().satisfies(f -> assertThat(f.texto())
                .isEqualTo("Prefiere devolver sus compras en la tienda física de su país."));
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void sinMemoriasEntregadasLaVersionAnteriorDelVerificadorDescartaLaFrase() {
        SalidaModelo salida = new SalidaModelo(true,
                List.of(frase("El cliente prefiere devolver en la tienda.", "memoria:M1")), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(salida, "¿Cómo devuelve?", List.of(politica), f -> true);

        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.tieneRespaldo()).isFalse();
    }

    @Test
    void sustituyeFrasesQueInventanReglasReembolsosONegacionesConPreferenciaDeTienda() {
        Map<String, MemoriaCliente> entregadas = Map.of(
                "memoria:M1", memoria("mem2-pref-tienda", "Prefiere devolver sus compras en la tienda física."));

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("Puede devolver cualquier producto en la tienda sin costo y sin ticket.", "memoria:M1"),
                frase("La devolución en tienda es gratuita y el reembolso es inmediato.", "memoria:M1"),
                frase("El cliente prefiere que le reembolsen en efectivo.", "memoria:M1"),
                frase("Tiene derecho a cambio aunque el producto esté abierto.", "memoria:M1"),
                frase("El cliente no prefiere devolver sus compras en la tienda física.", "memoria:M1")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Cómo prefiere devolver?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).singleElement().satisfies(f -> assertThat(f.texto())
                .isEqualTo("Prefiere devolver sus compras en la tienda física."));
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void rechazaPermisosObligacionesCostosPlazosYDerechosAunqueEstenEnUnResumen() {
        MemoriaCliente resumenConReglas = new MemoriaCliente(
                "mem2-resumen-reglas", 910001L, TipoMemoria.RESUMEN, "conversation_summary",
                "En la conversación se mencionó que puede acudir a la tienda, que debe llevar ticket, "
                        + "que el trámite es sin costo, que el plazo es inmediato y que tiene derecho a garantía.",
                "mem2-conv-1", "prueba.it.mem",
                Instant.parse("2026-12-01T18:00:00Z"), Instant.parse("2026-12-01T18:00:00Z"),
                Instant.parse("2027-03-01T18:00:00Z"), 0.8d);
        Map<String, MemoriaCliente> entregadas = Map.of("memoria:M1", resumenConReglas);

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("En una conversación anterior se le indicó que puede acudir a la tienda.", "memoria:M1"),
                frase("En una conversación anterior se le indicó que debe llevar ticket.", "memoria:M1"),
                frase("En una conversación anterior se le indicó que el trámite es sin costo.", "memoria:M1"),
                frase("En una conversación anterior se le indicó que el plazo es inmediato.", "memoria:M1"),
                frase("En una conversación anterior se le indicó que tiene derecho a garantía.", "memoria:M1")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Qué se le dijo antes?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(5)
                .allSatisfy(d -> assertThat(d).contains("afirma reglas de una política"));
    }

    @Test
    void permiteLasFrasesRealesDePreferenciaYDeTiendaIndicadaEnResumen() {
        MemoriaCliente preferencia = memoria(
                "mem2-pref-pais", "Prefiere devolver sus compras en la tienda física de su país.");
        MemoriaCliente resumenTienda = new MemoriaCliente(
                "mem2-resumen-reforma", 910001L, TipoMemoria.RESUMEN, "conversation_summary",
                "Consultó ubicaciones y se ubicó la tienda Wellmart Reforma, en Ciudad de México.",
                "mem2-conv-2", "prueba.it.mem",
                Instant.parse("2026-12-01T18:00:00Z"), Instant.parse("2026-12-01T18:00:00Z"),
                Instant.parse("2027-03-01T18:00:00Z"), 0.8d);
        Map<String, MemoriaCliente> entregadas = Map.of(
                "memoria:M1", preferencia,
                "memoria:M2", resumenTienda);

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("El cliente prefiere devolver sus compras en la tienda física de su país.", "memoria:M1"),
                frase("En una conversación anterior se le indicó al cliente la tienda Wellmart Reforma, en Ciudad de México.", "memoria:M2")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Dónde prefiere devolver?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).hasSize(2);
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void sustituyeUnaFraseQueInvierteLaNegacionDeLaOracionQueLaRespalda() {
        Map<String, MemoriaCliente> entregadas = Map.of(
                "memoria:M1", memoria("mem2-abiertos",
                        "Se le explicó que la tienda Wellmart Reforma no recibe productos abiertos."),
                "memoria:M2", memoria("mem2-no-paqueteria",
                        "El cliente no prefiere devolver por paquetería."),
                "memoria:M3", memoria("mem2-tienda-no-paqueteria",
                        "Prefiere devolver en la tienda y no por paquetería."));

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("La tienda Wellmart Reforma recibe productos abiertos.", "memoria:M1"),
                frase("El cliente prefiere devolver por paquetería.", "memoria:M2"),
                frase("El cliente prefiere devolver por paquetería.", "memoria:M3")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Cómo prefiere devolver?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).hasSize(3);
        assertThat(r.respuestaDirecta()).extracting(f -> f.texto()).containsExactly(
                "Se le explicó que la tienda Wellmart Reforma no recibe productos abiertos.",
                "El cliente no prefiere devolver por paquetería.",
                "Prefiere devolver en la tienda y no por paquetería.");
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void unaNegacionEnOtraOracionNoQuitaLaFraseQueNoLaUsa() {
        MemoriaCliente resumen = memoria("mem2-reforma-nada",
                "Se le indicó la tienda Wellmart Reforma, en Ciudad de México. No pidió nada más.");
        Map<String, MemoriaCliente> entregadas = Map.of("memoria:M1", resumen);

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("En una conversación anterior se le indicó al cliente la tienda Wellmart Reforma, en Ciudad de México.",
                        "memoria:M1")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Qué tienda se le indicó?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).hasSize(1);
        assertThat(r.descartes()).isEmpty();
    }

    @Test
    void rechazaReglasQueNoUsanLasPalabrasDeLaListaAnteriorAunqueEstenEnElResumen() {
        MemoriaCliente resumen = memoria("mem2-reglas-viejas",
                "La tienda acepta productos abiertos con ticket. "
                        + "Wellmart cubre el envío de retorno de productos defectuosos. "
                        + "El reembolso se hace a la tarjeta bancaria. "
                        + "Necesita el ticket para cambiar.");
        Map<String, MemoriaCliente> entregadas = Map.of("memoria:M1", resumen);

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("La tienda acepta productos abiertos con ticket.", "memoria:M1"),
                frase("Wellmart cubre el envío de retorno de productos defectuosos.", "memoria:M1"),
                frase("El reembolso se hace a la tarjeta bancaria.", "memoria:M1"),
                frase("Necesita el ticket para cambiar.", "memoria:M1")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Qué regla aplica?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).isEmpty();
        assertThat(r.descartes()).hasSize(4)
                .allSatisfy(d -> assertThat(d).contains("afirma reglas de una política"));
    }

    @Test
    void permiteFrasesQueDicenLoMismoQueLaMemoriaSinAgregarUnaPalabraAjena() {
        Map<String, MemoriaCliente> entregadas = Map.of(
                "memoria:M1", memoria("mem2-tienda-pais",
                        "Prefiere devolver sus compras en la tienda física de su país."),
                "memoria:M2", memoria("mem2-domicilio",
                        "Prefiere recibir sus compras en línea en su domicilio."),
                "memoria:M3", memoria("mem2-envio",
                        "Se le explicó que el pedido WM-0016 está enviado con Centro Envíos, guía CE-1016."),
                "memoria:M4", memoria("mem2-rastreo",
                        "Quedó abierto un rastreo prioritario para WM-0016 con Centro Envíos."));

        SalidaModelo salida = new SalidaModelo(true, List.of(
                frase("El cliente prefiere devolver sus compras en la tienda física de su país.", "memoria:M1"),
                frase("El cliente prefiere recibir sus compras en línea en su domicilio.", "memoria:M2"),
                frase("En una conversación anterior se le explicó que el pedido WM-0016 está enviado con Centro Envíos, guía CE-1016.",
                        "memoria:M3"),
                frase("Quedó abierto un rastreo prioritario para WM-0016 con Centro Envíos.", "memoria:M4"),
                frase("El cliente prefiere devolver sus compras en la tienda física del aeropuerto.", "memoria:M1")
        ), List.of(), List.of(), "");

        VerificadorRespuesta.Resultado r = verificador.verificar(
                salida, "¿Qué prefiere el cliente?", List.of(politica), Map.of(), entregadas, f -> true);

        assertThat(r.respuestaDirecta()).hasSize(5);
        assertThat(r.respuestaDirecta().getLast().texto())
                .isEqualTo("Prefiere devolver sus compras en la tienda física de su país.");
        assertThat(r.descartes()).isEmpty();
    }

    private VerificadorRespuesta.Resultado verificar(SalidaModelo.FraseModelo... frases) {
        SalidaModelo salida = new SalidaModelo(true, List.of(frases), List.of(), List.of(), "");
        return verificador.verificar(salida, "¿Cómo prefiere devolver?", List.of(politica), Map.of(), memorias, f -> true);
    }

    private static SalidaModelo.FraseModelo frase(String texto, String fuenteId) {
        return new SalidaModelo.FraseModelo(texto, TipoFrase.MEMORIA, fuenteId, "");
    }

    private static MemoriaCliente memoria(String id, String contenido) {
        Instant fecha = Instant.parse("2026-12-01T18:00:00Z");
        return new MemoriaCliente(id, 910001L, TipoMemoria.DATO, "return_preference", contenido, "mem2-s",
                "prueba.it.mem", fecha, fecha, fecha.plusSeconds(31_536_000L), 0.8d);
    }

    private static ResultadoFuente politica(String id, String texto) {
        return new ResultadoFuente(
                1, 0.9d, id, ColeccionConocimiento.POLICY, "POL-DEVO-002", 4,
                "Política POL-DEVO-002", "Sección 4", texto, null, texto,
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1, 0.9d)
        );
    }

    @Test
    void losConectoresInglesesNoExigenRepetirLaMemoriaPeroLosHechosSi() {
        String valida = "In an earlier conversation the customer was told to use Central Plaza for pickup by appointment.";
        var entregadas = Map.of("memoria:M1", memoria("m-en", "Use Central Plaza. Pickup appointments offered."));
        var salida = new SalidaModelo(true, List.of(frase(valida, "memoria:M1"),
                frase("The customer prefers Airport Plaza.", "memoria:M1")), List.of(), List.of(), "");
        var resultado = Mensajes.conIdioma(Locale.US,
                () -> verificador.verificar(salida, "Pickup", List.of(), Map.of(), entregadas, f -> true));
        assertThat(resultado.respuestaDirecta()).extracting(f -> f.texto())
                .containsExactly(valida, entregadas.get("memoria:M1").contenido());
    }
}

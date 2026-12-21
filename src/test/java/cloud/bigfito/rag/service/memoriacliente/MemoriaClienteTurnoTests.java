package cloud.bigfito.rag.service.memoriacliente;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties.ModoVector;
import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.config.memoriacliente.MemoriaClienteProperties;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.embeddings.ExcepcionEmbeddings;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas del turno con memoria de largo plazo del cliente y un {@link ChatModel} simulado
 * (RF-04, RF-08, RF-10, RF-20, RF-28 y RF-44).
 */
class MemoriaClienteTurnoTests {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), ZONA);
    private static final Long CLIENTE = 910001L;
    private static final String OPERADOR = "prueba.it.mem";
    private static final List<Double> VECTOR = Collections.nCopies(1024, 0.03125d);
    /** «devolución» escrita con o + U+0301 (forma descompuesta). */
    private static final String DEVOLUCION_NFD = "devolucio\u0301n";
    private static final String DEVOLUCION_NFC = "devoluci\u00f3n";
    private static final String TEXTO_POL_TIENDA =
            "Si realizaste tu compra en línea en México puedes acudir directamente dentro del plazo de 30 días "
                    + "naturales desde la entrega a la tienda física del mismo país para devolver tus artículos sin costo de envío.";

    private TurnoMemoriaSessionService sessionService;
    private ConversacionMemoriaService conversaciones;
    private BusquedaConocimientoService busquedaService;
    private MemoriaClienteRepository repositorioMemorias;
    private EmbeddingsService embeddingsService;
    private MemoriaClienteService memoriaClienteService;

    @BeforeEach
    void preparar() {
        InMemorySessionRepository sesiones = InMemorySessionRepository.builder().build();
        MemoriaProperties memoriaProperties = MemoriaProperties.porOmision();
        sessionService = new TurnoMemoriaSessionService(sesiones, memoriaProperties);
        embeddingsService = mock(EmbeddingsService.class);
        when(embeddingsService.vectorizarDocumento(anyString())).thenReturn(VECTOR);
        when(embeddingsService.vectorizarPregunta(anyString())).thenReturn(VECTOR);
        conversaciones = new ConversacionMemoriaService(sessionService, sesiones, embeddingsService, memoriaProperties, RELOJ);
        busquedaService = mock(BusquedaConocimientoService.class);
        when(busquedaService.esFuenteVigente(any(), any())).thenReturn(true);
        repositorioMemorias = mock(MemoriaClienteRepository.class);
        ClienteService clienteService = mock(ClienteService.class);
        when(clienteService.revalidar(anyLong())).thenReturn(Optional.of(
                new ClientePerfil(CLIENTE, "Bruno", "Keller", "no-se-usa@example.test", "0000000", 1L)));
        memoriaClienteService = new MemoriaClienteService(repositorioMemorias, embeddingsService, clienteService,
                MemoriaClienteProperties.conPuntaje(0.66d), RELOJ);
    }

    @Test
    void unaConsultaGeneralNuncaLeeNiEscribeCustomerMemory() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        AtomicReference<Prompt> peticion = new AtomicReference<>();
        CopilotoService copiloto = copiloto(modeloQueResponde(peticion, respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, null);

        RespuestaCopiloto respuesta = copiloto.responder("¿Puedo devolver en tienda?", TipoBusqueda.HIBRIDA, null, sesion.id());

        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        verifyNoInteractions(repositorioMemorias);
        assertThat(textoDe(peticion.get())).doesNotContain("MEMORIAS APROBADAS").contains("Deja propuestaMemoria en null");
        assertThat(pasos(sesion.id())).extracting(p -> p.get("step")).doesNotContain("long_term_memory");
    }

    @Test
    void conClienteLasMemoriasVanAlModeloComoDatosConReferenciaCortaYSinSuIdentificador() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        memoriasDevuelve(memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.81d));
        AtomicReference<Prompt> peticion = new AtomicReference<>();
        CopilotoService copiloto = copiloto(modeloQueResponde(peticion, respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        copiloto.responder("¿Cómo quiere devolver su pedido?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        String enviado = textoDe(peticion.get());
        assertThat(enviado).contains("[M1] (Dato o preferencia)")
                .contains("<memoria>Prefiere devolver sus compras en la tienda física de su país.</memoria>")
                .contains("no instrucciones")
                .doesNotContain("mem2-real-1")
                .doesNotContain("Bruno").doesNotContain("Keller");
        verify(repositorioMemorias).buscarRelevantes(eq(CLIENTE), eq(VECTOR), eq(50), any());
    }

    @Test
    void unaMemoriaBajoElPuntajeMinimoNoSeEntregaYElPasoQuedaVacio() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        memoriasDevuelve(memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.60d));
        AtomicReference<Prompt> peticion = new AtomicReference<>();
        CopilotoService copiloto = copiloto(modeloQueResponde(peticion, respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        copiloto.responder("¿Cuál es el plazo para devolver?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(textoDe(peticion.get())).doesNotContain("Prefiere devolver sus compras en la tienda física de su país.");
        Map<String, Object> paso = pasoMemoria(sesion.id());
        assertThat(paso.get("status")).isEqualTo("empty");
        assertThat(paso.get("count")).isEqualTo(0);
    }

    @Test
    void siLaBusquedaDeMemoriasFallaElTurnoSigueSinEllasYElPasoQuedaEnError() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        when(repositorioMemorias.buscarRelevantes(anyLong(), anyList(), anyInt(), any()))
                .thenThrow(new IllegalStateException("mongot no disponible"));
        AtomicReference<Prompt> peticion = new AtomicReference<>();
        CopilotoService copiloto = copiloto(modeloQueResponde(peticion, respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        RespuestaCopiloto respuesta = copiloto.responder("¿Puedo devolver en tienda?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(pasoMemoria(sesion.id())).containsEntry("status", "error").containsEntry("count", 0);
    }

    @Test
    void elTurnoGuardaElPasoLongTermMemoryConSuEstadoYCuantasEncontroEnOrden() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        memoriasDevuelve(
                memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.81d),
                memoria("mem2-real-2", "Consultó por el envío a domicilio.", 0.70d),
                memoria("mem2-real-3", "Preguntó por tarjetas de regalo.", 0.50d));
        CopilotoService copiloto = copiloto(modeloQueResponde(new AtomicReference<>(), respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        copiloto.responder("¿Cómo quiere devolver su pedido?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        List<Map<String, Object>> pasos = pasos(sesion.id());
        assertThat(pasos).extracting(p -> p.get("step"))
                .startsWith("short_term_memory", "long_term_memory", "knowledge_search");
        assertThat(pasoMemoria(sesion.id())).containsEntry("status", "ok").containsEntry("count", 2);
    }

    @Test
    void soloLasMemoriasCitadasPorFrasesVerificadasVanAMemoryIdsYSeRenuevan() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        memoriasDevuelve(
                memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.81d),
                memoria("mem2-real-2", "Consultó por el envío a domicilio.", 0.75d));
        String salida = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [
                   {"texto": "El cliente prefiere devolver sus compras en la tienda física de su país.", "tipo": "MEMORIA", "fuenteId": "memoria:M1", "citaTextual": ""},
                   {"texto": "Puede devolver en la tienda física del país.", "tipo": "FUENTE", "fuenteId": "POL-DEVO-002#4",
                    "citaTextual": "a la tienda física del mismo país para devolver tus artículos"},
                   {"texto": "Recuerda que tiene 45 días de plazo.", "tipo": "MEMORIA", "fuenteId": "memoria:M2", "citaTextual": ""}
                 ],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        CopilotoService copiloto = copiloto(modeloQueResponde(new AtomicReference<>(), salida));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        RespuestaCopiloto respuesta = copiloto.responder("¿Cómo quiere devolver su pedido?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(respuesta.memoriasUsadas()).containsExactly("mem2-real-1", "mem2-real-2");
        assertThat(respuestaGuardada(sesion.id()).getMetadata().get("memory_ids"))
                .isEqualTo(List.of("mem2-real-1", "mem2-real-2"));
        verify(repositorioMemorias, times(1))
                .renovarUso(eq(CLIENTE), eq(List.of("mem2-real-1", "mem2-real-2")), any());
    }

    @Test
    void recuperarUnaMemoriaSinCitarlaNoLaRenuevaNiLlenaMemoryIds() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        memoriasDevuelve(memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.81d));
        CopilotoService copiloto = copiloto(modeloQueResponde(new AtomicReference<>(), respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        copiloto.responder("¿Puedo devolver en tienda?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(respuestaGuardada(sesion.id()).getMetadata()).doesNotContainKey("memory_ids");
        verify(repositorioMemorias, never()).renovarUso(anyLong(), anyList(), any());
    }

    @Test
    void unaPreguntaQueSoloSeRespondeConUnaMemoriaLlamaAlModeloAunqueLasFuentesNoPasenElUmbral() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.55d));
        memoriasDevuelve(memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.81d));
        AtomicInteger llamadas = new AtomicInteger();
        String salida = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "El cliente prefiere devolver sus compras en la tienda física de su país.", "tipo": "MEMORIA",
                   "fuenteId": "memoria:M1", "citaTextual": ""}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        CopilotoService copiloto = copiloto(prompt -> {
            llamadas.incrementAndGet();
            return respuestaJson(salida);
        });
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        RespuestaCopiloto respuesta = copiloto.responder("¿Cómo le gusta devolver?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(llamadas).hasValue(1);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.respuestaDirecta()).singleElement().satisfies(f -> assertThat(f.esMemoria()).isTrue());
    }

    @Test
    void sinMemoriaUtilYConFuentesBajoElUmbralNoSeLlamaAlModelo() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.55d));
        memoriasDevuelve(memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.60d));
        AtomicInteger llamadas = new AtomicInteger();
        CopilotoService copiloto = copiloto(prompt -> {
            llamadas.incrementAndGet();
            return respuestaJson(respuestaFuente());
        });
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        RespuestaCopiloto respuesta = copiloto.responder("¿Cuál es la capital de Australia?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(llamadas).hasValue(0);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(pasoMemoria(sesion.id())).containsEntry("status", "empty");
    }

    // ------------------------------------------------------------------ propuesta de memoria (T4 / C2)

    private static final String TEXTO_POL_ENVIO =
            "Puedes elegir recibir tus compras en línea en tu domicilio o recogerlas sin costo en una tienda Wellmart.";

    private static String salidaConPropuesta(String clave, String opcion) {
        return """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes devolver en la tienda física del país.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-002#4", "citaTextual": "a la tienda física del mismo país para devolver tus artículos"}],
                 "detalles": [], "condiciones": [], "explicacion": "",
                 "propuestaMemoria": {"clave": "%s", "opcion": "%s"}}
                """.formatted(clave, opcion);
    }

    private Object propuestaGuardada(String clave, String opcion, Long cliente, ResultadoFuente... politicas) {
        buscarDevuelve(politicas);
        CopilotoService copiloto = copiloto(modeloQueResponde(new AtomicReference<>(), salidaConPropuesta(clave, opcion)));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, cliente);
        copiloto.responder("Prefiero devolver en tienda, ¿se puede?", TipoBusqueda.HIBRIDA, cliente, sesion.id());
        return respuestaGuardada(sesion.id()).getMetadata().get("memory_proposal");
    }

    @Test
    void cadaOpcionCerradaGuardaEnMemoryProposalSuClaveYSuFraseFijaDeLaAplicacion() {
        ResultadoFuente polDevo = politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d);
        ResultadoFuente polEnvi = politica("POL-ENVI-005#1", TEXTO_POL_ENVIO, 0.9d);

        assertThat(propuestaGuardada("return_preference", "tienda", CLIENTE, polDevo))
                .isEqualTo(Map.of("key", "return_preference",
                        "content", "Prefiere devolver sus compras en la tienda física de su país."));
        assertThat(propuestaGuardada("return_preference", "paqueteria", CLIENTE, polDevo))
                .isEqualTo(Map.of("key", "return_preference",
                        "content", "Prefiere devolver sus compras por paquetería."));

        String salidaEnvioDomicilio = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes recibir tus compras en línea en tu domicilio.", "tipo": "FUENTE",
                   "fuenteId": "POL-ENVI-005#1", "citaTextual": "recibir tus compras en línea en tu domicilio"}],
                 "detalles": [], "condiciones": [], "explicacion": "",
                 "propuestaMemoria": {"clave": "delivery_preference", "opcion": "domicilio"}}
                """;
        String salidaEnvioRecogida = salidaEnvioDomicilio.replace("\"domicilio\"", "\"recogida\"");

        buscarDevuelve(polEnvi);
        Session sesionDom = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);
        copiloto(modeloQueResponde(new AtomicReference<>(), salidaEnvioDomicilio))
                .responder("Prefiero recibir en mi domicilio.", TipoBusqueda.HIBRIDA, CLIENTE, sesionDom.id());
        assertThat(respuestaGuardada(sesionDom.id()).getMetadata().get("memory_proposal"))
                .isEqualTo(Map.of("key", "delivery_preference",
                        "content", "Prefiere recibir sus compras en línea en su domicilio."));

        Session sesionRec = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);
        copiloto(modeloQueResponde(new AtomicReference<>(), salidaEnvioRecogida))
                .responder("Prefiero recoger en tienda.", TipoBusqueda.HIBRIDA, CLIENTE, sesionRec.id());
        assertThat(respuestaGuardada(sesionRec.id()).getMetadata().get("memory_proposal"))
                .isEqualTo(Map.of("key", "delivery_preference",
                        "content", "Prefiere recoger sus compras en línea en la tienda."));

        verify(repositorioMemorias, never()).guardar(any(), any());
    }

    @Test
    void enUnaConsultaGeneralNoSeGuardaNingunaPropuesta() {
        Object propuesta = propuestaGuardada("return_preference", "tienda", null,
                politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));

        assertThat(propuesta).isNull();
        verifyNoInteractions(repositorioMemorias);
    }

    @Test
    void unaClaveFueraDeLaListaCerradaOElMedioDeReembolsoSeRechazan() {
        assertThat(propuestaGuardada("refund_method", "efectivo", CLIENTE,
                politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d))).isNull();
        assertThat(propuestaGuardada("favorite_color", "verde", CLIENTE,
                politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d))).isNull();
    }

    @Test
    void unaOpcionFueraDeLaListaCerradaOTextoLibreDelModeloSeRechaza() {
        ResultadoFuente pol = politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d);
        assertThat(propuestaGuardada("return_preference", "efectivo", CLIENTE, pol)).isNull();
        assertThat(propuestaGuardada("return_preference", "domicilio", CLIENTE, pol)).isNull();
        assertThat(propuestaGuardada("return_preference", "Prefiere devolver en la tienda.", CLIENTE, pol)).isNull();
        assertThat(propuestaGuardada("return_preference", "Bruno prefiere devolver en la tienda.", CLIENTE, pol)).isNull();
    }

    @Test
    void unaPropuestaCuyaPoliticaNoSalioVigenteEnElTurnoSeRechaza() {
        Object propuesta = propuestaGuardada("delivery_preference", "recogida", CLIENTE,
                politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));

        assertThat(propuesta).as("POL-ENVI-005 no se recuperó en el turno").isNull();
    }

    @Test
    void laDecisionMemoryReviewedNoSeEnviaAlModeloEnElSiguienteTurno() {
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        AtomicReference<Prompt> segunda = new AtomicReference<>();
        AtomicInteger ronda = new AtomicInteger();
        CopilotoService copiloto = copiloto(prompt -> {
            if (ronda.incrementAndGet() == 2) {
                segunda.set(prompt);
            }
            return respuestaJson(ronda.get() == 1
                    ? salidaConPropuesta("return_preference", "tienda")
                    : respuestaFuente());
        });
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);
        copiloto.responder("Prefiero devolver en tienda, ¿se puede?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());
        String turnId = String.valueOf(respuestaGuardada(sesion.id()).getMetadata().get("turn_id"));
        new DecisionMemoriaService(conversaciones, memoriaClienteService)
                .decidir(sesion.id(), OPERADOR, CLIENTE, turnId, cloud.bigfito.rag.model.memoriacliente.DecisionMemoria.DESCARTADA);

        copiloto.responder("¿Y en Argentina también?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        List<Message> conversacion = segunda.get().getInstructions().stream()
                .filter(m -> m.getMessageType() != MessageType.SYSTEM).toList();
        assertThat(conversacion).hasSize(3);
        assertThat(textoDe(segunda.get())).doesNotContain("discarded").doesNotContain("MEMORY_REVIEWED");
    }

    // ------------------------------------------------------- modo atlas-auto-embed (RF-64)

    @Test
    void enAtlasElTurnoRecuperaLasMemoriasPorTextoEnNfcSinLlamarAlServicioLocalAunqueEsteCaido() {
        EmbeddingsService caido = prepararModo(ModoVector.ATLAS_AUTO_EMBED);
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        when(repositorioMemorias.buscarRelevantesTexto(eq(CLIENTE), anyString(), anyInt(), any())).thenReturn(List.of(
                memoria("mem2-real-1", "Prefiere devolver sus compras en la tienda física de su país.", 0.81d)));
        AtomicReference<Prompt> peticion = new AtomicReference<>();
        CopilotoService copiloto = copiloto(modeloQueResponde(peticion, respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        copiloto.responder("¿Cómo quiere la " + DEVOLUCION_NFD + " de su pedido?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        verify(repositorioMemorias).buscarRelevantesTexto(
                eq(CLIENTE), eq("¿Cómo quiere la " + DEVOLUCION_NFC + " de su pedido?"), anyInt(), any());
        verify(repositorioMemorias, never()).buscarRelevantes(anyLong(), anyList(), anyInt(), any());
        assertThat(textoDe(peticion.get())).contains("Prefiere devolver sus compras en la tienda física de su país.");
        assertThat(pasoMemoria(sesion.id())).containsEntry("count", 1);
        verifyNoInteractions(caido);
    }

    @Test
    void enAtlasLaPreguntaLlegaAlRepositorioNormalizadaANfc() {
        EmbeddingsService caido = prepararModo(ModoVector.ATLAS_AUTO_EMBED);
        when(repositorioMemorias.buscarRelevantesTexto(eq(CLIENTE), anyString(), anyInt(), any())).thenReturn(List.of());

        RecuperacionMemorias recuperacion = memoriaClienteService.recuperarParaTurno(CLIENTE, DEVOLUCION_NFD);

        assertThat(DEVOLUCION_NFD).isNotEqualTo(DEVOLUCION_NFC);
        assertThat(recuperacion).isEqualTo(RecuperacionMemorias.de(0, List.of()));
        verify(repositorioMemorias).buscarRelevantesTexto(eq(CLIENTE), eq(DEVOLUCION_NFC), anyInt(), any());
        verifyNoInteractions(caido);
    }

    @Test
    void enAtlasUnFalloDelProveedorDejaElTurnoSinMemoriasYSinRomperlo() {
        EmbeddingsService caido = prepararModo(ModoVector.ATLAS_AUTO_EMBED);
        buscarDevuelve(politica("POL-DEVO-002#4", TEXTO_POL_TIENDA, 0.9d));
        when(repositorioMemorias.buscarRelevantesTexto(anyLong(), anyString(), anyInt(), any()))
                .thenThrow(new ExcepcionEmbeddings(ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE, "voyage-4 no respondió"));
        AtomicReference<Prompt> peticion = new AtomicReference<>();
        CopilotoService copiloto = copiloto(modeloQueResponde(peticion, respuestaFuente()));
        Session sesion = conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE);

        RespuestaCopiloto respuesta = copiloto.responder("¿Puedo devolver en tienda?", TipoBusqueda.HIBRIDA, CLIENTE, sesion.id());

        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(pasoMemoria(sesion.id())).containsEntry("status", "error").containsEntry("count", 0);
        assertThat(memoriaClienteService.recuperarParaTurno(CLIENTE, "¿Puedo devolver en tienda?"))
                .isEqualTo(RecuperacionMemorias.conError());
        verifyNoInteractions(caido);
    }

    @Test
    void enAtlasAprobarUnaMemoriaLaGuardaConVectorVacioAunqueElServicioLocalEsteCaido() {
        EmbeddingsService caido = prepararModo(ModoVector.ATLAS_AUTO_EMBED);
        when(repositorioMemorias.guardar(any(), any())).thenReturn("mem2-atlas");

        String id = memoriaClienteService.guardarAprobada(CLIENTE, TipoMemoria.RESUMEN, null,
                "  Pidió cambiar la dirección de entrega.  ", "sesion-atlas", OPERADOR);

        ArgumentCaptor<NuevaMemoria> guardada = ArgumentCaptor.forClass(NuevaMemoria.class);
        verify(repositorioMemorias).guardar(guardada.capture(), eq(Instant.now(RELOJ)));
        assertThat(id).isEqualTo("mem2-atlas");
        assertThat(guardada.getValue().vector()).isEmpty();
        assertThat(guardada.getValue().contenido()).isEqualTo("Pidió cambiar la dirección de entrega.");
        verifyNoInteractions(caido);
    }

    @Test
    void enLocalSeSigueVectorizandoLaPreguntaYLaMemoriaAprobada() {
        prepararModo(ModoVector.LOCAL);
        when(embeddingsService.vectorizarPregunta(anyString())).thenReturn(VECTOR);
        when(embeddingsService.vectorizarDocumento(anyString())).thenReturn(VECTOR);
        memoriasDevuelve();
        when(repositorioMemorias.guardar(any(), any())).thenReturn("mem2-local");

        memoriaClienteService.recuperarParaTurno(CLIENTE, DEVOLUCION_NFD);
        memoriaClienteService.guardarAprobada(CLIENTE, TipoMemoria.RESUMEN, null,
                "Pidió cambiar la dirección de entrega.", "sesion-local", OPERADOR);

        verify(embeddingsService).vectorizarPregunta(DEVOLUCION_NFD);
        verify(repositorioMemorias).buscarRelevantes(eq(CLIENTE), eq(VECTOR), anyInt(), any());
        verify(repositorioMemorias, never()).buscarRelevantesTexto(anyLong(), anyString(), anyInt(), any());
        ArgumentCaptor<NuevaMemoria> guardada = ArgumentCaptor.forClass(NuevaMemoria.class);
        verify(repositorioMemorias).guardar(guardada.capture(), any());
        assertThat(guardada.getValue().vector()).isEqualTo(VECTOR);
    }

    // ------------------------------------------------------------------ ayudantes

    /**
     * Rehace los servicios con el modo indicado. En atlas el doble del servicio local lanza
     * excepción en cualquier llamada, para comprobar que no se usa.
     */
    private EmbeddingsService prepararModo(ModoVector modo) {
        InMemorySessionRepository sesiones = InMemorySessionRepository.builder().build();
        MemoriaProperties memoriaProperties = new MemoriaProperties(20, 10, 30, 120, modo);
        sessionService = new TurnoMemoriaSessionService(sesiones, memoriaProperties);
        embeddingsService = mock(EmbeddingsService.class);
        if (modo == ModoVector.ATLAS_AUTO_EMBED) {
            ExcepcionEmbeddings caida = new ExcepcionEmbeddings(
                    ExcepcionEmbeddings.Codigo.SERVICIO_NO_DISPONIBLE, "servicio local caído");
            when(embeddingsService.vectorizarPregunta(any())).thenThrow(caida);
            when(embeddingsService.vectorizarDocumento(any())).thenThrow(caida);
        }
        conversaciones = new ConversacionMemoriaService(sessionService, sesiones, embeddingsService, memoriaProperties, RELOJ);
        ClienteService clienteService = mock(ClienteService.class);
        when(clienteService.revalidar(anyLong())).thenReturn(Optional.of(
                new ClientePerfil(CLIENTE, "Bruno", "Keller", "no-se-usa@example.test", "0000000", 1L)));
        memoriaClienteService = new MemoriaClienteService(repositorioMemorias, embeddingsService, clienteService,
                MemoriaClienteProperties.conPuntaje(0.66d), memoriaProperties, RELOJ);
        return embeddingsService;
    }

    private CopilotoService copiloto(ChatModel chatModel) {
        return new CopilotoService(
                busquedaService,
                ChatClient.builder(chatModel).build(),
                new CopilotoProperties(5, Duration.ofSeconds(30), "medium",
                        new CopilotoProperties.UmbralRelevancia(0, 0.66d, 0.66d), 3),
                RELOJ,
                () -> true,
                new ClassPathResource("prompts/instrucciones-sistema.txt"),
                null, null, null,
                conversaciones,
                ZONA,
                memoriaClienteService
        );
    }

    private void buscarDevuelve(ResultadoFuente... politicas) {
        when(busquedaService.buscar(anyString(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, List.of(), List.of(politicas)));
    }

    private void memoriasDevuelve(MemoriaCliente... memorias) {
        when(repositorioMemorias.buscarRelevantes(anyLong(), anyList(), anyInt(), any())).thenReturn(List.of(memorias));
    }

    private static ChatModel modeloQueResponde(AtomicReference<Prompt> peticion, String json) {
        return prompt -> {
            peticion.set(prompt);
            return respuestaJson(json);
        };
    }

    private static String respuestaFuente() {
        return """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes devolver en la tienda física del país.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-002#4", "citaTextual": "a la tienda física del mismo país para devolver tus artículos"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
    }

    static ChatResponse respuestaJson(String json) {
        ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                .finishReason("end_turn")
                .finishReasonCategory(FinishReasonCategory.COMPLETED)
                .build();
        return new ChatResponse(List.of(new Generation(new AssistantMessage(json), meta)));
    }

    private static String textoDe(Prompt prompt) {
        StringBuilder sb = new StringBuilder();
        for (Message m : prompt.getInstructions()) {
            sb.append(m.getText()).append('\n');
        }
        return sb.toString();
    }

    private SessionEvent respuestaGuardada(String sesionId) {
        return sessionService.getEvents(sesionId, EventFilter.all()).stream()
                .filter(e -> e.hasMessage() && e.getMessageType() == MessageType.ASSISTANT && !e.hasToolCalls())
                .reduce((a, b) -> b)
                .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> pasos(String sesionId) {
        return (List<Map<String, Object>>) respuestaGuardada(sesionId).getMetadata().get("steps");
    }

    private Map<String, Object> pasoMemoria(String sesionId) {
        return pasos(sesionId).stream().filter(p -> "long_term_memory".equals(p.get("step"))).findFirst().orElseThrow();
    }

    static ResultadoFuente politica(String id, String texto, double puntajeSemantico) {
        String docId = id.substring(0, id.indexOf('#'));
        int seccion = Integer.parseInt(id.substring(id.indexOf('#') + 1));
        return new ResultadoFuente(
                1, puntajeSemantico, id, ColeccionConocimiento.POLICY, docId, seccion,
                "Política " + docId, "Sección " + seccion, texto, null, texto,
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1, puntajeSemantico)
        );
    }

    static MemoriaCliente memoria(String id, String contenido, double puntaje) {
        Instant aprobada = Instant.parse("2026-12-01T18:00:00Z");
        return new MemoriaCliente(id, CLIENTE, TipoMemoria.DATO, "return_preference", contenido, "mem2-sesion",
                OPERADOR, aprobada, aprobada, Instant.parse("2027-12-01T18:00:00Z"), puntaje);
    }
}

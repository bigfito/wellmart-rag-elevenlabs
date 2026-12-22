package cloud.bigfito.rag.controller.conversacion;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.config.auditoria.AuditoriaWebConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.memoriacliente.PropuestaMemoriaController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.actividad.ServicioEjecucionAgente;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.memoriacliente.CierreConversacionService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import com.jayway.jsonpath.JsonPath;
import com.mongodb.MongoException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Eventos de cliente, conversación y memoria (AUD-03, AUD-04 y AUD-06) sobre el logger real de la bitácora.
 * Después de cada prueba se comprueba que ninguna línea contiene datos personales ni atributos descartados.
 */
@WebMvcTest({ClienteController.class, ConversacionController.class, PropuestaMemoriaController.class})
@WithMockUser(username = "prueba.it.auditoria")
@Import({IdiomaConfig.class, PresentadorEstados.class, OperadorAutenticadoService.class, ControlConcurrenciaConversacion.class,
        AuditoriaWebConfig.class, AuditoriaClienteConversacionTests.Configuracion.class})
class AuditoriaClienteConversacionTests {

    private static final Long CLIENTE = 910001L;
    private static final String OPERADOR = "prueba.it.auditoria";
    private static final String CONSULTA = "Soy Ana Solís y mi tarjeta es 4111111111111111";
    private static final String RESUMEN = "Ana Solís pidió devolver una crema";
    private static final String FRASE = "Prefiere devolver sus compras en la tienda física de su país.";
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ControlConcurrenciaConversacion control;
    @MockitoSpyBean
    private ConversacionMemoriaService conversaciones;
    @MockitoBean
    private CopilotoService copiloto;
    @MockitoBean
    private ClienteService clientes;
    @MockitoBean
    private CierreConversacionService cierres;
    @MockitoBean
    private DecisionMemoriaService decisiones;

    private final ListAppender<ILoggingEvent> registros = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private Level nivelPrevio;

    @TestConfiguration
    static class Configuracion {

        @Bean
        ZoneId wellmartZoneId() {
            return ZONA;
        }

        @Bean
        Clock wellmartClock() {
            return Clock.system(ZONA);
        }

        @Bean
        ConversacionMemoriaService conversacionMemoriaService(Clock reloj) {
            InMemorySessionRepository repositorio = InMemorySessionRepository.builder().build();
            EmbeddingsService embeddings = mock(EmbeddingsService.class);
            when(embeddings.vectorizarDocumento(anyString())).thenReturn(Collections.nCopies(1024, 0.03125d));
            return new ConversacionMemoriaService(
                    new TurnoMemoriaSessionService(repositorio, MemoriaProperties.porOmision()),
                    repositorio, embeddings, MemoriaProperties.porOmision(), reloj);
        }

        @Bean
        ServicioEjecucionAgente servicioEjecucionAgente(
                CopilotoService copiloto, ControlConcurrenciaConversacion control, Clock reloj, ZoneId zona,
                ConversacionMemoriaService memoria) {
            return new ServicioEjecucionAgente(copiloto, control, reloj, zona, memoria);
        }
    }

    @BeforeEach
    void preparar() {
        when(clientes.revalidar(anyLong())).thenReturn(Optional.of(ana()));
        when(copiloto.generarSaludo(any(), any())).thenReturn("Hola, soy Copiloto ROC.");
        when(copiloto.generarDespedida(any())).thenReturn("Gracias, la conversación termina.");
        nivelPrevio = logger.getLevel();
        logger.setLevel(Level.INFO);
        registros.start();
        logger.addAppender(registros);
    }

    @AfterEach
    void ningunaLineaTieneDatosPersonales() {
        logger.detachAppender(registros);
        logger.setLevel(nivelPrevio);
        assertThat(lineas()).isNotEmpty().allSatisfy(linea -> assertThat(linea)
                .startsWith("evento=")
                .contains(" operador=" + OPERADOR + " ")
                .matches("[A-Za-z0-9]+=[^\\s=]+( [A-Za-z0-9]+=[^\\s=]+)*")
                .doesNotContain("atributosOmitidos", "[REDACTADO]")
                .doesNotContainIgnoringCase("Ana", "Solís", "Solis", "correo.demo", "5500010001", "1234_5678", "1234 5678",
                        "5512345678", "4111111111111111",
                        "tarjeta", "devolver", "Prefiere", "crema"));
    }

    // ------------------------------------------------------------ AUD-03

    @ParameterizedTest
    @CsvSource({"correo,ana.solis@correo.demo", "nombre,Ana Solís", "telefono,+52 55 1234 5678"})
    void identificarUnClienteDejaLaBusquedaYLaIdentificacionSinElCriterio(String campo, String criterio) throws Exception {
        identificacion(EstadoIdentificacionCliente.UNICO, List.of(ana()));
        MockHttpSession sesion = sesion("conv-anterior");
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 7L);

        enviar(post("/clientes/identificar").param("campo", campo).param("criterio", criterio), sesion);

        assertThat(lineas()).hasSize(2);
        assertThat(lineas().get(0)).startsWith("evento=CLIENTE_BUSCADO categoria=CLIENTE resultado=OK ")
                .endsWith(" campo=" + campo + " estado=UNICO resultados=1");
        assertThat(lineas().get(1)).startsWith("evento=CLIENTE_IDENTIFICADO categoria=CLIENTE resultado=OK ")
                .endsWith(" clienteId=910001 conversacionId=- campo=" + campo);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoIdentificacionCliente.class, names = "UNICO", mode = EnumSource.Mode.EXCLUDE)
    void unaBusquedaSinClienteUnicoSoloRegistraLaBusqueda(EstadoIdentificacionCliente estado) throws Exception {
        List<ClientePerfil> coincidencias = estado == EstadoIdentificacionCliente.VARIOS ? List.of(ana(), ana()) : List.of();
        identificacion(estado, coincidencias);

        enviar(post("/clientes/identificar").param("campo", "nombre").param("criterio", "Ana"), new MockHttpSession());

        assertThat(unica()).startsWith("evento=CLIENTE_BUSCADO categoria=CLIENTE resultado="
                        + (estado == EstadoIdentificacionCliente.ERROR ? "ERROR " : "OK "))
                .endsWith(" campo=nombre estado=" + estado + " resultados=" + coincidencias.size());
    }

    @Test
    void unCampoDesconocidoNoLlegaALaBitacora() throws Exception {
        identificacion(EstadoIdentificacionCliente.INVALIDO, List.of());

        enviar(post("/clientes/identificar").param("campo", "Ana Solís").param("criterio", "x"), new MockHttpSession());

        assertThat(unica()).contains(" campo=no_valido ");
    }

    @Test
    void seleccionarRegistraElResultadoYSuMotivo() throws Exception {
        enviar(post("/clientes/seleccionar").param("clienteId", "910001"), new MockHttpSession());
        enviar(post("/clientes/seleccionar").param("clienteId", "Ana Solís"), new MockHttpSession());
        when(clientes.revalidar(anyLong())).thenReturn(Optional.empty());
        enviar(post("/clientes/seleccionar").param("clienteId", "5"), new MockHttpSession());
        when(clientes.revalidar(anyLong())).thenThrow(new ExcepcionDatosCliente());
        enviar(post("/clientes/seleccionar").param("clienteId", "6"), new MockHttpSession());

        assertThat(lineas()).hasSize(4).allMatch(linea -> linea.startsWith("evento=CLIENTE_SELECCIONADO "));
        assertThat(lineas().get(0)).contains("resultado=OK ").endsWith(" clienteId=910001 conversacionId=-");
        assertThat(lineas().get(1)).contains("resultado=RECHAZADO ", " clienteId=- ").endsWith(" motivo=cliente_no_valido");
        assertThat(lineas().get(2)).contains("resultado=RECHAZADO ", " clienteId=5 ").endsWith(" motivo=cliente_no_encontrado");
        assertThat(lineas().get(3)).contains("resultado=ERROR ", " clienteId=6 ").endsWith(" motivo=datos_no_disponibles");
    }

    @ParameterizedTest
    @CsvSource({"cambiar,CLIENTE_CAMBIADO", "quitar,CLIENTE_QUITADO"})
    void soltarAlClienteConservaElIdentificadorPrevio(String accion, String evento) throws Exception {
        MockHttpSession sesion = sesion("conv-1");
        enviar(post("/clientes/" + accion), sesion);
        enviar(post("/clientes/" + accion), sesion);

        assertThat(lineas()).hasSize(2).allMatch(linea -> linea.startsWith("evento=" + evento + " categoria=CLIENTE resultado=OK "));
        assertThat(lineas().get(0)).endsWith(" clienteId=910001 conversacionId=conv-1");
        assertThat(lineas().get(1)).endsWith(" clienteId=- conversacionId=-");
    }

    // ------------------------------------------------------------ AUD-04: conexión

    @Test
    void conectarSinClienteQuedaRechazado() throws Exception {
        enviar(post("/home/conectar"), new MockHttpSession());

        assertThat(unica()).startsWith("evento=AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE categoria=CONVERSACION resultado=RECHAZADO ")
                .endsWith(" clienteId=- conversacionId=- motivo=cliente_requerido");
    }

    @Test
    void conectarRegistraLaConversacionNueva() throws Exception {
        MockHttpSession sesion = sesion(null);
        enviar(post("/home/conectar"), sesion);

        assertThat(unica()).startsWith("evento=AGENTE_CONECTADO categoria=CONVERSACION resultado=OK ")
                .endsWith(" clienteId=910001 conversacionId=" + sesion.getAttribute(ConversacionController.CONVERSACION_SESION));
    }

    @Test
    void unFalloAlConectarIndicaSuMotivo() throws Exception {
        when(copiloto.generarSaludo(any(), any())).thenThrow(new IllegalStateException("Ana Solís")).thenReturn("Hola.");
        enviar(post("/home/conectar"), sesion(null));
        doThrow(new MongoException("Ana Solís")).when(conversaciones).asegurarConversacionConIdReservado(any(), any(), any());
        enviar(post("/home/conectar"), sesion(null));

        assertThat(lineas()).hasSize(2).allMatch(linea -> linea.startsWith("evento=AGENTE_CONECTADO categoria=CONVERSACION resultado=ERROR "));
        assertThat(lineas().get(0)).endsWith(" motivo=saludo_no_disponible");
        assertThat(lineas().get(1)).endsWith(" motivo=datos_no_disponibles");
    }

    @Test
    void siCambiaElClienteDuranteElSaludoLaConexionSeRechaza() throws Exception {
        MockHttpSession sesion = sesion(null);
        when(copiloto.generarSaludo(any(), any())).thenAnswer(inv -> {
            sesion.setAttribute(ClienteController.CLIENTE_SESION, 7L);
            return "Hola.";
        });
        enviar(post("/home/conectar"), sesion);

        assertThat(unica()).startsWith("evento=AGENTE_CONECTADO categoria=CONVERSACION resultado=RECHAZADO ")
                .contains(" clienteId=910001 ").endsWith(" motivo=contexto_desactualizado");
    }

    // ------------------------------------------------------------ AUD-04 y AUD-06: cierre

    @Test
    void desconectarYGuardarCuentaUnSoloCierreYUnaMemoria() throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        when(cierres.preparar(eq(id), anyString(), any())).thenReturn(new CierrePendiente(id, 5L, RESUMEN));
        String memoriaId = "mem-" + UUID.randomUUID();
        when(cierres.guardarResumen(any(), eq(id), anyString(), any())).thenReturn(memoriaId);

        enviar(post("/home/desconectar").param("conversacionId", id), sesion);
        enviar(post("/home/desconectar/guardar").param("conversacionId", id).param("version", "5"), sesion);

        assertThat(lineas()).hasSize(2);
        assertThat(lineas().get(0)).startsWith("evento=AGENTE_DESCONECTADO categoria=CONVERSACION resultado=OK ")
                .endsWith(" clienteId=910001 conversacionId=" + id + " conResumen=true");
        assertThat(lineas().get(1)).startsWith("evento=MEMORIA_APROBADA categoria=MEMORIA resultado=OK ")
                .endsWith(" conversacionId=" + id + " clave=resumen_conversacion memoriaId=" + memoriaId);
    }

    @Test
    void desconectarYDescartarRegistraElDescarte() throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        when(cierres.preparar(eq(id), anyString(), any())).thenReturn(new CierrePendiente(id, 5L, RESUMEN));

        enviar(post("/home/desconectar").param("conversacionId", id), sesion);
        enviar(post("/home/desconectar/sin-guardar").param("conversacionId", id).param("version", "5"), sesion);
        enviar(post("/home/desconectar/sin-guardar").param("conversacionId", id).param("version", "5"), sesion);

        assertThat(lineas()).hasSize(2);
        assertThat(lineas().get(1)).startsWith("evento=MEMORIA_DESCARTADA categoria=MEMORIA resultado=OK ")
                .endsWith(" conversacionId=" + id + " clave=resumen_conversacion");
    }

    @Test
    void desconectarSinResumenLoIndica() throws Exception {
        String id = conversacion();
        when(cierres.preparar(eq(id), anyString(), any()))
                .thenThrow(new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.SIN_TURNOS, "Ana Solís"));

        enviar(post("/home/desconectar").param("conversacionId", id), sesion(id));

        assertThat(unica()).startsWith("evento=AGENTE_DESCONECTADO ").endsWith(" conResumen=false");
    }

    @Test
    void siLaSesionSeCierraAlPrepararElResumenSeLiberaElBloqueoYQuedaElCierre() throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        when(cierres.preparar(eq(id), anyString(), any())).thenAnswer(inv -> {
            sesion.invalidate();
            return new CierrePendiente(id, 5L, RESUMEN);
        });
        try {
            enviar(post("/home/desconectar").param("conversacionId", id), sesion);
        } catch (Exception ex) {
            // La sesión ya no existe: la petición falla igual que antes de auditarla.
        }

        assertThat(control.intentarAdquirir(id)).isTrue();
        control.liberar(id);
        assertThat(unica()).startsWith("evento=AGENTE_DESCONECTADO categoria=CONVERSACION resultado=OK ")
                .contains(" clienteId=- conversacionId=" + id);
    }

    @Test
    void unCierreQueNoSePudoGuardarQuedaComoError() throws Exception {
        String id = conversacion();
        doThrow(new MongoException("Ana Solís")).when(conversaciones).registrarEventoConexionAgente(
                eq(id), eq(ConversacionMemoriaService.EVENTO_AGENT_DISCONNECTED), anyString());

        enviar(post("/home/desconectar").param("conversacionId", id), sesion(id));

        assertThat(unica()).startsWith("evento=AGENTE_DESCONECTADO categoria=CONVERSACION resultado=ERROR ")
                .endsWith(" motivo=datos_no_disponibles");
    }

    @Test
    void terminarYGuardarRegistraLaMemoriaYElCierre() throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        sesion.setAttribute(CierrePendiente.ATRIBUTO_SESION, new CierrePendiente(id, 5L, RESUMEN));
        when(cierres.guardarResumen(any(), eq(id), anyString(), any())).thenReturn("mem-1");

        enviar(post("/home/terminar/guardar"), sesion);

        assertThat(lineas()).hasSize(2);
        assertThat(lineas().get(0)).startsWith("evento=MEMORIA_APROBADA ").endsWith(" clave=resumen_conversacion memoriaId=mem-1");
        assertThat(lineas().get(1)).startsWith("evento=AGENTE_DESCONECTADO ").endsWith(" conResumen=true");
    }

    @ParameterizedTest
    @CsvSource({"true,2", "false,1"})
    void terminarSinGuardarSoloDescartaSiHabiaUnResumen(boolean habia, int esperadas) throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        if (habia) {
            sesion.setAttribute(CierrePendiente.ATRIBUTO_SESION, new CierrePendiente(id, 5L, RESUMEN));
        }
        enviar(post("/home/terminar/sin-guardar"), sesion);

        assertThat(lineas()).hasSize(esperadas);
        assertThat(lineas().getFirst()).startsWith("evento=AGENTE_DESCONECTADO ").endsWith(" conResumen=false");
        assertThat(lineas().getLast()).startsWith(habia ? "evento=MEMORIA_DESCARTADA " : "evento=AGENTE_DESCONECTADO ");
    }

    @Test
    void unResumenQueNoSeGuardaIndicaElMotivo() throws Exception {
        String id = conversacion();
        when(cierres.guardarResumen(any(), eq(id), anyString(), any()))
                .thenThrow(new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.RESUMEN_NO_VIGENTE, "Ana Solís"))
                .thenThrow(new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE, "Ana Solís"))
                .thenThrow(new MongoException("Ana Solís"));
        for (int i = 0; i < 3; i++) {
            MockHttpSession sesion = sesion(id);
            sesion.setAttribute(CierrePendiente.ATRIBUTO_SESION, new CierrePendiente(id, 5L, RESUMEN));
            enviar(post("/home/terminar/guardar"), sesion);
        }

        assertThat(lineas()).hasSize(3).allMatch(linea -> linea.startsWith("evento=MEMORIA_APROBADA "));
        assertThat(lineas().get(0)).contains("resultado=RECHAZADO ").endsWith(" motivo=resumen_no_vigente");
        assertThat(lineas().get(1)).contains("resultado=ERROR ").endsWith(" motivo=vector_no_disponible");
        assertThat(lineas().get(2)).contains("resultado=ERROR ").endsWith(" motivo=datos_no_disponibles");
    }

    // ------------------------------------------------------------ AUD-04: turnos

    @Test
    void unTurnoClasicoSeRegistraUnaVezAunqueElModeloFalle() throws Exception {
        String id = conversacion();
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenThrow(new IllegalStateException("Ana Solís"));

        enviar(post("/home").param("consulta", CONSULTA).param("modo", "texto").param("conversacionId", id), sesion(id));

        assertThat(unica()).startsWith("evento=TURNO_INICIADO categoria=CONVERSACION resultado=OK ")
                .endsWith(" clienteId=910001 conversacionId=" + id + " modalidad=texto modo=clasico");
    }

    @Test
    void losRechazosDelTurnoClasicoIndicanElMotivo() throws Exception {
        String id = conversacion();
        enviar(post("/home").param("consulta", CONSULTA), new MockHttpSession());
        enviar(post("/home").param("consulta", CONSULTA).param("conversacionId", "Ana Solís"), sesion(id));
        enviar(post("/home").param("consulta", CONSULTA), sesion(null));
        enviar(post("/home").param("consulta", " ").param("conversacionId", id), sesion(id));
        control.intentarAdquirir(id);
        try {
            enviar(post("/home").param("consulta", CONSULTA).param("conversacionId", id), sesion(id));
        } finally {
            control.liberar(id);
        }

        assertThat(lineas()).allMatch(linea -> linea.startsWith("evento=TURNO_INICIADO categoria=CONVERSACION resultado=RECHAZADO ")
                && linea.contains(" modalidad=hibrida modo=clasico motivo="));
        assertThat(motivos()).containsExactly(
                "cliente_requerido", "contexto_desactualizado", "desconectado", "consulta_vacia", "turno_en_curso");
    }

    @Test
    void unTurnoEnVivoRegistraSuInicioLaRecuperacionYLaCancelacion() throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        String envio = UUID.randomUUID().toString();
        CountDownLatch enCurso = new CountDownLatch(1);
        CountDownLatch terminar = new CountDownLatch(1);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            enCurso.countDown();
            terminar.await(10, TimeUnit.SECONDS);
            throw new IllegalStateException("Ana Solís");
        });
        try {
            String cuerpo = enviar(ejecucion(id, envio), sesion);
            String executionId = JsonPath.read(cuerpo, "$.executionId");
            assertThat(enCurso.await(10, TimeUnit.SECONDS)).isTrue();
            // El reenvío devuelve la misma ejecución; otro envío choca con el turno en curso.
            enviar(ejecucion(id, envio), sesion);
            enviar(ejecucion(id, UUID.randomUUID().toString()), sesion);
            mockMvc.perform(get("/home/ejecuciones/" + executionId).session(sesion));
            enviar(post("/home/ejecuciones/" + executionId + "/cancelacion"), sesion);
            mockMvc.perform(get("/home/ejecuciones/" + executionId).session(sesion));

            String fijos = " clienteId=910001 conversacionId=" + id;
            assertThat(lineas()).hasSize(5);
            assertThat(lineas().get(0)).startsWith("evento=TURNO_INICIADO categoria=CONVERSACION resultado=OK ")
                    .endsWith(fijos + " executionId=" + executionId + " modalidad=hibrida modo=sse");
            assertThat(lineas().get(1)).startsWith("evento=TURNO_INICIADO categoria=CONVERSACION resultado=RECHAZADO ")
                    .endsWith(" modo=sse motivo=turno_en_curso");
            assertThat(lineas().get(2)).startsWith("evento=TURNO_RECUPERADO categoria=CONVERSACION resultado=OK ")
                    .endsWith(fijos + " estado=RUNNING executionId=" + executionId);
            assertThat(lineas().get(3)).startsWith("evento=TURNO_CANCELADO categoria=CONVERSACION resultado=OK ")
                    .endsWith(fijos + " executionId=" + executionId);
            assertThat(lineas().get(4)).startsWith("evento=TURNO_RECUPERADO ").contains(" estado=CANCELADA ");
        } finally {
            terminar.countDown();
        }
    }

    @Test
    void unaCancelacionQueNoSePudoGuardarQuedaComoError() throws Exception {
        String id = conversacion();
        MockHttpSession sesion = sesion(id);
        CountDownLatch terminar = new CountDownLatch(1);
        when(copiloto.responder(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
            terminar.await(10, TimeUnit.SECONDS);
            throw new IllegalStateException("fallo");
        });
        doThrow(new MongoException("Ana Solís")).when(conversaciones)
                .marcarPreguntaCancelada(any(), any(), anyBoolean(), any(), any(), any());
        try {
            String executionId = JsonPath.read(enviar(ejecucion(id, UUID.randomUUID().toString()), sesion), "$.executionId");
            enviar(post("/home/ejecuciones/" + executionId + "/cancelacion"), sesion);

            assertThat(lineas().getLast()).startsWith("evento=TURNO_CANCELADO categoria=CONVERSACION resultado=ERROR ")
                    .endsWith(" motivo=cancelacion_no_confirmada");
        } finally {
            terminar.countDown();
        }
    }

    @Test
    void losRechazosEnVivoNoCopianLoQueLlegaDelNavegador() throws Exception {
        String id = conversacion();
        enviar(ejecucion("x", "y"), new MockHttpSession());
        enviar(ejecucion("Ana Solís", "y"), sesion(id));
        enviar(post("/home/ejecuciones/{id}/cancelacion", "Ana Solís"), sesion(id));
        mockMvc.perform(get("/home/ejecuciones/{id}", "Ana Solís").session(sesion(id)));
        mockMvc.perform(get("/home/ejecuciones/{id}", UUID.randomUUID().toString()).session(sesion(id)));

        assertThat(lineas()).hasSize(5).allMatch(linea -> linea.contains(" resultado=RECHAZADO "));
        assertThat(motivos()).containsExactly(
                "cliente_requerido", "contexto_desactualizado", "no_encontrada", "no_encontrada", "no_encontrada");
        assertThat(lineas().get(2)).startsWith("evento=TURNO_CANCELADO ").contains(" executionId=no_valido ");
        assertThat(lineas().get(3)).startsWith("evento=TURNO_RECUPERADO ").contains(" executionId=no_valido ");
    }

    // ------------------------------------------------------------ AUD-06: propuestas

    @ParameterizedTest
    @CsvSource({"approved,APROBADA,MEMORIA_APROBADA", "discarded,DESCARTADA,MEMORIA_DESCARTADA"})
    void decidirUnaPropuestaRegistraSuClaveYNoLaFrase(String codigo, DecisionMemoria decision, String evento) throws Exception {
        when(decisiones.decidir(any(), anyString(), any(), any(), any()))
                .thenReturn(new ResultadoDecisionMemoria(decision, false, FRASE))
                .thenReturn(new ResultadoDecisionMemoria(decision, true, FRASE));
        MockHttpSession sesion = sesion("conv-1");
        enviar(decidir(codigo), sesion);
        enviar(decidir(codigo), sesion);

        assertThat(lineas()).hasSize(2).allMatch(linea -> linea.startsWith("evento=" + evento + " categoria=MEMORIA "));
        assertThat(lineas().get(0)).contains("resultado=OK ")
                .endsWith(" clienteId=910001 conversacionId=conv-1 clave=return_preference");
        assertThat(lineas().get(1)).contains("resultado=RECHAZADO ")
                .endsWith(" clave=return_preference motivo=propuesta_ya_decidida");
    }

    @Test
    void unaDecisionQueNoSeAplicaIndicaElMotivo() throws Exception {
        when(decisiones.decidir(any(), anyString(), any(), any(), any()))
                .thenThrow(new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.PROPUESTA_NO_PERMITIDA, "Ana Solís"))
                .thenThrow(new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE, "Ana Solís"))
                .thenThrow(new MongoException("Ana Solís"));
        MockHttpSession sesion = sesion("conv-1");
        for (int i = 0; i < 3; i++) {
            enviar(decidir("approved"), sesion);
        }
        control.intentarAdquirir("conv-1");
        try {
            enviar(decidir("approved"), sesion);
        } finally {
            control.liberar("conv-1");
        }
        enviar(decidir("Ana Solís"), sesion);

        assertThat(motivos()).containsExactly("propuesta_no_permitida", "vector_no_disponible", "datos_no_disponibles",
                "turno_en_curso", "decision_no_valida");
        assertThat(lineas()).extracting(linea -> linea.replaceAll(".* resultado=(\\w+) .*", "$1"))
                .containsExactly("RECHAZADO", "ERROR", "ERROR", "RECHAZADO", "RECHAZADO");
        assertThat(lineas().getLast()).startsWith("evento=MEMORIA_DESCARTADA ");
    }

    // ------------------------------------------------------------ apoyo

    private static ClientePerfil ana() {
        return new ClientePerfil(CLIENTE, "Ana", "Solís", "ana.solis@correo.demo", "+525500010001", 1L);
    }

    private void identificacion(EstadoIdentificacionCliente estado, List<ClientePerfil> coincidencias) {
        when(clientes.identificar(any(), any())).thenReturn(
                ResultadoIdentificacionCliente.de(estado, coincidencias, "Encontramos a Ana Solís"));
    }

    private String conversacion() {
        return conversaciones.asegurarConversacionActiva(null, OPERADOR, CLIENTE).id();
    }

    private static MockHttpSession sesion(String conversacionId) {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, CLIENTE);
        if (conversacionId != null) {
            sesion.setAttribute(ConversacionController.CONVERSACION_SESION, conversacionId);
        }
        return sesion;
    }

    private static MockHttpServletRequestBuilder ejecucion(String conversacionId, String envioId) {
        return post("/home/ejecuciones").param("consulta", CONSULTA).param("conversacionId", conversacionId)
                .param("envioId", envioId);
    }

    private static MockHttpServletRequestBuilder decidir(String decision) {
        return post("/memoria-cliente/decision").param("turnId", "Ana Solís").param("decision", decision);
    }

    private String enviar(MockHttpServletRequestBuilder peticion, MockHttpSession sesion) throws Exception {
        return mockMvc.perform(peticion.session(sesion).with(csrf())).andReturn().getResponse().getContentAsString();
    }

    private String unica() {
        assertThat(lineas()).hasSize(1);
        return lineas().getFirst();
    }

    private List<String> motivos() {
        return lineas().stream().map(linea -> linea.replaceAll(".* motivo=", "")).toList();
    }

    private List<String> lineas() {
        return List.copyOf(registros.list).stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}

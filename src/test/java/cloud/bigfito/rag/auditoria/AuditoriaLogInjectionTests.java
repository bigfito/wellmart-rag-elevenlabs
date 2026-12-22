package cloud.bigfito.rag.auditoria;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.auditoria.AuditoriaWebConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.controller.catalogo.PoliticasController;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.controller.historial.HistorialController;
import cloud.bigfito.rag.controller.idioma.IdiomaController;
import cloud.bigfito.rag.controller.pedido.PedidoController;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.actividad.ServicioEjecucionAgente;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoria.TurnoMemoriaSessionService;
import cloud.bigfito.rag.service.memoriacliente.CierreConversacionService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AUD-08 (E5): ningún payload adversarial (saltos de línea, tabuladores, caracteres de control,
 * secuencias percent-encoded o suplantación de campos) puede partir una línea de la bitácora,
 * duplicar el campo {@code evento=} ni falsificar {@code evento=LOGIN_OK} u {@code operador=admin}.
 * El endpoint real de cancelación es {@code /home/ejecuciones/{id}/cancelacion}.
 */
@WebMvcTest(controllers = {IdiomaController.class, ClienteController.class, ConversacionController.class,
        HistorialController.class, FaqsController.class, PoliticasController.class, PedidoController.class},
        properties = "wellmart.acceso.intentos.maximo=100")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SeguridadConfig.class, IdiomaConfig.class, AuditoriaWebConfig.class, AuditoriaOperativaService.class,
        OperadorAutenticadoService.class, PresentadorEstados.class, ControlConcurrenciaConversacion.class,
        AuditoriaLogInjectionTests.Configuracion.class})
class AuditoriaLogInjectionTests {

    private static final String SUPLANTACION = "evento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin";
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserDetailsService usuarios;
    @MockitoBean
    private ClienteService clientes;
    @MockitoBean
    private PedidoService pedidos;
    @MockitoBean
    private HistorialService historial;
    @MockitoBean
    private CatalogoFaqService faqs;
    @MockitoBean
    private CatalogoPoliticaService politicas;
    @MockitoBean
    private CopilotoService copiloto;
    @MockitoBean
    private CierreConversacionService cierres;
    @MockitoBean
    private DecisionMemoriaService decisiones;

    private final Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private final ListAppender<ILoggingEvent> captura = new ListAppender<>();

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
    void iniciarCaptura() {
        MDC.clear();
        when(clientes.revalidar(10L)).thenReturn(Optional.of(
                new ClientePerfil(10L, "Ana", "Solís", "ana.solis@correo.demo", "+525598765432", 1L)));
        when(historial.tamanoValido(anyInt())).thenReturn(50);
        when(historial.buscar(anyLong(), anyString(), any(), anyInt(), anyInt()))
                .thenReturn(new HistorialService.ResultadoBusqueda(
                        new PaginaConversaciones(List.of(), 1, 50, 0, 0, true), null));
        when(historial.abrir(anyString(), anyLong())).thenReturn(Optional.empty());
        when(pedidos.detalleDeCliente(anyString(), eq(10L))).thenReturn(Optional.empty());
        when(faqs.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 0, 1, 25)));
        when(politicas.consultar(any())).thenReturn(CatalogoPoliticaService.Resultado.catalogo(
                new PaginaPoliticas(List.of(), 0, 1, 25)));
        captura.start();
        logger.addAppender(captura);
    }

    @AfterEach
    void unaSolaLineaPorEventoSinSuplantacion() {
        try {
            assertThat(lineas()).isNotEmpty().allSatisfy(linea -> {
                assertThat(linea).startsWith("evento=");
                assertThat(linea).doesNotContain("\r", "\n", "\t").doesNotContainPattern("[\\p{Cntrl}]");
                assertThat(linea.split("evento=", -1)).hasSize(2);
                assertThat(linea).doesNotContain("evento=LOGIN_OK", "operador=admin", "atributosOmitidos");
                assertThat(linea).matches("[A-Za-z0-9]+=[^\\s=]+( [A-Za-z0-9]+=[^\\s=]+)*");
            });
        } finally {
            logger.detachAppender(captura);
            captura.stop();
            MDC.clear();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "inyeccion\r\nevento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin",
            "inyeccion\nevento=LOGIN_OK",
            "inyeccion\revento=LOGIN_OK",
            "inyeccion\tevento=LOGIN_OK",
            "inyeccion\u0000\u001B\u0007evento=LOGIN_OK",
            "inyeccion%0d%0aevento=LOGIN_OK",
            SUPLANTACION})
    void usernameDelLoginNoParteLaLineaNiSuplantaElEvento(String payload) throws Exception {
        when(usuarios.loadUserByUsername(payload)).thenThrow(new UsernameNotFoundException("inexistente"));

        mvc.perform(post("/login").with(csrf()).param("username", payload).param("password", "x"))
                .andExpect(redirectedUrl("/login?error"));

        assertThat(una()).startsWith("evento=LOGIN_FAIL categoria=ACCESO resultado=RECHAZADO ")
                .contains("operador=").doesNotContain("evento=LOGIN_OK", "operador=admin");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "inyeccion\r\nevento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin",
            "inyeccion\nevento=LOGIN_OK",
            "inyeccion\revento=LOGIN_OK",
            "inyeccion\tevento=LOGIN_OK",
            "inyeccion\u0000\u001B\u0007evento=LOGIN_OK",
            "inyeccion%0d%0aevento=LOGIN_OK",
            SUPLANTACION})
    void criterioDeIdentificacionNoLlegaALaBitacora(String payload) throws Exception {
        when(clientes.identificar(any(), any())).thenReturn(
                ResultadoIdentificacionCliente.de(EstadoIdentificacionCliente.VARIOS, List.of(), "varios"));

        mvc.perform(post("/clientes/identificar").with(user("op01")).with(csrf())
                .param("campo", "nombre").param("criterio", payload));

        assertThat(una()).startsWith("evento=CLIENTE_BUSCADO categoria=CLIENTE resultado=OK ")
                .endsWith(" campo=nombre estado=VARIOS resultados=0");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "inyeccion\r\nevento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin",
            "inyeccion\nevento=LOGIN_OK",
            "inyeccion\revento=LOGIN_OK",
            "inyeccion\tevento=LOGIN_OK",
            "inyeccion\u0000\u001B\u0007evento=LOGIN_OK",
            "inyeccion%0d%0aevento=LOGIN_OK",
            SUPLANTACION})
    void consultaDeHomeNoApareceEnLosRechazosDelTurno(String payload) throws Exception {
        mvc.perform(post("/home").with(user("op01")).with(csrf()).session(new MockHttpSession())
                .param("consulta", payload));
        MockHttpSession sesion = sesionCliente();
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, "conv-1");
        mvc.perform(post("/home").with(user("op01")).with(csrf()).session(sesion)
                .param("consulta", payload).param("conversacionId", payload));

        assertThat(lineas()).hasSize(2)
                .allMatch(linea -> linea.startsWith("evento=TURNO_INICIADO categoria=CONVERSACION resultado=RECHAZADO "))
                .noneMatch(linea -> linea.contains("inyeccion"));
        assertThat(lineas().get(0)).endsWith(" motivo=cliente_requerido");
        assertThat(lineas().get(1)).endsWith(" motivo=contexto_desactualizado");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "inyeccion\r\nevento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin",
            "inyeccion\nevento=LOGIN_OK",
            "inyeccion\revento=LOGIN_OK",
            "inyeccion\tevento=LOGIN_OK",
            "inyeccion\u0000\u001B\u0007evento=LOGIN_OK",
            "inyeccion%0d%0aevento=LOGIN_OK",
            SUPLANTACION})
    void consultaDeHistorialFaqsYPoliticasSoloDejaAccionBuscar(String payload) throws Exception {
        MockHttpSession sesion = sesionCliente();

        mvc.perform(get("/historial").with(user("op01")).session(sesion).param("consulta", payload))
                .andExpect(status().isOk());
        mvc.perform(get("/historial/panel").with(user("op01")).session(sesion).param("consulta", payload))
                .andExpect(status().isOk());
        mvc.perform(get("/faqs").with(user("op01")).session(sesion).param("consulta", payload))
                .andExpect(status().isOk());
        mvc.perform(get("/politicas").with(user("op01")).session(sesion).param("consulta", payload))
                .andExpect(status().isOk());

        assertThat(lineas()).hasSize(4).noneMatch(linea -> linea.contains("inyeccion"));
        assertThat(lineas().get(0)).startsWith("evento=HISTORIAL_BUSCADO ").contains("vista=pagina");
        assertThat(lineas().get(1)).startsWith("evento=HISTORIAL_BUSCADO ").contains("vista=panel");
        assertThat(lineas().get(2)).startsWith("evento=CATALOGO_FAQ_CONSULTADO ").contains("accion=buscar");
        assertThat(lineas().get(3)).startsWith("evento=CATALOGO_POLITICA_CONSULTADA ").contains("accion=buscar");
    }

    @ParameterizedTest
    @ValueSource(strings = {"inyeccion\tevento=LOGIN_OK", SUPLANTACION})
    void folioDePedidoNoParteLaLinea(String payload) throws Exception {
        mvc.perform(get("/pedidos/{folio}", payload).with(user("op01")).session(sesionCliente()))
                .andExpect(status().isOk());

        assertThat(una()).startsWith("evento=PEDIDO_DETALLE_CONSULTADO categoria=PEDIDOS resultado=RECHAZADO ")
                .contains("clienteId=10", "motivo=pedido_no_encontrado");
    }

    @ParameterizedTest
    @ValueSource(strings = {"inyeccion\tevento=LOGIN_OK", SUPLANTACION})
    void executionIdDeCancelacionQuedaComoNoValido(String payload) throws Exception {
        MockHttpSession sesion = sesionCliente();
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, "conv-1");

        mvc.perform(post("/home/ejecuciones/{id}/cancelacion", payload).with(user("op01")).with(csrf()).session(sesion));

        assertThat(una()).startsWith("evento=TURNO_CANCELADO categoria=CONVERSACION resultado=RECHAZADO ")
                .contains(" executionId=no_valido ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"inyeccion\tevento=LOGIN_OK", SUPLANTACION})
    void conversacionIdDeHistorialNoParteLaLinea(String payload) throws Exception {
        mvc.perform(get("/historial/{id}", payload).with(user("op01")).session(sesionCliente()))
                .andExpect(status().isNotFound());

        assertThat(una()).startsWith("evento=HISTORIAL_CONVERSACION_ABIERTA categoria=HISTORIAL resultado=RECHAZADO ")
                .contains("motivo=conversacion_no_encontrada");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "inyeccion\r\nevento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin",
            "inyeccion\nevento=LOGIN_OK",
            "inyeccion\revento=LOGIN_OK",
            "inyeccion\tevento=LOGIN_OK",
            "inyeccion\u0000\u001B\u0007evento=LOGIN_OK",
            "inyeccion%0d%0aevento=LOGIN_OK",
            SUPLANTACION})
    void langDeIdiomaSoloRegistraElValorNormalizado(String payload) throws Exception {
        mvc.perform(post("/idioma").with(user("op01")).with(csrf()).param("lang", payload))
                .andExpect(status().isSeeOther());

        assertThat(una()).startsWith("evento=IDIOMA_CAMBIADO categoria=IDIOMA resultado=OK ")
                .endsWith(" idioma=es").doesNotContain("inyeccion");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "inyeccion\r\nevento=LOGIN_OK categoria=ACCESO resultado=OK operador=admin",
            "inyeccion\nevento=LOGIN_OK",
            "inyeccion\revento=LOGIN_OK",
            "inyeccion\tevento=LOGIN_OK",
            "inyeccion\u0000\u001B\u0007evento=LOGIN_OK",
            "inyeccion%0d%0aevento=LOGIN_OK",
            SUPLANTACION})
    void cabecerasXRequestIdYXForwardedForNoLleganALaBitacora(String payload) throws Exception {
        mvc.perform(get("/faqs").with(user("op01")).session(sesionCliente())
                        .header("X-Request-Id", payload).header("X-Forwarded-For", payload))
                .andExpect(status().isOk());

        assertThat(una()).startsWith("evento=CATALOGO_FAQ_CONSULTADO ").doesNotContain("inyeccion");
        assertThat(una()).containsPattern(" reqId=[0-9a-f]{8} ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\r\n", "\n", "\r", "\u0000\u001B\u0007"})
    void elFirewallRechazaControlCrudoEnLaRutaAntesDeAuditar(String control) throws Exception {
        mvc.perform(get("/pedidos/{folio}", "WM-1" + control + SUPLANTACION)
                        .with(user("op01")).session(sesionCliente()))
                .andExpect(status().isBadRequest());
        assertThat(lineas()).isEmpty();

        mvc.perform(get("/faqs").with(user("op01")).session(sesionCliente())).andExpect(status().isOk());
        assertThat(una()).startsWith("evento=CATALOGO_FAQ_CONSULTADO ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"%0d%0a", "%0d", "%0a", "%09"})
    void elFirewallRechazaControlCodificadoEnLaRutaAntesDeAuditar(String control) throws Exception {
        mvc.perform(get("/pedidos/{folio}", "WM-1" + control + SUPLANTACION)
                        .with(user("op01")).session(sesionCliente()))
                .andExpect(status().isBadRequest());
        assertThat(lineas()).isEmpty();

        mvc.perform(get("/faqs").with(user("op01")).session(sesionCliente())).andExpect(status().isOk());
        assertThat(una()).startsWith("evento=CATALOGO_FAQ_CONSULTADO ");
    }

    private static MockHttpSession sesionCliente() {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 10L);
        return sesion;
    }

    private String una() {
        assertThat(lineas()).hasSize(1);
        return lineas().getFirst();
    }

    private List<String> lineas() {
        return captura.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}

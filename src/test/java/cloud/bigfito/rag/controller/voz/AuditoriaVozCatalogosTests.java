package cloud.bigfito.rag.controller.voz;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cloud.bigfito.rag.config.voz.ElevenLabsProperties;
import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.controller.catalogo.PoliticasController;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.controller.historial.HistorialController;
import cloud.bigfito.rag.controller.pedido.PedidoController;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.catalogo.LecturaFaq;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.PaginaPoliticas;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.model.historial.ResumenConversacion;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import cloud.bigfito.rag.service.voz.ElevenLabsApiClient;
import cloud.bigfito.rag.service.voz.PropuestasVozService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import cloud.bigfito.rag.service.voz.VozPipelineService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuditoriaVozCatalogosTests {

    private static final List<String> VALORES_PROHIBIDOS = List.of(
            "token-secreto", "audio-secreto", "signed-url-secreta", "resumen privado", "texto libre",
            "ana@example.test", "+525500000000", "Ana", "López");
    private static final List<String> CLAVES_PROHIBIDAS = List.of(
            "email", "correo", "telefono", "nombre", "apellido", "password", "consulta", "respuesta",
            "token", "secret", "apikey", "signedurl", "audio", "cookie", "prompt", "content");

    private final AuditoriaOperativaService auditoria = new AuditoriaOperativaService();
    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void capturarAuditoria() {
        MDC.clear();
        logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void verificarPrivacidadYDesmontar() {
        try {
            assertThat(mensajes()).allSatisfy(mensaje -> {
                assertThat(mensaje).doesNotContain("atributosOmitidos");
                assertThat(mensaje).doesNotContain(VALORES_PROHIBIDOS.toArray(String[]::new));
                assertThat(claves(mensaje)).noneMatch(clave -> {
                    String normalizada = clave.replace("_", "").toLowerCase(Locale.ROOT);
                    return CLAVES_PROHIBIDAS.stream().anyMatch(normalizada::contains);
                });
            });
        } finally {
            logger.detachAppender(appender);
            MDC.clear();
        }
    }

    @Test
    void scribeYTtsRegistranSoloMetadatos() {
        OperadorAutenticadoService operadores = mock(OperadorAutenticadoService.class);
        VozPipelineService voz = mock(VozPipelineService.class);
        when(operadores.obtenerUsernameActual()).thenReturn(Optional.of("operador"));
        when(voz.scribe(10L)).thenReturn(new VozPipelineService.AccesoScribe(
                "token-secreto", "es", "scribe_v3_live", "manual", List.of("Ana", "texto libre")));
        when(voz.sintetizar("operador", 10L, "conv-1", 2)).thenReturn(new VozPipelineService.Sintesis(
                "audio-secreto", "audio/mpeg", "es", "eleven_flash_v2_5", 1250, List.of()));
        VozPipelineController controlador = new VozPipelineController(operadores, voz);
        inyectarAuditoria(controlador);
        MockHttpSession sesion = sesionCliente();

        controlador.scribe(sesion);
        controlador.sintetizar(sesion, new VozPipelineController.SolicitudLectura("conv-1", 2));

        assertThat(mensajesDe(EventoAuditoria.VOZ_SCRIBE_TOKEN)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=OK", "idioma=es", "modelo=scribe_v3_live", "cantidad=2"));
        assertThat(mensajesDe(EventoAuditoria.VOZ_TTS_SINTETIZADO)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=OK", "idioma=es", "modelo=eleven_flash_v2_5",
                        "turnoIndice=2", "duracionMs=1250", "frases=0"));
    }

    @Test
    void sesionDeAgenteRegistraInicioYRechazoSinCredenciales() {
        OperadorAutenticadoService operadores = mock(OperadorAutenticadoService.class);
        ElevenLabsProperties propiedades = mock(ElevenLabsProperties.class);
        ElevenLabsApiClient clienteApi = mock(ElevenLabsApiClient.class);
        ClienteService clientes = mock(ClienteService.class);
        ObjectProvider<ClienteService> proveedor = mock(ObjectProvider.class);
        RegistroSesionVoz sesiones = new RegistroSesionVoz(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
        when(operadores.obtenerUsernameActual()).thenReturn(Optional.of("operador"));
        when(propiedades.habilitado()).thenReturn(true);
        when(propiedades.agentId()).thenReturn("agente");
        when(clienteApi.obtenerSignedUrl("agente"))
                .thenReturn(new ElevenLabsApiClient.SignedUrlRespuesta("signed-url-secreta"));
        when(clientes.revalidar(10L)).thenReturn(Optional.of(cliente()));
        when(proveedor.getIfAvailable()).thenReturn(clientes);
        VozAgenteSesionController controlador = new VozAgenteSesionController(
                operadores, propiedades, clienteApi, sesiones, proveedor);
        inyectarAuditoria(controlador);
        MockHttpSession sesion = sesionCliente();
        sesion.setAttribute(ConversacionController.CONVERSACION_SESION, "conv-1");

        var respuesta = controlador.iniciar(sesion);
        controlador.iniciar(new MockHttpSession());

        assertThat(respuesta.getStatusCode().is2xxSuccessful()).isTrue();
        String token = ((VozAgenteSesionController.Inicio) respuesta.getBody())
                .dynamicVariables().sessionToken();
        assertThat(mensajes()).noneMatch(mensaje -> mensaje.contains(token));
        assertThat(mensajesDe(EventoAuditoria.VOZ_AGENTE_SESION_INICIADA)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=OK", "clienteId=10", "conversacionId=conv-1"));
        assertThat(mensajesDe(EventoAuditoria.VOZ_AGENTE_SESION_RECHAZADA)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=RECHAZADO", "motivo=cliente_requerido"));
    }

    @Test
    void webhookRegistraElEstadoSinResumenNiSesionSecreta() throws Exception {
        RegistroSesionVoz sesiones = mock(RegistroSesionVoz.class);
        PropuestasVozService propuestas = mock(PropuestasVozService.class);
        var activa = new SesionVozActiva("token-secreto", "operador", 10L, "conv-1",
                Locale.ENGLISH, Instant.EPOCH.plusSeconds(60));
        when(sesiones.consumir("token-secreto")).thenReturn(Optional.of(activa));
        when(propuestas.proponer("operador", 10L, "resumen privado"))
                .thenReturn(Optional.of(new PropuestasVozService.Propuesta("propuesta-1", "resumen privado")));
        ElevenLabsWebhookController controlador = new ElevenLabsWebhookController(sesiones, propuestas);
        inyectarAuditoria(controlador);
        var cuerpo = JsonMapper.builder().build().readTree("""
                {"conversation_id":"conv-externa","summary":"resumen privado","session_token":"token-secreto"}
                """);

        controlador.postCall(new ElevenLabsWebhookController.Evento(cuerpo));

        assertThat(mensajesDe(EventoAuditoria.VOZ_WEBHOOK_PROCESADO)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=OK", "estado=PROPUESTA_REGISTRADA",
                        "guardadaEnMemoria=false"));
    }

    @Test
    void herramientasRegistranNombreEstadoEIdentificadoresPermitidos() {
        BusquedaConocimientoService conocimiento = mock(BusquedaConocimientoService.class);
        CopilotoPedidoRepository pedidos = mock(CopilotoPedidoRepository.class);
        RegistroSesionVoz sesiones = mock(RegistroSesionVoz.class);
        when(conocimiento.buscar("texto libre", TipoBusqueda.HIBRIDA, 5))
                .thenReturn(new ResultadosBusqueda("texto libre", TipoBusqueda.HIBRIDA, List.of(), List.of()));
        when(sesiones.resolver("token-secreto")).thenReturn(Optional.empty());
        when(pedidos.precioPorSkuYPais("SKU-1", "MX")).thenReturn(Optional.empty());
        ElevenAgentsToolsController controlador = new ElevenAgentsToolsController(conocimiento, pedidos, sesiones);
        inyectarAuditoria(controlador);

        controlador.politicas(new ElevenAgentsToolsController.ConsultaPoliticas("texto libre", "es", null));
        controlador.pedido(new ElevenAgentsToolsController.ConsultaPedido("wm 0016", "token-secreto", "es"),
                new MockHttpServletRequest());
        controlador.precio(new ElevenAgentsToolsController.ConsultaPrecio("sku-1", "mx", "es"),
                new MockHttpServletRequest());

        assertThat(mensajesDe(EventoAuditoria.VOZ_TOOL_EJECUTADA))
                .hasSize(3)
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "herramienta=politicas", "estado=SIN_RESULTADOS"))
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "herramienta=pedido", "estado=REQUIERE_CLIENTE", "folio=WM-0016"))
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "herramienta=precio", "estado=NO_ENCONTRADO", "sku=SKU-1"));
    }

    @Test
    void pedidosEHistorialRegistranMetricasSinDatosDelClienteNiBusqueda() {
        ClienteService clientes = mock(ClienteService.class);
        PedidoService pedidos = mock(PedidoService.class);
        when(clientes.revalidar(10L)).thenReturn(Optional.of(cliente()));
        when(pedidos.listarDeCliente(10L)).thenReturn(List.of());
        when(pedidos.detalleDeCliente("WM-1", 10L)).thenReturn(Optional.empty());
        PedidoController pedidoController = new PedidoController(
                clientes, pedidos, mock(PresentadorEstados.class), ZoneId.of("America/Mexico_City"));
        inyectarAuditoria(pedidoController);
        MockHttpSession sesion = sesionCliente();

        pedidoController.listar(new ExtendedModelMap(), sesion);
        pedidoController.detalle("WM-1", new ExtendedModelMap(), sesion);

        HistorialService historial = mock(HistorialService.class);
        when(historial.tamanoValido(anyInt())).thenReturn(50);
        var resumen = new ResumenConversacion("conv-1", "texto libre", Instant.EPOCH, "operador");
        var pagina = new PaginaConversaciones(List.of(resumen), 1, 50, 1, 1, false);
        when(historial.listar(eq(10L), any(), eq(1), eq(50))).thenReturn(pagina);
        when(historial.abrir("conv-1", 10L)).thenReturn(Optional.of(
                new HistorialService.LecturaConversacion(resumen, List.of(), List.of())));
        HistorialController historialController = new HistorialController(
                historial, clientes, ZoneId.of("America/Mexico_City"));
        inyectarAuditoria(historialController);

        historialController.lista(null, null, null, null, null, null, sesion, new ExtendedModelMap());
        historialController.panel(null, null, null, null, null, null, sesion, new ExtendedModelMap());
        historialController.detalle("conv-1", null, sesion, new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(mensajesDe(EventoAuditoria.PEDIDOS_LISTADOS)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=OK", "clienteId=10", "cantidad=0"));
        assertThat(mensajesDe(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=RECHAZADO", "folio=WM-1", "clienteId=10"));
        assertThat(mensajesDe(EventoAuditoria.HISTORIAL_BUSCADO))
                .hasSize(2)
                .anySatisfy(mensaje -> assertThat(mensaje).contains("vista=pagina", "cantidad=1"))
                .anySatisfy(mensaje -> assertThat(mensaje).contains("vista=panel", "cantidad=1"));
        assertThat(mensajesDe(EventoAuditoria.HISTORIAL_CONVERSACION_ABIERTA)).singleElement().satisfies(mensaje ->
                assertThat(mensaje).contains("resultado=OK", "conversacionId=conv-1"));
    }

    @Test
    void catalogosRegistranListadoYDetalleSinTextoLibre() {
        CatalogoFaqService faqs = mock(CatalogoFaqService.class);
        when(faqs.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 0, 1, 25)));
        when(faqs.leer("FAQ-1")).thenReturn(new LecturaFaq.Ausente());
        FaqsController faqController = new FaqsController(faqs);
        inyectarAuditoria(faqController);

        faqController.listar(null, null, null, null, null, null, new ExtendedModelMap());
        faqController.detalle("FAQ-1", null, null, null, null, null, null, new ExtendedModelMap());

        CatalogoPoliticaService politicas = mock(CatalogoPoliticaService.class);
        when(politicas.consultar(any())).thenReturn(CatalogoPoliticaService.Resultado.catalogo(
                new PaginaPoliticas(List.of(), 0, 1, 25)));
        when(politicas.leer("POL-1")).thenReturn(new CatalogoPoliticaService.Lectura.Ausente());
        PoliticasController politicaController = new PoliticasController(
                politicas, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
        inyectarAuditoria(politicaController);

        politicaController.listar(null, null, null, null, null, null, new ExtendedModelMap());
        politicaController.detalle("POL-1", null, null, null, null, null, null, new ExtendedModelMap());

        assertThat(mensajesDe(EventoAuditoria.CATALOGO_FAQ_CONSULTADO))
                .hasSize(2)
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "resultado=OK", "accion=listar", "pagina=1", "cantidad=0"))
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "resultado=RECHAZADO", "accion=detalle", "faqId=FAQ-1"));
        assertThat(mensajesDe(EventoAuditoria.CATALOGO_POLITICA_CONSULTADA))
                .hasSize(2)
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "resultado=OK", "accion=listar", "pagina=1", "cantidad=0"))
                .anySatisfy(mensaje -> assertThat(mensaje).contains(
                        "resultado=RECHAZADO", "accion=detalle", "politicaId=POL-1"));
    }

    private void inyectarAuditoria(Object controlador) {
        ReflectionTestUtils.setField(controlador, "auditoria", auditoria);
    }

    private List<String> mensajesDe(EventoAuditoria evento) {
        return mensajes().stream().filter(mensaje -> mensaje.contains("evento=" + evento.name() + " ")).toList();
    }

    private List<String> mensajes() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static List<String> claves(String mensaje) {
        return Arrays.stream(mensaje.split(" ")).map(campo -> campo.split("=", 2)[0]).toList();
    }

    private static MockHttpSession sesionCliente() {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 10L);
        return sesion;
    }

    private static ClientePerfil cliente() {
        return new ClientePerfil(10L, "Ana", "López", "ana@example.test", "+525500000000", 1L);
    }
}

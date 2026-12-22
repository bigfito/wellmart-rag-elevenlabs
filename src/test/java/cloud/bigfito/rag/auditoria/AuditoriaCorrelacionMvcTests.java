package cloud.bigfito.rag.auditoria;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ch.qos.logback.core.rolling.RollingFileAppender;
import cloud.bigfito.rag.config.acceso.SeguridadConfig;
import cloud.bigfito.rag.config.auditoria.AuditoriaWebConfig;
import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.historial.HistorialController;
import cloud.bigfito.rag.controller.idioma.IdiomaController;
import cloud.bigfito.rag.controller.pedido.PedidoController;
import cloud.bigfito.rag.model.catalogo.PaginaFaqs;
import cloud.bigfito.rag.model.catalogo.ResultadoCatalogo;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.service.auditoria.AuditoriaOperativaService;
import cloud.bigfito.rag.service.auditoria.EventoAuditoria;
import cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AUD-01 y AUD-08 (E5): el ciclo real de {@code FiltroContextoAuditoria} + {@code AuditoriaWebConfig}
 * correlaciona cada petición (reqId, operador, sessionHash, clienteId, conversacionId), limpia el MDC
 * entre peticiones y el archivo {@code target/logs/auditoria-operativa.log} recibe una línea por evento
 * sin PII ni el identificador crudo de sesión.
 */
@WebMvcTest(controllers = {IdiomaController.class, FaqsController.class, PedidoController.class,
        HistorialController.class})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SeguridadConfig.class, IdiomaConfig.class, AuditoriaWebConfig.class, AuditoriaOperativaService.class,
        PresentadorEstados.class, AuditoriaCorrelacionMvcTests.Configuracion.class})
class AuditoriaCorrelacionMvcTests {

    private static final String CONSULTA_CANARY = "consulta confidencial canary reembolso urgente";
    /** Sin "atributosOmitidos": los tests de E1 lo emiten a propósito para verificar el contador. */
    private static final List<String> CANARIOS = List.of(
            CONSULTA_CANARY, "ana.solis@correo.demo", "sk_live_canary_9876543210", "ClaveUltraSecreta",
            "4111111111111111", "Ana Solís", "canary", "JSESSIONID");
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ClienteService clientes;
    @MockitoBean
    private PedidoService pedidos;
    @MockitoBean
    private HistorialService historial;
    @MockitoBean
    private CatalogoFaqService faqs;

    private final Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private final ListAppender<ILoggingEvent> captura = new ListAppender<>();

    @TestConfiguration
    static class Configuracion {

        @Bean
        ZoneId wellmartZoneId() {
            return ZONA;
        }
    }

    @BeforeEach
    void iniciarCaptura() {
        MDC.clear();
        when(clientes.revalidar(10L)).thenReturn(Optional.of(perfil(10L)));
        when(clientes.revalidar(20L)).thenReturn(Optional.of(perfil(20L)));
        when(faqs.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(), 0, 1, 25)));
        when(pedidos.listarDeCliente(10L)).thenReturn(List.of());
        when(pedidos.listarDeCliente(20L)).thenReturn(List.of());
        when(historial.tamanoValido(anyInt())).thenReturn(50);
        when(historial.listar(eq(10L), any(), eq(1), eq(50)))
                .thenReturn(new PaginaConversaciones(List.of(), 1, 50, 0, 0, false));
        captura.start();
        logger.addAppender(captura);
    }

    @AfterEach
    void limpiarYVerificarFormato() {
        try {
            assertThat(lineas()).isNotEmpty().allSatisfy(linea -> assertThat(linea)
                    .startsWith("evento=")
                    .matches("[A-Za-z0-9]+=[^\\s=]+( [A-Za-z0-9]+=[^\\s=]+)*")
                    .doesNotContain("atributosOmitidos")
                    .doesNotContain(CANARIOS.toArray(String[]::new)));
        } finally {
            logger.detachAppender(captura);
            captura.stop();
            MDC.clear();
        }
    }

    @Test
    void dosOperadoresConsecutivosNoCompartenContextoYElMdcQuedaLimpio() throws Exception {
        MockHttpSession sesion01 = sesion(10L, "conv-op01");
        MockHttpSession sesion02 = sesion(20L, "conv-op02");

        mvc.perform(get("/faqs").with(user("op01")).session(sesion01)).andExpect(status().isOk());
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        mvc.perform(get("/pedidos").with(user("op02")).session(sesion02)).andExpect(status().isOk());
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        mvc.perform(get("/faqs")).andExpect(redirectedUrl("/login"));
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();

        assertThat(lineas()).hasSize(3);
        String linea01 = lineas().get(0);
        String linea02 = lineas().get(1);
        String anonima = lineas().get(2);
        assertThat(campo(linea01, "reqId")).matches("[0-9a-f]{8}")
                .isNotEqualTo(campo(linea02, "reqId"));
        assertThat(linea01).startsWith("evento=CATALOGO_FAQ_CONSULTADO ")
                .contains("operador=op01", "clienteId=10", "conversacionId=conv-op01",
                        "sessionHash=" + SanitizadorAuditoria.hashSesion(sesion01.getId()));
        assertThat(linea02).startsWith("evento=PEDIDOS_LISTADOS ")
                .contains("operador=op02", "clienteId=20", "conversacionId=conv-op02",
                        "sessionHash=" + SanitizadorAuditoria.hashSesion(sesion02.getId()))
                .doesNotContain("op01", "conv-op01", "clienteId=10",
                        SanitizadorAuditoria.hashSesion(sesion01.getId()));
        assertThat(anonima).startsWith("evento=ACCESO_NO_AUTENTICADO ")
                .contains("operador=-").doesNotContain("op01", "op02", "conv-op01", "conv-op02");
    }

    @Test
    void sessionHashEsHuellaCortaConsistenteYJamasElIdCrudo() throws Exception {
        MockHttpSession sesion = sesionConId(10L, "conv-1", "cruda-" + UUID.randomUUID());

        mvc.perform(get("/faqs").with(user("op01")).session(sesion)).andExpect(status().isOk());
        mvc.perform(get("/historial").with(user("op01")).session(sesion)).andExpect(status().isOk());
        MockHttpSession otra = sesionConId(10L, "conv-1", "cruda-" + UUID.randomUUID());
        mvc.perform(get("/faqs").with(user("op01")).session(otra)).andExpect(status().isOk());

        String huella = campo(lineas().get(0), "sessionHash");
        assertThat(huella).hasSize(12).matches("[0-9a-f]{12}")
                .isEqualTo(SanitizadorAuditoria.hashSesion(sesion.getId()))
                .isEqualTo(campo(lineas().get(1), "sessionHash"))
                .isNotEqualTo(sesion.getId())
                .isNotEqualTo(campo(lineas().get(2), "sessionHash"));
        assertThat(lineas()).allSatisfy(linea -> assertThat(linea)
                .doesNotContain(sesion.getId(), otra.getId(), "JSESSIONID"));
    }

    @Test
    void clienteYConversacionEnSesionSeHeredanEnLosEventosSiguientes() throws Exception {
        MockHttpSession sesion = sesion(10L, "conv-heredada");

        mvc.perform(post("/idioma").with(user("op01")).with(csrf()).session(sesion).param("lang", "en"))
                .andExpect(status().isSeeOther());
        mvc.perform(get("/faqs").with(user("op01")).session(sesion)).andExpect(status().isOk());
        mvc.perform(get("/pedidos").with(user("op01")).session(sesion)).andExpect(status().isOk());
        mvc.perform(get("/historial").with(user("op01")).session(sesion)).andExpect(status().isOk());

        String huella = SanitizadorAuditoria.hashSesion(sesion.getId());
        assertThat(lineas()).hasSize(4).allSatisfy(linea -> assertThat(linea)
                .contains("operador=op01", "clienteId=10", "conversacionId=conv-heredada", "sessionHash=" + huella));
        assertThat(lineas().get(0)).startsWith("evento=" + EventoAuditoria.IDIOMA_CAMBIADO.name() + " ");
        assertThat(lineas().get(1)).startsWith("evento=" + EventoAuditoria.CATALOGO_FAQ_CONSULTADO.name() + " ");
        assertThat(lineas().get(2)).startsWith("evento=" + EventoAuditoria.PEDIDOS_LISTADOS.name() + " ");
        assertThat(lineas().get(3)).startsWith("evento=" + EventoAuditoria.HISTORIAL_BUSCADO.name() + " ");
        assertThat(lineas()).extracting(linea -> campo(linea, "reqId")).doesNotHaveDuplicates();
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void elArchivoRealRecibeUnaLineaPorEventoSinCanarios() throws Exception {
        MockHttpSession sesion = sesionConId(10L, "conv-archivo", "cruda-" + UUID.randomUUID());
        mvc.perform(get("/faqs").with(user("op01")).session(sesion).param("consulta", CONSULTA_CANARY))
                .andExpect(status().isOk());
        String reqId = campo(lineas().getFirst(), "reqId");

        var appender = logger.getAppender("AUDITORIA_FILE");
        assertThat(appender).isInstanceOf(RollingFileAppender.class);
        Path archivo = Path.of(((RollingFileAppender<?>) appender).getFile());
        assertThat(archivo).exists().isRegularFile();
        assertThat(archivo.toAbsolutePath().normalize())
                .endsWith(Path.of("target", "logs", "auditoria-operativa.log"));
        List<String> delArchivo = Files.readAllLines(archivo, StandardCharsets.UTF_8);

        assertThat(delArchivo).filteredOn(linea -> linea.contains("reqId=" + reqId + " "))
                .singleElement().satisfies(linea -> assertThat(linea)
                        .matches("fecha=\\S+ evento=CATALOGO_FAQ_CONSULTADO categoria=CATALOGOS resultado=OK .*")
                        .contains("operador=op01", "accion=buscar",
                                "sessionHash=" + SanitizadorAuditoria.hashSesion(sesion.getId()))
                        .doesNotContain(CONSULTA_CANARY, sesion.getId(), "atributosOmitidos", "\r", "\n"));
        assertThat(delArchivo).allSatisfy(linea -> assertThat(linea)
                .doesNotContain(CANARIOS.toArray(String[]::new)));
    }

    private static MockHttpSession sesion(Long clienteId, String conversacionId) {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, clienteId);
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, conversacionId);
        return sesion;
    }

    /** Id distintivo para poder afirmar que el identificador crudo jamás aparece en la bitácora. */
    private static MockHttpSession sesionConId(Long clienteId, String conversacionId, String id) {
        MockHttpSession sesion = new MockHttpSession(null, id);
        sesion.setAttribute(ClienteController.CLIENTE_SESION, clienteId);
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, conversacionId);
        return sesion;
    }

    private static ClientePerfil perfil(Long clienteId) {
        return new ClientePerfil(clienteId, "Ana", "Solís", "ana.solis@correo.demo", "+525598765432", 1L);
    }

    private static String campo(String linea, String clave) {
        for (String campo : linea.split(" ")) {
            if (campo.startsWith(clave + "=")) {
                return campo.substring(clave.length() + 1);
            }
        }
        throw new AssertionError("La línea no contiene el campo " + clave + ": " + linea);
    }

    private List<String> lineas() {
        return captura.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}

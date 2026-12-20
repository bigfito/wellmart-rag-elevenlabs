package cloud.bigfito.rag.controller.pedido;

import org.springframework.security.test.context.support.WithMockUser;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.config.i18n.IdiomaConfig;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.pedido.DevolucionPedido;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PagoPedido;
import cloud.bigfito.rag.model.pedido.PedidoEnvio;
import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoPantalla;
import cloud.bigfito.rag.model.pedido.PedidoResumen;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(username = "maria.lopez")
@WebMvcTest(PedidoController.class)
@Import({PresentadorEstados.class, IdiomaConfig.class})
class PedidoControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClienteService clienteService;

    @MockitoBean
    private PedidoService pedidoService;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @Test
    void sinClienteMuestraInvitacionYNoConsultaPedidos() throws Exception {
        mockMvc.perform(get("/pedidos"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(PedidoController.SIN_CLIENTE)))
                .andExpect(content().string(containsString("Identificar cliente")));

        verifyNoInteractions(pedidoService);
    }

    @Test
    void listaPedidosConImporteYHoraDeMexico() throws Exception {
        ClientePerfil ana = cliente();
        PedidoListado pedido = new PedidoListado(
                "WM-0010", "enviada", "ecommerce", "envio", OffsetDateTime.parse("2026-12-10T18:15:08Z"),
                "MXN", new BigDecimal("1234.56"), 0L, 0L
        );
        when(clienteService.revalidar(1)).thenReturn(Optional.of(ana));
        when(pedidoService.listarDeCliente(1)).thenReturn(List.of(pedido));

        mockMvc.perform(get("/pedidos").session(sesion(1)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ana Solís · Cliente 1")))
                .andExpect(content().string(containsString("href=\"/pedidos/WM-0010\"")))
                .andExpect(content().string(containsString("1,234.56 MXN")))
                .andExpect(content().string(containsString("10 dic 2026, 12:15:08 CST (UTC−06:00)")))
                .andExpect(content().string(containsString("más reciente al más antiguo")));
    }

    @Test
    void listaMuestraDosOffsetsEnElTextoVisible() throws Exception {
        when(clienteService.revalidar(1)).thenReturn(Optional.of(cliente()));
        when(pedidoService.listarDeCliente(1)).thenReturn(List.of(
                new PedidoListado(
                        "WM-0010", "enviada", "ecommerce", "envio",
                        OffsetDateTime.parse("2026-12-10T18:15:08Z"),
                        "MXN", new BigDecimal("10.00"), 0L, 0L
                ),
                new PedidoListado(
                        "WM-0011", "enviada", "ecommerce", "envio",
                        OffsetDateTime.parse("2022-07-15T18:00:00Z"),
                        "MXN", new BigDecimal("10.00"), 0L, 0L
                )
        ));

        String html = mockMvc.perform(get("/pedidos").session(sesion(1)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String visible = html.replaceAll("(?s)<[^>]*>", " ");

        assertThat(visible)
                .contains("10 dic 2026, 12:15:08 CST (UTC−06:00)")
                .contains("15 jul 2022, 13:00:00 CDT (UTC−05:00)");
    }

    @Test
    void clienteSinPedidosVeEstadoVacio() throws Exception {
        when(clienteService.revalidar(2)).thenReturn(Optional.of(new ClientePerfil(
                2L, "Bruno", "Keller", "bruno@correo.demo", "+525500010002", 0
        )));
        when(pedidoService.listarDeCliente(2)).thenReturn(List.of());

        mockMvc.perform(get("/pedidos").session(sesion(2)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Este cliente no tiene pedidos registrados.")))
                .andExpect(content().string(containsString("0 pedidos")));
    }

    @Test
    void detalleEnInglesConservaLosDatosDelPedido() throws Exception {
        when(clienteService.revalidar(1)).thenReturn(Optional.of(cliente()));
        when(pedidoService.detalleDeCliente("WM-0010", 1)).thenReturn(Optional.of(detalleEn()));
        String html = mockMvc.perform(get("/pedidos/WM-0010").session(sesion(1)).header("Accept-Language", "en-US"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("<html lang=\"en\">", "Order WM-0010", "Shipped", "Home delivery", "Captured",
                        "Dec 4, 2026", "Tax included.", "Copy tracking number", "1,250.00 MXN", "SKU-001",
                        "Demo Product", "Care · 100 ml", "Mexico · MXN")
                .doesNotContain("Enviada", "Copiar guía", "Capturado", "No registrado", "Impuestos incluidos.", "??",
                        "Producto Demo", "Cuidado · 100 ml", "MX · MXN");
    }

    @Test
    void detallePropioMuestraComponentesYDireccionPlegada() throws Exception {
        when(clienteService.revalidar(1)).thenReturn(Optional.of(cliente()));
        when(pedidoService.detalleDeCliente("WM-0010", 1)).thenReturn(Optional.of(detalle()));

        mockMvc.perform(get("/pedidos/WM-0010").session(sesion(1)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/paginas.css")))
                .andExpect(content().string(containsString("/css/pedido.css")))
                .andExpect(content().string(containsString("Pedido WM-0010")))
                .andExpect(content().string(containsString("Enviada")))
                .andExpect(content().string(containsString("Envío a domicilio")))
                .andExpect(content().string(containsString("Capturado")))
                .andExpect(content().string(containsString("data-icon=\"truck-delivery\"")))
                .andExpect(content().string(containsString("SKU-001")))
                .andExpect(content().string(containsString("1,250.00 MXN")))
                .andExpect(content().string(containsString("Impuestos incluidos.")))
                .andExpect(content().string(containsString("CE-00042")))
                .andExpect(content().string(containsString("<details class=\"address-details\">")))
                .andExpect(content().string(containsString("Calle Demo 123")))
                .andExpect(content().string(not(containsString("ana.solis@correo.demo"))));
    }

    @Test
    void resumenNoDejaExpresionesVisiblesYUsaFormatosYBotonesDeMarca() throws Exception {
        when(clienteService.revalidar(1)).thenReturn(Optional.of(cliente()));
        when(pedidoService.detalleDeCliente("WM-0010", 1)).thenReturn(Optional.of(detalle()));

        String html = mockMvc.perform(get("/pedidos/WM-0010").session(sesion(1)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String visible = html.replaceAll("(?s)<[^>]*>", " ");

        assertThat(visible)
                .doesNotContain("linea.")
                .doesNotContain("r.")
                .contains("Cuidado · 100 ml")
                .contains("4 dic 2026, 12:15:08 CST (UTC−06:00)")
                .contains("6 dic 2026")
                .contains("−34.90 MXN")
                .contains("Copiar folio")
                .contains("Copiar guía")
                .doesNotContain("04 dic 2026");
        assertThat(html).contains("data-copy-target=\"order-folio\"")
                .contains("data-copy-target=\"order-guide\"")
                .contains("id=\"copy-feedback\"")
                .contains("aria-live=\"polite\"")
                .contains("/js/clientes-pedidos.js");
    }

    @Test
    void recursosPropiosIncluyenMargenesYLogicaDeCopiado() throws Exception {
        Path css = Path.of("src/main/resources/static/css");
        String paginas = Files.readString(css.resolve("paginas.css"));
        String pedido = Files.readString(css.resolve("pedido.css"));
        String base = Files.readString(css.resolve("base.css"));
        String js = Files.readString(Path.of("src/main/resources/static/js/clientes-pedidos.js"));

        assertThat(paginas).containsSubsequence(".clientes-pedidos-main,", "margin-inline: auto;",
                "padding: var(--wm-espacio-4) var(--wm-espacio-4)", "@media (min-width: 64rem)",
                ".clientes-pedidos-main,", "padding: var(--wm-espacio-5) var(--wm-espacio-10)");
        assertThat(pedido).contains(".address-details summary {", "min-height: var(--wm-toque-min);",
                        ".address-details[open] summary .icon { transform: rotate(90deg);",
                        ".address-lines { display: grid;", "overflow-wrap: anywhere;")
                .containsSubsequence("@media (min-width: 64rem)", ".recorrido { grid-template-columns: repeat(4,",
                        ".order-panel { grid-template-columns: minmax(0, 1fr) var(--wm-ancho-panel);");
        for (String estado : List.of("primary", "success", "info", "warning", "error", "neutral", "secondary", "accent")) {
            assertThat(base).containsPattern("\\.state-" + estado
                    + "(?:, \\.badge-[a-z]+)? \\{ background: var\\(--wm-color-[\\w-]+\\); color: var\\(--wm-color-");
        }
        assertThat(js).contains("navigator.clipboard.writeText")
                .contains("copy-feedback")
                .contains("addEventListener(\"click\"");
    }

    @Test
    void folioAjenoEInexistenteProducenLaMismaPantalla() throws Exception {
        when(clienteService.revalidar(1)).thenReturn(Optional.of(cliente()));
        when(pedidoService.detalleDeCliente("WM-0004", 1)).thenReturn(Optional.empty());
        when(pedidoService.detalleDeCliente("WM-9999", 1)).thenReturn(Optional.empty());

        String ajeno = mockMvc.perform(get("/pedidos/WM-0004").session(sesion(1)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(PedidoController.PEDIDO_NO_ENCONTRADO)))
                .andExpect(content().string(not(containsString("SKU-"))))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String inexistente = mockMvc.perform(get("/pedidos/WM-9999").session(sesion(1)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        // Se excluyen el token CSRF y el selector, cuyo redirect conserva correctamente cada folio actual.
        assertThat(sinControlesDinamicos(inexistente)).isEqualTo(sinControlesDinamicos(ajeno));
    }

    @Test
    void falloDePostgresqlTieneAvisoControlado() throws Exception {
        when(clienteService.revalidar(1)).thenReturn(Optional.of(cliente()));
        when(pedidoService.listarDeCliente(1)).thenThrow(new DataAccessResourceFailureException("caída simulada"));

        mockMvc.perform(get("/pedidos").session(sesion(1)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(PedidoController.ERROR_PEDIDOS)))
                .andExpect(content().string(not(containsString("caída simulada"))));
    }

    private static MockHttpSession sesion(long clienteId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ClienteController.CLIENTE_SESION, clienteId);
        return session;
    }

    private static ClientePerfil cliente() {
        return new ClientePerfil(1L, "Ana", "Solís", "ana.solis@correo.demo", "+525500010001", 1);
    }

    private static PedidoPantalla detalle() {
        OffsetDateTime fecha = OffsetDateTime.parse("2026-12-04T18:15:08Z");
        PedidoResumen resumen = new PedidoResumen(
                "WM-0010", "enviada", "ecommerce", "MX", "MXN", "envio", fecha,
                1L, "Ana", "Solís", "ana.solis@correo.demo", "+525500010001",
                "STORE-1", "Wellmart Centro", "Ciudad de México",
                "Calle Demo 123", "Colonia Demo", "Ciudad de México", "CDMX", "01000", "MX",
                new BigDecimal("1200.00"), new BigDecimal("34.90"), new BigDecimal("50.00"),
                new BigDecimal("1250.00"), null, "pagado", "Paquetería Demo", "CE-00042",
                LocalDate.parse("2026-12-06"), LocalDate.parse("2026-12-14"), null,
                0L, 0L, new BigDecimal("0.00")
        );
        LineaPedido linea = new LineaPedido(
                "SKU-001", "Producto Demo", "Cuidado", "100 ml", 1,
                new BigDecimal("1200.00"), new BigDecimal("34.90"), new BigDecimal("1200.00")
        );
        PagoPedido pago = new PagoPedido("tarjeta", "capturado", new BigDecimal("1250.00"), "REF-001", fecha);
        PedidoEnvio envio = new PedidoEnvio(
                "WM-0010", "enviada", "envio", "Paquetería Demo", "CE-00042", fecha,
                LocalDate.parse("2026-12-06"), LocalDate.parse("2026-12-14"), null,
                new BigDecimal("50.00"), "Wellmart Centro", "Ciudad de México"
        );
        return new PedidoPantalla(resumen, List.of(linea), List.of(pago), envio, List.<DevolucionPedido>of());
    }

    private static PedidoPantalla detalleEn() {
        PedidoPantalla base = detalle();
        PedidoResumen resumen = base.resumen();
        PedidoResumen en = new PedidoResumen(
                resumen.numeroOrden(), resumen.estado(), resumen.canal(), "Mexico", resumen.moneda(),
                resumen.tipoEntrega(), resumen.fechaOrden(), resumen.clienteId(), resumen.nombre(),
                resumen.apellido(), resumen.correo(), resumen.telefono(), resumen.tiendaCodigo(),
                resumen.tiendaNombre(), "Mexico City", resumen.envioLinea1(), resumen.envioLinea2(),
                "Mexico City", resumen.envioRegion(), resumen.envioCodigoPostal(), "Mexico",
                resumen.subtotal(), resumen.descuento(), resumen.costoEnvio(), resumen.total(),
                resumen.codigoPromocion(), resumen.pagos(), resumen.paqueteria(), resumen.numeroGuia(),
                resumen.fechaEnvio(), resumen.fechaEntregaEstimada(), resumen.fechaEntrega(),
                resumen.unidadesDevueltas(), resumen.unidadesEnDevolucion(), resumen.montoReembolsado()
        );
        LineaPedido linea = new LineaPedido(
                "SKU-001", "Demo Product", "Care", "100 ml", 1,
                new BigDecimal("1200.00"), new BigDecimal("34.90"), new BigDecimal("1200.00")
        );
        return new PedidoPantalla(en, List.of(linea), base.pagos(), base.envio(), base.devoluciones());
    }

    private static String sinControlesDinamicos(String html) {
        return html.replaceAll("(?s)<form class=\"selector-idioma\".*?</form>", "")
                .replaceAll("name=\"_csrf\" value=\"[^\"]*\"", "name=\"_csrf\" value=\"\"");
    }
}

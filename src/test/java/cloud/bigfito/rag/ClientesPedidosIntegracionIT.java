package cloud.bigfito.rag;

import org.springframework.security.test.context.support.WithMockUser;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.conversacion.FormateadorMarcaWellmart;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.model.pedido.PedidoListado;
import cloud.bigfito.rag.model.pedido.PedidoPantalla;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.herramientas.EjecutorHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.PedidoHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.ProductoHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.RegistroHerramientas;
import cloud.bigfito.rag.service.copiloto.herramientas.ResultadoHerramienta;
import cloud.bigfito.rag.model.pedido.TipoEstado;
import cloud.bigfito.rag.service.pedido.PedidoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Integración real de clientes, pedidos y herramientas; Claude permanece simulado. */
@WithMockUser(username = "prueba.it.memoria")
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.ai.anthropic.api-key=clave-simulada-integracion")
class ClientesPedidosIntegracionIT {

    private static final String OPERADOR_PRUEBA = "prueba.it.memoria";
    private static Long conversacionesAlIniciarClase;
    private static MongoTemplate mongoTemplateParaCierre;
    private static final Set<String> conversacionesCreadasEnClase = new LinkedHashSet<>();
    private Set<String> idsDeOperadorAntesDelCaso = Set.of();

    private record ResumenSql(String estado, BigDecimal total, String moneda) {
    }

    @Autowired
    private ClienteService clienteService;

    @Autowired
    private cloud.bigfito.rag.service.memoria.ConversacionMemoriaService conversacionMemoriaService;

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private PresentadorEstados presentadorEstados;

    @Autowired
    private CopilotoPedidoRepository copilotoRepository;

    @Autowired
    private ProductoHerramientas productoHerramientas;

    @Autowired
    private PedidoHerramientas pedidoHerramientas;

    @Autowired
    private EjecutorHerramientas ejecutorHerramientas;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatModel chatModel;

    @BeforeEach
    void configurarModeloSimulado() {
        mongoTemplateParaCierre = mongoTemplate;
        if (conversacionesAlIniciarClase == null) {
            conversacionesAlIniciarClase = mongoTemplate.getCollection("session").countDocuments();
        }
        idsDeOperadorAntesDelCaso = listarIdsConversacionesDeOperador(mongoTemplate, OPERADOR_PRUEBA);
        when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
    }

    @AfterEach
    void borrarConversacionesCreadasPorElCaso() {
        Set<String> actuales = listarIdsConversacionesDeOperador(mongoTemplate, OPERADOR_PRUEBA);
        for (String id : actuales) {
            if (!idsDeOperadorAntesDelCaso.contains(id)) {
                conversacionesCreadasEnClase.add(id);
            }
        }
        for (String id : conversacionesCreadasEnClase) {
            mongoTemplate.getCollection("session_event").deleteMany(Filters.eq("session_id", id));
            mongoTemplate.getCollection("session").deleteOne(Filters.eq("_id", id));
        }
        conversacionesCreadasEnClase.clear();
    }

    @AfterAll
    static void comprobarQueElNumeroDeConversacionesNoCambio() {
        try {
            if (mongoTemplateParaCierre != null && conversacionesAlIniciarClase != null) {
                long despues = mongoTemplateParaCierre.getCollection("session").countDocuments();
                assertThat(despues)
                        .as("El número de conversaciones en session debe ser el mismo antes y después de ClientesPedidosIntegracionIT")
                        .isEqualTo(conversacionesAlIniciarClase);
            }
        } finally {
            conversacionesCreadasEnClase.clear();
            conversacionesAlIniciarClase = null;
            mongoTemplateParaCierre = null;
        }
    }

    private static Set<String> listarIdsConversacionesDeOperador(MongoTemplate template, String operador) {
        Set<String> ids = new HashSet<>();
        for (Document doc : template.getCollection("session")
                .find(Filters.eq("metadata.principal_name", operador))
                .projection(Projections.include("_id"))) {
            String id = doc.getString("_id");
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    @Test
    void anaSeIdentificaPorLosCincoCamposYClienteInexistenteNoDevuelveNada() {
        for (String[] busqueda : List.of(
                new String[]{"nombre", "Ana Solís"}, new String[]{"correo", "ana.solis@correo.demo"},
                new String[]{"numero", "1"}, new String[]{"telefono", "5500010001"},
                new String[]{"folio", "WM-0010"})) {
            ResultadoIdentificacionCliente resultado = clienteService.identificar(busqueda[0], busqueda[1]);
            assertThat(resultado.estado()).as(busqueda[1]).isEqualTo(EstadoIdentificacionCliente.UNICO);
            assertThat(resultado.unico().clienteId()).as(busqueda[1]).isEqualTo(1L);
        }

        ResultadoIdentificacionCliente colombia = clienteService.identificar("telefono", "100010003");
        assertThat(colombia.estado()).isEqualTo(EstadoIdentificacionCliente.UNICO);
        assertThat(colombia.unico().clienteId()).isEqualTo(3L);

        assertThat(clienteService.identificar("correo", "no.existe@correo.demo").estado())
                .isEqualTo(EstadoIdentificacionCliente.NINGUNO);
        assertThat(clienteService.revalidar(999999)).isEmpty();
    }

    @Test
    void camilaTieneDosCoincidenciasYBrunoNoTienePedidos() {
        ResultadoIdentificacionCliente camilas = clienteService.identificar("nombre", "Camila");

        assertThat(camilas.estado()).isEqualTo(EstadoIdentificacionCliente.VARIOS);
        assertThat(camilas.coincidencias()).hasSizeGreaterThan(1);
        assertThat(camilas.coincidencias()).anyMatch(cliente -> cliente.clienteId().equals(3L));
        assertThat(clienteService.identificar("nombre", "Camila Benítez").coincidencias()).hasSize(2);

        List<String> pedidosBruno = jdbcClient.sql("""
                        SELECT numero_orden FROM retail.v_orden_resumen
                         WHERE cliente_id = 2 ORDER BY fecha_orden DESC
                        """)
                .query(String.class).list();
        assertThat(pedidoService.listarDeCliente(2))
                .extracting(PedidoListado::numeroOrden)
                .isEqualTo(pedidosBruno);
    }

    @Test
    void listaDeAnaCoincideConConsultaSqlIndependiente() {
        List<String> foliosEsperados = jdbcClient.sql("""
                        SELECT numero_orden FROM retail.v_orden_resumen
                         WHERE cliente_id = 1 ORDER BY fecha_orden DESC
                        """)
                .query(String.class).list();

        List<PedidoListado> pedidos = pedidoService.listarDeCliente(1);

        assertThat(pedidos).extracting(PedidoListado::numeroOrden).isEqualTo(foliosEsperados);
        assertThat(pedidos).isNotEmpty();
    }

    @Test
    void resumenDeWm0010CoincideConPostgresqlReal() {
        ResumenSql esperado = jdbcClient.sql("""
                        SELECT estado, total, moneda FROM retail.v_orden_resumen
                         WHERE numero_orden = 'WM-0010' AND cliente_id = 1
                        """)
                .query((rs, fila) -> new ResumenSql(
                        rs.getString("estado"), rs.getBigDecimal("total"), rs.getString("moneda")
                )).single();

        Optional<PedidoPantalla> detalle = pedidoService.detalleDeCliente("WM-0010", 1);

        assertThat(detalle).isPresent();
        assertThat(detalle.get().resumen().estado()).isEqualTo(esperado.estado());
        assertThat(detalle.get().resumen().total()).isEqualByComparingTo(esperado.total());
        assertThat(detalle.get().resumen().moneda()).isEqualTo(esperado.moneda());
        assertThat(detalle.get().lineas()).isNotEmpty();
        assertThat(detalle.get().pagos()).isNotEmpty();
    }

    @Test
    void foliosAjenosNoDevuelvenDatosEIreneSiConsultaSuPedido() {
        assertThat(copilotoRepository.pedidoPorFolio("WM-0010", 1)).isPresent();
        for (String folio : List.of("WM-0004", "WM-0008", "WM-0009")) {
            assertThat(copilotoRepository.pedidoPorFolio(folio, 1)).as(folio).isEmpty();
        }

        Optional<PedidoDetalle> irene = copilotoRepository.pedidoPorFolio("WM-0008", 9);
        assertThat(irene).isPresent();
        assertThat(irene.get().clienteId()).isEqualTo(9L);
    }

    @Test
    void preciosDeProductoConFaqYSinFaqFuncionanEnConsultaGeneral() {
        String conFaq = "WM-CC-2401";
        String sinFaq = "WM-CC-2405";
        assertThat(existeFaqDeProducto("Luna de Azahar")).isTrue();
        assertThat(existeFaqDeProducto("Naranja en Flor")).isFalse();

        for (String sku : List.of(conFaq, sinFaq)) {
            BigDecimal esperado = jdbcClient.sql("""
                            SELECT precio_lista FROM retail.v_precio_producto WHERE sku = :sku AND pais = 'MX'
                            """)
                    .param("sku", sku).query(BigDecimal.class).single();
            Optional<ProductoPrecio> precio = copilotoRepository.precioPorSkuYPais(sku, "MX");
            assertThat(precio).isPresent();
            assertThat(precio.get().precioLista()).isEqualByComparingTo(esperado);

            ResultadoHerramienta herramienta = productoHerramientas.precioProducto(
                    sku, "MX", ejecutorHerramientas.nuevoContexto(null, new RegistroHerramientas())
            );
            assertThat(herramienta.estado()).isEqualTo("ENCONTRADO");
        }
    }

    @Test
    void recorridoMockMvcIdentificaPreguntaYRenderizaDatoConCita() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            String contenido = prompt.getContents();
            assertThat(contenido).doesNotContain("ana.solis@correo.demo").doesNotContain("+525500010001");
            ToolCallingChatOptions opciones = (ToolCallingChatOptions) prompt.getOptions();
            ResultadoHerramienta resultado = pedidoHerramientas.detallePedido(
                    "WM-0010", new ToolContext(opciones.getToolContext())
            );
            assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
            Map<?, ?> pedido = (Map<?, ?>) resultado.datos();
            String json = """
                    {"informacionSuficiente":true,"respuestaDirecta":[
                      {"texto":"El pedido WM-0010 está en estado %s.","tipo":"DATO",
                       "fuenteId":"pedido:WM-0010","citaTextual":""}
                    ],"detalles":[],"condiciones":[],"explicacion":""}
                    """.formatted(pedido.get("estado"));
            ChatGenerationMetadata metadata = ChatGenerationMetadata.builder()
                    .finishReason("end_turn").finishReasonCategory(FinishReasonCategory.COMPLETED).build();
            return new ChatResponse(List.of(new Generation(new AssistantMessage(json), metadata)));
        });

        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/clientes/identificar").with(csrf()).session(session)
                        .param("campo", "correo").param("criterio", "ana.solis@correo.demo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"));
        assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isEqualTo(1L);
        var conversacionActiva = conversacionMemoriaService.asegurarConversacionActiva(null, OPERADOR_PRUEBA, 1L);
        session.setAttribute("wellmart.conversacionId", conversacionActiva.id());

        String html = mockMvc.perform(post("/home").with(csrf()).session(session)
                        .param("consulta", "¿En qué estado está mi pedido WM-0010?")
                        .param("modo", "texto")
                        .param("conversacionId", conversacionActiva.id()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ana Solís")))
                .andExpect(content().string(containsString("El pedido WM-0010 está en estado")))
                .andExpect(content().string(containsString("pedido:WM-0010")))
                .andExpect(content().string(containsString("href=\"/pedidos/WM-0010\"")))
                .andExpect(content().string(not(containsString("ana.solis@correo.demo</span>"))))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("Respuesta del copiloto");
    }

    @Test
    void consultaGeneralDePedidoNoLlamaAlRepositorioTransaccional() {
        RegistroHerramientas registro = new RegistroHerramientas();
        ResultadoHerramienta resultado = pedidoHerramientas.detallePedido(
                "WM-0010", ejecutorHerramientas.nuevoContexto(null, registro)
        );

        assertThat(resultado.estado()).isEqualTo("SIN_CLIENTE");
        assertThat(registro.resultados()).isEmpty();
        assertThat(registro.llamadas()).isEmpty();
    }

    @Test
    void jsonRealDeDetalleNoContieneDatosPersonalesYUsaFechasDeMarca() throws Exception {
        ResultadoHerramienta resultado = pedidoHerramientas.detallePedido(
                "WM-0010", ejecutorHerramientas.nuevoContexto(1L, new RegistroHerramientas())
        );

        String json = new tools.jackson.databind.ObjectMapper().writeValueAsString(resultado);
        // El servicio de fechas mueve los pedidos recientes un día cada día: lo esperado se lee de la base.
        java.time.OffsetDateTime pedido = jdbcClient
                .sql("SELECT fecha_orden FROM retail.v_orden_resumen WHERE numero_orden = 'WM-0010'")
                .query(java.time.OffsetDateTime.class).single();
        java.time.LocalDate entrega = jdbcClient
                .sql("SELECT fecha_entrega FROM retail.v_orden_resumen WHERE numero_orden = 'WM-0010'")
                .query(java.time.LocalDate.class).single();
        java.time.LocalDate diaDelPedido = pedido
                .atZoneSameInstant(java.time.ZoneId.of("America/Mexico_City")).toLocalDate();

        assertThat(resultado.estado()).isEqualTo("ENCONTRADO");
        assertThat(json)
                .doesNotContain("Solís")
                .doesNotContain("ana.solis@correo.demo")
                .doesNotContain("5500010001")
                .doesNotContain("Avenida Reforma 100")
                .contains(FormateadorMarcaWellmart.formatearFecha(diaDelPedido) + ", ")
                .contains(FormateadorMarcaWellmart.formatearFecha(entrega))
                .contains("CST (UTC−06:00)")
                .doesNotContainPattern("\\b20\\d{2}-\\d{2}-\\d{2}\\b");
    }

    @Test
    void todosLosValoresOperativosDePostgresqlTienenPresentacion() {
        comprobarValores(TipoEstado.PEDIDO, "SELECT DISTINCT estado FROM retail.v_orden_resumen");
        comprobarValores(TipoEstado.CANAL, "SELECT DISTINCT canal FROM retail.v_orden_resumen");
        comprobarValores(TipoEstado.ENTREGA, "SELECT DISTINCT tipo_entrega FROM retail.v_orden_resumen");
        comprobarValores(TipoEstado.FORMA_PAGO, "SELECT DISTINCT forma_pago FROM retail.v_pago");
        comprobarValores(TipoEstado.PAGO, "SELECT DISTINCT estado FROM retail.v_pago");
        comprobarValores(TipoEstado.DEVOLUCION, "SELECT DISTINCT estado FROM retail.v_devolucion");
        comprobarValores(TipoEstado.MOTIVO_DEVOLUCION, "SELECT DISTINCT motivo FROM retail.v_devolucion");
    }

    private void comprobarValores(TipoEstado tipo, String sql) {
        List<String> valores = jdbcClient.sql(sql).query(String.class).list();
        assertThat(valores).as(sql).isNotEmpty();
        for (String valor : valores) {
            assertThat(presentadorEstados.presentar(tipo, valor).conocido())
                    .as("Valor %s de %s en %s", valor, tipo, sql)
                    .isTrue();
        }
    }

    private boolean existeFaqDeProducto(String sku) {
        return mongoTemplate.exists(
                Query.query(Criteria.where("content").regex(Pattern.quote(sku))), "faq"
        );
    }
}

package cloud.bigfito.rag.controller.voz;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cloud.bigfito.rag.config.voz.ElevenLabsSeguridadConfig;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.pedido.DevolucionPedido;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PagoPedido;
import cloud.bigfito.rag.model.pedido.PedidoDetalle;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.voz.RegistroSesionVoz;
import cloud.bigfito.rag.service.voz.SesionVozActiva;
import com.mongodb.MongoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ElevenAgentsToolsController.class, properties = {
        "wellmart.voz.habilitado=true", "wellmart.voz.webhook-secret=simulado-local"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(ElevenLabsSeguridadConfig.class)
class ElevenAgentsToolsControllerTests {
    private static final String RUTA = "/api/elevenlabs/tools/";
    private static final String ERROR_DATOS = """
            {"estado":"ERROR","codigo":"SERVICIO_NO_DISPONIBLE"}
            """;

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private BusquedaConocimientoService conocimiento;
    @MockitoBean
    private CopilotoPedidoRepository pedidos;
    @MockitoBean
    private RegistroSesionVoz sesiones;

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            politicas | {"consulta":"plazo"}
            pedido    | {"folio":"WM-0016"}
            precio    | {"sku":"WM-CC-2401","pais":"MX"}
            """)
    void exigeAutenticacionYAdmiteAmbasCabecerasSinSesionNiCsrf(String herramienta, String json) throws Exception {
        mvc.perform(peticion(herramienta, json))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"error\":\"unauthorized\"}", STRICT));
        verifyNoInteractions(conocimiento, pedidos, sesiones);

        when(conocimiento.buscar("plazo", TipoBusqueda.HIBRIDA, 5))
                .thenReturn(new ResultadosBusqueda("plazo", TipoBusqueda.HIBRIDA, List.of(), List.of()));
        consultar(herramienta, json).andExpect(status().isOk());
        var respuesta = mvc.perform(peticion(herramienta, json).header("X-ElevenLabs-Secret", "simulado-local"))
                .andExpect(status().isOk()).andReturn();
        assertThat(respuesta.getRequest().getSession(false)).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            politicas | {}                         | consulta_requerida
            politicas | {"consulta":"  "}          | consulta_requerida
            pedido    | {"folio":null}             | folio_requerido
            pedido    | {"folio":" "}              | folio_requerido
            precio    | {"pais":"MX"}              | parametros_requeridos
            precio    | {"sku":"  ","pais":"MX"}   | parametros_requeridos
            precio    | {"sku":"WM","pais":" "}    | parametros_requeridos
            precio    | {"sku":"WM","pais":null}   | parametros_requeridos
            """)
    void rechazaParametrosInsuficientes(String herramienta, String json, String error) throws Exception {
        consultar(herramienta, json).andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":\"" + error + "\"}", STRICT));
        verifyNoInteractions(conocimiento, pedidos, sesiones);
    }

    @ParameterizedTest
    @CsvSource({"es-MX,es,0,1", "en-GB,en,17,10", "en,en,4,4"})
    void politicasAcotaLimiteYConsultaAmbasColeccionesEnElIdiomaDelTurno(
            String locale, String idioma, int limite, int esperado) throws Exception {
        when(conocimiento.buscar("plazo", TipoBusqueda.HIBRIDA, esperado)).thenAnswer(invocacion -> {
            assertThat(Mensajes.idioma()).isEqualTo(Locale.forLanguageTag(idioma));
            return new ResultadosBusqueda("plazo", TipoBusqueda.HIBRIDA,
                    List.of(fuente(ColeccionConocimiento.FAQ, idioma)),
                    List.of(fuente(ColeccionConocimiento.POLICY, idioma)));
        });

        consultar("politicas", """
                {"consulta":"  plazo ","locale":"%s","limite":%d}
                """.formatted(locale, limite))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"estado":"ENCONTRADO","locale":"%s","resultados":[
                          {"id":"POL-DEVO-002#5","coleccion":"policy","titulo":"Devoluciones",
                           "seccion":"Plazos","extracto":"30 días","cita":"POL-DEVO-002, sección 5",
                           "vigenteHasta":"2027-12-31","requiereEscalamiento":true},
                          {"id":"FAQ-DEVO-009","coleccion":"faq","titulo":"Devoluciones",
                           "seccion":null,"extracto":"30 días","cita":"FAQ-DEVO-009",
                           "vigenteHasta":null,"requiereEscalamiento":false}
                        ]}
                        """.formatted(idioma), STRICT));
    }

    @Test
    void politicasSinResultadosUsaCincoYEspañolPorOmision() throws Exception {
        when(conocimiento.buscar("plazo", TipoBusqueda.HIBRIDA, 5)).thenAnswer(invocacion -> {
            assertThat(Mensajes.idioma().getLanguage()).isEqualTo("es");
            return new ResultadosBusqueda("plazo", TipoBusqueda.HIBRIDA, List.of(), List.of());
        });
        consultar("politicas", "{\"consulta\":\"plazo\"}").andExpect(status().isOk())
                .andExpect(content().json("""
                        {"estado":"SIN_RESULTADOS","locale":"es","resultados":[]}
                        """, STRICT));
    }

    @Test
    void politicasNoExponeElFalloDeMongo() throws Exception {
        when(conocimiento.buscar("plazo", TipoBusqueda.HIBRIDA, 5)).thenThrow(new MongoException("detalle interno"));
        consultar("politicas", "{\"consulta\":\"plazo\"}").andExpect(status().isServiceUnavailable())
                .andExpect(content().json(ERROR_DATOS, STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"folio\":\"WM-0016\",\"customer_id\":1}",
            "{\"folio\":\"WM-0016\",\"clienteId\":1,\"sessionToken\":\"\"}",
            "{\"folio\":\"WM-0016\",\"cliente_id\":1,\"sessionToken\":\"invalido\"}",
            "{\"folio\":\"WM-0016\",\"customer_id\":1,\"email\":\"ignorado\",\"sessionToken\":\"simulado\"}"
    })
    void pedidoSinClienteDeSesionIgnoraIdentidadExternaYEvitaPostgres(String json) throws Exception {
        simularSesion(null);
        consultar("pedido", json).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"estado":"REQUIERE_CLIENTE","locale":"es",
                         "mensaje":"Primero identifica al cliente para consultar sus pedidos o los datos de su cuenta."}
                        """, STRICT));
        verifyNoInteractions(pedidos);
    }

    @Test
    void pedidoSinSesionEnIngles() throws Exception {
        consultar("pedido", """
                {"folio":"WM-0016","locale":"EN","clienteId":10}
                """).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"estado":"REQUIERE_CLIENTE","locale":"en",
                         "mensaje":"Identify the customer first to view their orders or account details."}
                        """, STRICT));
        verifyNoInteractions(pedidos);
    }

    @Test
    void pedidoAjenoNoConfirmaExistenciaNiBuscaDatosRelacionados() throws Exception {
        simularSesion(10L);
        when(pedidos.pedidoPorFolio("WM-0016", 10L)).thenReturn(Optional.empty());
        consultar("pedido", """
                {"folio":" wm 0016 ","sessionToken":"simulado","customer_id":20}
                """).andExpect(status().isOk()).andExpect(content().json("""
                        {"estado":"NO_ENCONTRADO","locale":"es","folio":"WM-0016"}
                        """, STRICT));
        verify(pedidos).pedidoPorFolio("WM-0016", 10L);
        verifyNoMoreInteractions(pedidos);
    }

    @ParameterizedTest
    @ValueSource(strings = {"es", "en"})
    void pedidoUsaSoloElClienteDeLaSesionParaLasCuatroConsultas(String idioma) throws Exception {
        simularSesion(10L);
        when(pedidos.pedidoPorFolio("WM-0016", 10L)).thenAnswer(invocacion -> {
            assertThat(Mensajes.idioma().getLanguage()).isEqualTo(idioma);
            return Optional.of(new PedidoDetalle("WM-0016", 10L, "pagado", "web", "MX", "MXN", null,
                    null, null, null, null, null, null, null, BigDecimal.TEN, null, null, null,
                    null, null, null, null, null, null, null));
        });
        when(pedidos.lineasPorFolio("WM-0016", 10L)).thenReturn(List.of(
                new LineaPedido("SKU", "Café", null, null, 1, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN)));
        when(pedidos.devolucionesPorFolio("WM-0016", 10L)).thenReturn(List.of(
                new DevolucionPedido(5L, "WM-0016", "SKU", "Café", 1, null, "pendiente", null, null, null)));
        when(pedidos.pagosPorFolio("WM-0016", 10L)).thenReturn(List.of(
                new PagoPedido("efectivo", "pagado", BigDecimal.TEN, null, null)));

        var respuesta = consultar("pedido", """
                {"folio":" wm  0016 ","sessionToken":"simulado","locale":"%s",
                 "customer_id":20,"clienteId":20,"cliente_id":20,"email":"ignorado"}
                """.formatted(idioma)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ENCONTRADO"))
                .andExpect(jsonPath("$.locale").value(idioma))
                .andExpect(jsonPath("$.referencia").value("pedido:WM-0016"))
                .andExpect(jsonPath("$.pedido.numeroOrden").value("WM-0016"))
                .andExpect(jsonPath("$.lineas[0].sku").value("SKU"))
                .andExpect(jsonPath("$.devoluciones[0].devolucionId").value(5))
                .andExpect(jsonPath("$.pagos[0].monto").value(10)).andReturn().getResponse();
        assertThat(respuesta.getContentAsString()).doesNotContain("email", "correo", "telefono", "direccion",
                "sessionToken", "simulado", "ignorado");
        verify(sesiones).resolver("simulado");
        verify(pedidos).pedidoPorFolio("WM-0016", 10L);
        verify(pedidos).lineasPorFolio("WM-0016", 10L);
        verify(pedidos).devolucionesPorFolio("WM-0016", 10L);
        verify(pedidos).pagosPorFolio("WM-0016", 10L);
        verifyNoMoreInteractions(pedidos);
    }

    @Test
    void solicitudDePedidoRedactaElToken() {
        var consulta = new ElevenAgentsToolsController.ConsultaPedido("WM-0016", "simulado", "es");
        assertThat(consulta.toString()).contains("***").doesNotContain("simulado");
    }

    @Test
    void precioNormalizaSkuYPaisYDevuelveLaReferenciaEnElIdiomaDelTurno() throws Exception {
        when(pedidos.precioPorSkuYPais("WM-CC-2401", "MX")).thenAnswer(invocacion -> {
            assertThat(Mensajes.idioma()).isEqualTo(Locale.ENGLISH);
            return Optional.of(new ProductoPrecio("WM-CC-2401", "Coffee", null, null, 500, null,
                    "MX", "MXN", BigDecimal.TEN));
        });
        consultar("precio", """
                {"sku":" wm-cc-2401 ","pais":" mx ","locale":"en_US"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ENCONTRADO"))
                .andExpect(jsonPath("$.locale").value("en"))
                .andExpect(jsonPath("$.referencia").value("producto:WM-CC-2401"))
                .andExpect(jsonPath("$.producto.nombre").value("Coffee"))
                .andExpect(jsonPath("$.producto.precioLista").value(10));
    }

    @Test
    void precioAusenteDevuelveLosParametrosNormalizados() throws Exception {
        consultar("precio", """
                {"sku":" wm-cc-2401 ","pais":" mx "}
                """).andExpect(status().isOk()).andExpect(content().json("""
                        {"estado":"NO_ENCONTRADO","locale":"es","sku":"WM-CC-2401","pais":"MX"}
                        """, STRICT));
        verify(pedidos).precioPorSkuYPais("WM-CC-2401", "MX");
    }

    @Test
    void precioNoExponeElFalloDePostgres() throws Exception {
        when(pedidos.precioPorSkuYPais("WM-CC-2401", "MX"))
                .thenThrow(new DataAccessResourceFailureException("detalle interno"));
        consultar("precio", """
                {"sku":"WM-CC-2401","pais":"MX"}
                """).andExpect(status().isServiceUnavailable())
                .andExpect(content().json(ERROR_DATOS, STRICT));
    }

    private MockHttpServletRequestBuilder peticion(String herramienta, String json) {
        return post(RUTA + herramienta).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private ResultActions consultar(String herramienta, String json) throws Exception {
        return mvc.perform(peticion(herramienta, json).header(HttpHeaders.AUTHORIZATION, "Bearer simulado-local"));
    }

    private void simularSesion(Long clienteId) {
        when(sesiones.resolver("simulado")).thenReturn(Optional.of(
                new SesionVozActiva("simulado", "operador", clienteId, null, Locale.ENGLISH, Instant.MAX)));
    }

    private static ResultadoFuente fuente(ColeccionConocimiento coleccion, String idioma) {
        boolean politica = coleccion == ColeccionConocimiento.POLICY;
        String documento = politica ? "POL-DEVO-002" : "FAQ-DEVO-009";
        return new ResultadoFuente(1, 1, politica ? documento + "#5" : documento, coleccion,
                documento, politica ? 5 : null, "Devoluciones", politica ? "Plazos" : null, "30 días",
                null, "contenido fuera del extracto", null, null, 1, "MX", idioma, null, null,
                politica ? "2027-12-31" : null, coleccion.estadoVigente(), 1, politica, null);
    }
}

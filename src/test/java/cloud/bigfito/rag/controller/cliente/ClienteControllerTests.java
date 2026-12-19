package cloud.bigfito.rag.controller.cliente;

import org.springframework.security.test.context.support.WithMockUser;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.EstadoIdentificacionCliente;
import cloud.bigfito.rag.model.cliente.ResultadoIdentificacionCliente;
import cloud.bigfito.rag.model.memoriacliente.CierrePendiente;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.springframework.context.annotation.Import;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(username = "maria.lopez")
@WebMvcTest({ClienteController.class, ConversacionController.class})
@Import(PresentadorEstados.class)
class ClienteControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClienteService clienteService;

    @MockitoBean
    private CopilotoService copilotoService;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @Test
    void coincidenciaUnicaGuardaSoloElNumeroLongEnSesion() throws Exception {
        ClientePerfil ana = cliente(1, "Ana", "Solís");
        when(clienteService.identificar("correo", "ana.solis@correo.demo")).thenReturn(unico(ana));
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/clientes/identificar").with(csrf()).session(session)
                        .param("campo", "correo").param("criterio", "ana.solis@correo.demo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"));

        assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isEqualTo(1L);
        assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isInstanceOf(Long.class);
    }

    @Test
    void variasCoincidenciasNoSeleccionanYLaSeleccionSeRevalida() throws Exception {
        List<ClientePerfil> camilas = List.of(cliente(4, "Camila", "Hernández"), cliente(7, "Camila", "Torres"));
        ResultadoIdentificacionCliente varios = ResultadoIdentificacionCliente.de(
                EstadoIdentificacionCliente.VARIOS, camilas, ClienteService.MENSAJE_VARIOS
        );
        when(clienteService.identificar("nombre", "Camila")).thenReturn(varios);
        when(clienteService.revalidar(7)).thenReturn(Optional.of(camilas.get(1)));
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/clientes/identificar").with(csrf()).session(session)
                        .param("campo", "nombre").param("criterio", "Camila"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("resultadoIdentificacion", varios))
                .andExpect(flash().attribute("campoCliente", "nombre"))
                .andExpect(flash().attribute("criterioCliente", "Camila"));
        assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isNull();

        mockMvc.perform(get("/home").session(session)
                        .flashAttr("resultadoIdentificacion", varios)
                        .flashAttr("campoCliente", "nombre")
                        .flashAttr("criterioCliente", "Camila"))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(Jsoup.parse(result.getResponse().getContentAsString())
                        .select("#cliente details[open] form[action=/clientes/seleccionar]")).hasSize(2))
                .andExpect(content().string(containsString("Camila Hernández")))
                .andExpect(content().string(containsString("Camila Torres")))
                .andExpect(content().string(containsString("Seleccionar a Camila Torres, cliente 7")))
                .andExpect(content().string(containsString("action=\"/clientes/seleccionar\"")));

        mockMvc.perform(post("/clientes/seleccionar").with(csrf()).session(session).param("clienteId", "7"))
                .andExpect(status().is3xxRedirection());
        verify(clienteService).revalidar(7);
        assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isEqualTo(7L);
    }

    @Test
    void seleccionManipuladaCeroONegativaNoQuedaEnSesion() throws Exception {
        for (String valor : new String[]{"999", "0", "-1", "texto"}) {
            if ("999".equals(valor)) {
                when(clienteService.revalidar(999)).thenReturn(Optional.empty());
            }
            MockHttpSession session = new MockHttpSession();
            session.setAttribute(ClienteController.CLIENTE_SESION, 1L);

            mockMvc.perform(post("/clientes/seleccionar").with(csrf()).session(session).param("clienteId", valor))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(flash().attribute("errorIdentificacion", ClienteController.ERROR_SELECCION));

            assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isNull();
        }
    }

    @Test
    void cambiarYQuitarClienteLimpianLaSesion() throws Exception {
        for (String accion : new String[]{"cambiar", "quitar"}) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute(ClienteController.CLIENTE_SESION, 1L);
            session.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, "activa");
            session.setAttribute(ClienteController.CONVERSACION_FINALIZADA_SESION, "finalizada");
            session.setAttribute(CierrePendiente.ATRIBUTO_SESION, new CierrePendiente("activa", 1L, null));

            mockMvc.perform(post("/clientes/" + accion).with(csrf()).session(session))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/home"));

            assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isNull();
            assertThat(session.getAttribute(ConversacionMemoriaService.CONVERSACION_SESION)).isNull();
            assertThat(session.getAttribute(ClienteController.CONVERSACION_FINALIZADA_SESION)).isNull();
            assertThat(session.getAttribute(CierrePendiente.ATRIBUTO_SESION)).isNull();
        }
    }

    @Test
    void barraConservaNombreDeCienCaracteresContactoPedidosYAccionesSinJs() throws Exception {
        String nombre = "W".repeat(100);
        when(clienteService.revalidar(1)).thenReturn(Optional.of(
                new ClientePerfil(1L, nombre, "", "correo@correo.demo", "12345678", 6L)));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ClienteController.CLIENTE_SESION, 1L);
        mockMvc.perform(get("/home").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"cliente-nombre\">" + nombre + "</strong>")))
                .andExpect(content().string(containsString("aria-controls=\"datos-contacto\"")))
                .andExpect(content().string(containsString("correo@correo.demo")))
                .andExpect(content().string(containsString("12345678")))
                .andExpect(content().string(containsString("href=\"/pedidos\"")))
                .andExpect(content().string(containsString("class=\"cliente-cantidad\">6</span>")))
                .andExpect(content().string(containsString("<details class=\"cliente-acciones\">")))
                .andExpect(content().string(containsString("action=\"/clientes/cambiar\"")))
                .andExpect(content().string(containsString("action=\"/clientes/quitar\"")));
    }

    @Test
    void homeMuestraFichaRevalidadaOConsultaGeneralSinCliente() throws Exception {
        ClientePerfil ana = cliente(1, "Ana", "Solís");
        when(clienteService.revalidar(1)).thenReturn(Optional.of(ana));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ClienteController.CLIENTE_SESION, 1L);

        mockMvc.perform(get("/home").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cliente identificado")))
                .andExpect(content().string(containsString("Ana Solís")))
                .andExpect(content().string(containsString("action=\"/clientes/quitar\"")))
                .andExpect(content().string(not(containsString("Consulta general"))));

        mockMvc.perform(get("/home"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sin cliente identificado, la consulta será general.")))
                .andExpect(content().string(containsString("method=\"post\"")))
                .andExpect(content().string(containsString("action=\"/clientes/identificar\"")))
                .andExpect(content().string(containsString("Buscar por")))
                .andExpect(content().string(containsString("name=\"campo\"")))
                .andExpect(content().string(containsString("/css/conversacion.css")))
                .andExpect(content().string(containsString("/js/identificar-cliente.js")))
                .andExpect(result -> assertThat(Jsoup.parse(result.getResponse().getContentAsString())
                        .select("details.cliente-identificar:not([open]) #client-form #client-submit.btn-primary"))
                        .hasSize(1));
    }

    @Test
    void clienteInvalidoEnSesionSeRetiraAntesDeConsultar() throws Exception {
        when(clienteService.revalidar(99)).thenReturn(Optional.empty());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ClienteController.CLIENTE_SESION, 99L);

        mockMvc.perform(get("/home").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Identifica al cliente")));

        assertThat(session.getAttribute(ClienteController.CLIENTE_SESION)).isNull();
    }

    @Test
    void alVolverRenderizaEtiquetaEjemploYAyudaDeLosCincoCampos() throws Exception {
        ResultadoIdentificacionCliente invalido = ResultadoIdentificacionCliente.de(
                EstadoIdentificacionCliente.INVALIDO, List.of(), "Escribe un folio con el formato WM- seguido de dígitos.");
        when(clienteService.identificar("folio", "Ana")).thenReturn(invalido);

        mockMvc.perform(post("/clientes/identificar").with(csrf())
                        .param("campo", "folio").param("criterio", "Ana"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("campoCliente", "folio"))
                .andExpect(flash().attribute("criterioCliente", "Ana"));

        ResultadoIdentificacionCliente ninguno = ResultadoIdentificacionCliente.de(
                EstadoIdentificacionCliente.NINGUNO, List.of(), ClienteService.MENSAJE_NINGUNO);
        for (String[] campo : List.of(
                new String[]{"nombre", "Nombre del cliente", "Ejemplo: Ana Solís",
                        "Escribe el nombre, el apellido o una parte. Respeta los acentos."},
                new String[]{"correo", "Correo electrónico", "Ejemplo: ana.solis@correo.demo",
                        "Escribe el correo completo."},
                new String[]{"numero", "Número de cliente", "Ejemplo: 1",
                        "Escribe solo el número, sin prefijo."},
                new String[]{"telefono", "Teléfono celular", "Ejemplo: +52 55 0001 0001",
                        "Escribe al menos ocho dígitos. El código del país es opcional."},
                new String[]{"folio", "Folio de pedido", "Ejemplo: WM-0010",
                        "Escribe el folio completo. Se identifica al titular del pedido."})) {
            mockMvc.perform(get("/home")
                            .flashAttr("resultadoIdentificacion", "folio".equals(campo[0]) ? invalido : ninguno)
                            .flashAttr("campoCliente", campo[0])
                            .flashAttr("criterioCliente", "Ana"))
                    .andExpect(status().isOk())
                    .andExpect(result -> assertThat(Jsoup.parse(result.getResponse().getContentAsString())
                            .select("details.cliente-identificar[open] #client-query")).hasSize(1))
                    .andExpect(content().string(containsString(
                            "value=\"" + campo[0] + "\" checked=\"checked\"")))
                    .andExpect(content().string(containsString(
                            "for=\"client-query\" id=\"client-query-label\">" + campo[1] + "</label>")))
                    .andExpect(content().string(containsString("placeholder=\"" + campo[2] + "\"")))
                    .andExpect(content().string(containsString(
                            "id=\"client-query-help\">" + campo[3] + "</p>")))
                    .andExpect(content().string(containsString("value=\"Ana\"")));
        }
    }

    private static ResultadoIdentificacionCliente unico(ClientePerfil cliente) {
        return ResultadoIdentificacionCliente.de(EstadoIdentificacionCliente.UNICO, List.of(cliente), null);
    }

    private static ClientePerfil cliente(long id, String nombre, String apellido) {
        return new ClientePerfil(id, nombre, apellido, "cliente@correo.demo", "+525500010001", 2);
    }
}

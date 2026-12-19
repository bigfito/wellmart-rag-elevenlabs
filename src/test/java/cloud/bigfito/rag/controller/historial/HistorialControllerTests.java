package cloud.bigfito.rag.controller.historial;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.historial.OrdenHistorial;
import cloud.bigfito.rag.model.historial.PaginaConversaciones;
import cloud.bigfito.rag.model.historial.ResumenConversacion;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.historial.HistorialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(username = "prueba.it.his")
@WebMvcTest(HistorialController.class)
class HistorialControllerTests {

    private static final long CLIENTE = 920001L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HistorialService historial;

    @MockitoBean
    private ClienteService clientes;

    @BeforeEach
    void tamanosReales() {
        when(historial.tamanoValido(anyInt())).thenAnswer(invocacion -> {
            int pedido = invocacion.getArgument(0);
            return pedido == 50 || pedido == 75 || pedido == 100 ? pedido : 50;
        });
    }

    @Test
    @DisplayName("sin cliente identificado no consulta el historial y enlaza a inicio")
    void sinClienteIdentificadoNoConsultaElHistorial() throws Exception {
        mockMvc.perform(get("/historial"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HistorialController.SIN_CLIENTE)))
                .andExpect(content().string(containsString("href=\"/home\"")))
                .andExpect(content().string(containsString("href=\"/historial\"")));

        verify(historial, org.mockito.Mockito.never()).listar(anyLong(), any(), anyInt(), anyInt());
        verify(historial, org.mockito.Mockito.never()).buscar(anyLong(), any(), any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("el número de cliente de la dirección se ignora")
    void elNumeroDeClienteDeLaDireccionSeIgnora() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.listar(eq(CLIENTE), eq(OrdenHistorial.FECHA_ASC), eq(2), eq(75)))
                .thenReturn(pagina(List.of(resumen("hist-1", "Devolución")), 2, 75, 80, false));

        mockMvc.perform(get("/historial").session(sesion())
                        .param("cliente", "1")
                        .param("orden", "fecha-asc")
                        .param("tamano", "75")
                        .param("pagina", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("orden=fecha-asc")))
                .andExpect(content().string(containsString("tamano=75")))
                .andExpect(content().string(containsString("pagina=2")))
                .andExpect(content().string(containsString("Devolución")));

        verify(historial).listar(CLIENTE, OrdenHistorial.FECHA_ASC, 2, 75);
        verify(historial, org.mockito.Mockito.never()).listar(eq(1L), any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("la búsqueda de texto deja el tipo seleccionado y oculta el orden por fecha")
    void laBusquedaDeTextoDejaElTipoSeleccionado() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.buscar(eq(CLIENTE), eq("devolución"), eq(TipoBusqueda.TEXTO), eq(1), eq(50)))
                .thenReturn(new HistorialService.ResultadoBusqueda(
                        pagina(List.of(resumen("hist-2", "Plazo de devolución")), 1, 50, 1, true), null));

        mockMvc.perform(get("/historial").session(sesion())
                        .param("consulta", "devolución")
                        .param("tipo", "texto"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"texto\"")))
                .andExpect(content().string(containsString("selected=\"selected\">Texto</option>")))
                .andExpect(content().string(not(containsString("Fecha descendente"))));
    }

    @Test
    @DisplayName("este cliente no tiene conversaciones no es lo mismo que la búsqueda vacía")
    void losMensajesDeListaVaciaYBusquedaVaciaSonDistintos() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.listar(anyLong(), any(), anyInt(), anyInt()))
                .thenReturn(pagina(List.of(), 1, 50, 0, false));
        when(historial.buscar(eq(CLIENTE), eq("mariposa"), eq(TipoBusqueda.HIBRIDA), eq(1), eq(50)))
                .thenReturn(new HistorialService.ResultadoBusqueda(pagina(List.of(), 1, 50, 0, true), null));

        mockMvc.perform(get("/historial").session(sesion()))
                .andExpect(content().string(containsString(HistorialController.SIN_CONVERSACIONES)))
                .andExpect(content().string(not(containsString(HistorialController.SIN_RESULTADOS))));

        mockMvc.perform(get("/historial").session(sesion()).param("consulta", "mariposa"))
                .andExpect(content().string(containsString(HistorialController.SIN_RESULTADOS)))
                .andExpect(content().string(not(containsString(HistorialController.SIN_CONVERSACIONES))));
    }

    @Test
    @DisplayName("si fallan los vectores ofrece texto sin cambiar el tipo elegido")
    void siFallanLosVectoresOfreceTextoSinCambiarElTipo() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.buscar(eq(CLIENTE), eq("envío"), eq(TipoBusqueda.HIBRIDA), eq(1), eq(50)))
                .thenReturn(new HistorialService.ResultadoBusqueda(
                        pagina(List.of(), 1, 50, 0, true), HistorialService.AVISO_VECTORES));

        mockMvc.perform(get("/historial").session(sesion()).param("consulta", "envío").param("tipo", "hibrida"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HistorialService.AVISO_VECTORES)))
                .andExpect(content().string(containsString("tipo=texto")))
                .andExpect(content().string(containsString("selected=\"selected\">Híbrida</option>")));
    }

    @Test
    @DisplayName("el panel lateral no inserta la página de acceso")
    void elPanelLateralNoInsertaLaPaginaDeAcceso() throws Exception {
        mockMvc.perform(get("/historial/panel"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(HistorialController.SIN_CLIENTE)))
                .andExpect(content().string(not(containsString("Acceso de operadores"))))
                .andExpect(content().string(not(containsString("name=\"password\""))));
    }

    @Test
    @DisplayName("una conversación de otro cliente responde 404 con el mismo mensaje")
    void unaConversacionDeOtroClienteResponde404ConElMismoMensaje() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.abrir("hist-ajena", CLIENTE)).thenReturn(Optional.empty());
        when(historial.abrir("hist-inexistente", CLIENTE)).thenReturn(Optional.empty());

        mockMvc.perform(get("/historial/hist-ajena").session(sesion()))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString(HistorialController.NO_ENCONTRADA)));
        mockMvc.perform(get("/historial/hist-inexistente").session(sesion()))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString(HistorialController.NO_ENCONTRADA)));
    }

    @Test
    @DisplayName("pagina inválida o desbordada no responde 400")
    void paginaInvalidaOExcesivaNoResponde400() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.listar(eq(CLIENTE), any(), eq(1), eq(50)))
                .thenReturn(pagina(List.of(), 1, 50, 0, false));

        mockMvc.perform(get("/historial").session(sesion()).param("pagina", "abc"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/historial/panel").session(sesion()).param("pagina", "99999999999"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("el título de la conversación se escapa y no se interpreta como html")
    void elTituloSeEscapa() throws Exception {
        when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(perfil()));
        when(historial.listar(anyLong(), any(), anyInt(), anyInt()))
                .thenReturn(pagina(List.of(resumen("hist-3", "<script>alerta</script>")), 1, 50, 1, false));

        mockMvc.perform(get("/historial").session(sesion()))
                .andExpect(content().string(containsString("&lt;script&gt;alerta&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alerta</script>"))));
    }

    private static MockHttpSession sesion() {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ClienteController.CLIENTE_SESION, CLIENTE);
        return sesion;
    }

    private static ClientePerfil perfil() {
        return new ClientePerfil(CLIENTE, "Camila", "Restrepo", "camila@demo", "+525500009200", 1);
    }

    private static ResumenConversacion resumen(String id, String titulo) {
        return new ResumenConversacion(id, titulo, Instant.parse("2026-12-10T18:00:00Z"), "otro.operador");
    }

    private static PaginaConversaciones pagina(
            List<ResumenConversacion> elementos, int numero, int tamano, long total, boolean busqueda) {
        int paginas = total == 0 ? 0 : (int) ((total + tamano - 1) / tamano);
        return new PaginaConversaciones(elementos, numero, tamano, total, paginas, busqueda);
    }

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }
}

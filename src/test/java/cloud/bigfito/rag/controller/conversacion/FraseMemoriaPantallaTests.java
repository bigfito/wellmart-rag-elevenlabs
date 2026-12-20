package cloud.bigfito.rag.controller.conversacion;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.pedido.ProductoPrecio;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La pantalla distingue una frase que sale de una memoria del cliente (RF-04).
 */
@WebMvcTest(ConversacionController.class)
@WithMockUser(username = "prueba.it.mem")
@Import(PresentadorEstados.class)
class FraseMemoriaPantallaTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CopilotoService copilotoService;

    @MockitoBean
    private ClienteService clienteService;

    @TestConfiguration
    static class ZonaTestConfig {
        @Bean
        ZoneId wellmartZoneId() {
            return ZoneId.of("America/Mexico_City");
        }
    }

    @Test
    void unaFraseDeMemoriaSeMuestraConElTextoMemoriaDelClienteYSinSuIdentificador() throws Exception {
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES, "¿Cómo prefiere devolver?", TipoBusqueda.HIBRIDA,
                Instant.parse("2026-12-11T18:00:00Z"),
                List.of(FraseRespuesta.memoria("El cliente prefiere devolver sus compras en la tienda física de su país.", "mem2-id-real")),
                List.of(), List.of(), null, null, List.of(), List.of(),
                new ResultadosBusqueda("¿Cómo prefiere devolver?", TipoBusqueda.HIBRIDA, List.of(), List.of()),
                RecuperacionMemorias.consultaGeneral(), null);
        when(copilotoService.responder(anyString(), any())).thenReturn(respuesta);

        String html = mockMvc.perform(post("/home").with(csrf())
                        .param("consulta", "¿Cómo prefiere devolver?").param("modo", "hibrida"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        int frase = html.indexOf("El cliente prefiere devolver sus compras en la tienda física de su país.");
        assertThat(frase).isPositive();
        String despues = html.substring(frase, Math.min(html.length(), frase + 400));
        assertThat(despues).contains("data-memoria-cliente=\"true\"").contains("Memoria del cliente");
        assertThat(html).doesNotContain("mem2-id-real");
        var boton = Jsoup.parse(html).selectFirst("button[type=button][data-memoria-cliente=true]");
        assertThat(boton.text()).isEqualTo("Memoria del cliente");
        assertThat(boton.attr("aria-controls")).isEqualTo("panel-memoria");
        assertThat(boton.attr("aria-label")).contains("Memoria del cliente");
    }

    @Test
    void elProductoSeRenderizaConSuEvidenciaEscapadaEnCadaCita() throws Exception {
        var frase = FraseRespuesta.dato("Cuesta 349.00 MXN.", "producto:WM-CC-2402")
                .conProducto(new ProductoPrecio("WM-CC-2402", "Crema <suave>", "L", "50 ml", 50,
                        "demo", "MX", "MXN", new java.math.BigDecimal("349.00")));
        var respuesta = new RespuestaCopiloto(EstadoRespuestaCopiloto.CON_FUENTES, "Precio", TipoBusqueda.HIBRIDA,
                Instant.now(), List.of(frase), List.of(frase), List.of(), null, null, List.of(), List.of(),
                new ResultadosBusqueda("Precio", TipoBusqueda.HIBRIDA, List.of(), List.of()));
        when(copilotoService.responder(anyString(), any())).thenReturn(respuesta);
        var html = mockMvc.perform(post("/home").with(csrf()).param("consulta", "Precio").param("modo", "hibrida"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var documento = Jsoup.parse(html);
        assertThat(documento.select("button[type=button][data-producto=true]")).hasSize(2).allSatisfy(boton -> {
            assertThat(boton.attr("data-cite")).isEqualTo("producto:WM-CC-2402");
            assertThat(boton.attr("aria-label")).contains("WM-CC-2402");
            assertThat(boton.attr("data-cita-textual")).contains("Crema <suave>", "349.00 MXN");
        });
        assertThat(documento.select("suave")).isEmpty();
    }

    @Test
    void elAvisoDeIdentificacionNoSugiereReformular() throws Exception {
        var respuesta = new RespuestaCopiloto(EstadoRespuestaCopiloto.SIN_INFORMACION, "Pedido", TipoBusqueda.HIBRIDA,
                Instant.now(), List.of(), List.of(), List.of(), RespuestaCopiloto.AVISO_IDENTIFICAR_CLIENTE,
                null, List.of(), List.of(), new ResultadosBusqueda("Pedido", TipoBusqueda.HIBRIDA, List.of(), List.of()));
        when(copilotoService.responder(anyString(), any())).thenReturn(respuesta);
        var html = mockMvc.perform(post("/home").with(csrf()).param("consulta", "Pedido").param("modo", "hibrida"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains("Identificación del cliente", "identifica al cliente").doesNotContain("reformula la consulta");
    }

    @Test
    void alCambiarIdiomaSeConservanLasFrasesYSeTraducenLosControlesEnHtmlYEnLaRecuperacion() throws Exception {
        var memoria = FraseRespuesta.memoria("Prefiere devolver sus compras por paquetería.", "id-privado");
        var producto = FraseRespuesta.dato("Cuesta 349.00 MXN.", "producto:WM-CC-2402")
                .conProducto(new ProductoPrecio("WM-CC-2402", "Crema <suave>", "L", "50 ml", 50,
                        "demo", "MX", "MXN", new java.math.BigDecimal("349.00")));
        var respuesta = new RespuestaCopiloto(EstadoRespuestaCopiloto.CON_FUENTES, "Precio", TipoBusqueda.HIBRIDA,
                Instant.now(), List.of(memoria, producto), List.of(), List.of(), null, null, List.of(), List.of(),
                new ResultadosBusqueda("Precio", TipoBusqueda.HIBRIDA, List.of(), List.of()));
        when(copilotoService.responder(anyString(), any())).thenReturn(respuesta);
        String html = mockMvc.perform(post("/home").with(csrf()).header("Accept-Language", "en-US")
                        .param("consulta", "Price").param("modo", "hibrida"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).contains(memoria.texto(), producto.texto()).doesNotContain("id-privado");
        var doc = Jsoup.parse(html);
        var accion = doc.selectFirst("button[data-memoria-cliente=true]");
        assertThat(accion.text()).isEqualTo("Customer memory");
        assertThat(accion.attr("aria-label")).isEqualTo("View customer memory");
        assertThat(accion.attr("aria-controls")).isEqualTo("panel-memoria");
        var boton = doc.selectFirst("button[data-producto=true]");
        assertThat(boton.attr("data-cite")).isEqualTo("product:WM-CC-2402");
        assertThat(boton.attr("data-cita-textual")).contains("List price 349.00 MXN");
        assertThat(doc.select("suave")).isEmpty();

        var zona = ZoneId.of("America/Mexico_City");
        var original = cloud.bigfito.rag.model.conversacion.VistaTurno.desde(respuesta, zona);
        var recuperada = Mensajes.conIdioma(Locale.US, () -> original.paraInterfaz(zona));
        assertThat(recuperada.respuestaDirecta().getFirst().etiquetaCita()).isEqualTo("Customer memory");
        assertThat(recuperada.respuestaDirecta().getLast().esProducto()).isTrue();
        assertThat(recuperada.respuestaDirecta().getLast().citaTextual()).contains("List price");
        assertThat(original.respuestaDirecta().getLast().etiquetaCita()).isEqualTo("producto:WM-CC-2402");
    }
}

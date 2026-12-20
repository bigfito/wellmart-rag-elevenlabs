package cloud.bigfito.rag.controller.historial;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.conversacion.VistaAvisoEscalamiento;
import cloud.bigfito.rag.model.conversacion.VistaFrase;
import cloud.bigfito.rag.model.conversacion.VistaTurno;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.historial.ResumenConversacion;
import cloud.bigfito.rag.model.memoriacliente.VistaPropuestaMemoria;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.historial.HistorialService;
import org.jsoup.Jsoup;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser(username = "prueba.it.his")
@WebMvcTest(HistorialController.class)
class HistorialDetallePantallaTests {

  private static final long CLIENTE = 920001L;

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private HistorialService historial;

  @MockitoBean
  private ClienteService clientes;

  @BeforeEach
  void clienteIdentificado() {
    when(clientes.revalidar(CLIENTE)).thenReturn(Optional.of(
            new cloud.bigfito.rag.model.cliente.ClientePerfil(CLIENTE, "Camila", "Restrepo", "camila@demo", "+525500009200", 1)));
  }

  @Test
  @DisplayName("un turno fallido no pinta la respuesta vacía ni Copiar respuesta")
  void unTurnoFallidoNoPintaLaRespuestaVacia() throws Exception {
    when(historial.abrir("hist-detalle", CLIENTE)).thenReturn(Optional.of(
            new HistorialService.LecturaConversacion(
                    new ResumenConversacion("hist-detalle", "Prueba", Instant.parse("2026-12-10T18:00:00Z"), "ana.operadora"),
                    List.of(turnoFallido(), turnoCorrecto()),
                    rastrosVacios(2)
            )));

    mockMvc.perform(get("/historial/hist-detalle").session(sesion()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("No pudimos generar la respuesta")))
            .andExpect(content().string(not(containsString("data-turno-respuesta=\"1\""))))
            .andExpect(content().string(containsString("data-turno-respuesta=\"2\"")))
            .andExpect(content().string(containsString("Respuesta fundamentada del primer turno")));
  }

  @Test
  void unTurnoAntiguoConservaElSkuYLaAtribucionSinAbrirMemorias() throws Exception {
    var turno = new VistaTurno(EstadoRespuestaCopiloto.CON_FUENTES, "Consulta", "Híbrida",
            "2026-12-10T18:01:00Z", "10 dic 2026",
            List.of(new VistaFrase("Precio", false, null, "producto:WM-CC-2402", null, true, null),
                    new VistaFrase("Preferencia", false, null, "Memoria del cliente", null, false, null, true)),
            List.of(), List.of(), null, null, "Precio. Preferencia.", List.of(), List.of(), List.of(), List.of());
    when(historial.abrir("hist-detalle", CLIENTE)).thenReturn(Optional.of(
            new HistorialService.LecturaConversacion(
                    new ResumenConversacion("hist-detalle", "Prueba", Instant.now(), "ana.operadora"),
                    List.of(turno), rastrosVacios(1))));
    var html = mockMvc.perform(get("/historial/hist-detalle").session(sesion()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    var doc = Jsoup.parse(html);
    assertThat(doc.select("button[data-cite]").attr("data-cite")).isEqualTo("producto:WM-CC-2402");
    assertThat(doc.select("span[data-memoria-cliente]").text()).isEqualTo("Memoria del cliente");
    assertThat(doc.select("button[data-memoria-cliente], #tab-memoria")).isEmpty();
  }

  @Test
  void elHistorialConservaElAvisoDePedidosSinOfrecerUnaRespuestaVacia() throws Exception {
    VistaTurno turno = new VistaTurno(EstadoRespuestaCopiloto.SIN_INFORMACION,
            "Consulta por folio", "Híbrida", "2026-12-10T18:01:00Z", "10 dic 2026",
            List.of(), List.of(), List.of(), RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS, null, "",
            List.of(), List.of(), List.of(), List.of());
    when(historial.abrir("hist-detalle", CLIENTE)).thenReturn(Optional.of(
            new HistorialService.LecturaConversacion(
                    new ResumenConversacion("hist-detalle", "Prueba", Instant.parse("2026-12-10T18:00:00Z"), "ana.operadora"),
                    List.of(turno), rastrosVacios(1))));

    mockMvc.perform(get("/historial/hist-detalle").session(sesion()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Acceso a pedidos")))
            .andExpect(content().string(containsString(RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS)))
            .andExpect(content().string(not(containsString("data-turno-respuesta="))));
  }

  @Test
  @DisplayName("el historial muestra la propuesta de memoria, pero no deja decidir")
  void laPropuestaDeMemoriaEsDeSoloLectura() throws Exception {
    VistaTurno pendiente = turnoCorrecto().conPropuestaMemoria(new VistaPropuestaMemoria(
            "turno-1", "return_preference", "Cómo prefiere devolver", "Prefiere devolver sus compras por paquetería.", null));
    when(historial.abrir("hist-detalle", CLIENTE)).thenReturn(Optional.of(
            new HistorialService.LecturaConversacion(
                    new ResumenConversacion("hist-detalle", "Prueba", Instant.parse("2026-12-10T18:00:00Z"), "ana.operadora"),
                    List.of(pendiente),
                    rastrosVacios(1)
            )));

    mockMvc.perform(get("/historial/hist-detalle").session(sesion()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Propuesta de memoria sin decisión")))
            .andExpect(content().string(containsString("Prefiere devolver sus compras por paquetería.")))
            .andExpect(content().string(not(containsString("/memoria-cliente/decision"))))
            .andExpect(content().string(not(containsString("Revisar y aprobar"))));
  }

  @Test
  @DisplayName("el historial muestra el aviso de escalamiento del turno, sin resolver ni descartar")
  void elHistorialMuestraElAvisoDeEscalamiento() throws Exception {
    VistaTurno escalado = turnoCorrecto().conAvisoEscalamiento(new VistaAvisoEscalamiento(
            "posible fraude", "Seguridad y Prevención de Fraude (seguridad@wellmart.example)",
            "Consulta: ¿Plazo de devolución?\nMotivo: posible fraude"));
    when(historial.abrir("hist-detalle", CLIENTE)).thenReturn(Optional.of(
            new HistorialService.LecturaConversacion(
                    new ResumenConversacion("hist-detalle", "Prueba", Instant.parse("2026-12-10T18:00:00Z"), "ana.operadora"),
                    List.of(escalado),
                    rastrosVacios(1)
            )));

    mockMvc.perform(get("/historial/hist-detalle").session(sesion()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Este caso debe escalarse")))
            .andExpect(content().string(containsString("Motivo: posible fraude")))
            .andExpect(content().string(containsString("Destino: Seguridad y Prevención de Fraude (seguridad@wellmart.example)")))
            .andExpect(content().string(containsString("Copiar resumen para escalar")))
            .andExpect(content().string(not(containsString(">Resolver<"))))
            .andExpect(content().string(not(containsString(">Descartar<"))));
  }

  private static List<cloud.bigfito.rag.model.conversacion.rastro.VistaRastro> rastrosVacios(int cantidad) {
    List<cloud.bigfito.rag.model.conversacion.rastro.VistaRastro> rastros = new ArrayList<>();
    for (int i = 0; i < cantidad; i++) {
      rastros.add(null);
    }
    return rastros;
  }

  private static MockHttpSession sesion() {
    MockHttpSession sesion = new MockHttpSession();
    sesion.setAttribute(ClienteController.CLIENTE_SESION, CLIENTE);
    return sesion;
  }

  private static VistaTurno turnoFallido() {
    return new VistaTurno(
            EstadoRespuestaCopiloto.FALLO_MODELO,
            "¿Consulta fallida?",
            "Híbrida",
            "2026-12-10T18:01:00Z",
            "10 dic 2026",
            List.of(),
            List.of(),
            List.of(),
            null,
            "No pudimos generar la respuesta del copiloto en la prueba.",
            "",
            List.of(),
            List.of(),
            List.of(),
            List.of()
    );
  }

  private static VistaTurno turnoCorrecto() {
    return new VistaTurno(
            EstadoRespuestaCopiloto.CON_FUENTES,
            "¿Plazo de devolución?",
            "Híbrida",
            "2026-12-10T18:02:00Z",
            "10 dic 2026",
            List.of(new VistaFrase("Respuesta fundamentada del primer turno.", false, null, null, null, false, null)),
            List.of(),
            List.of(),
            null,
            null,
            "Respuesta fundamentada del primer turno.",
            List.of(),
            List.of(),
            List.of(),
            List.of()
    );
  }

  @TestConfiguration
  static class ZonaTestConfig {
    @Bean
    ZoneId wellmartZoneId() {
      return ZoneId.of("America/Mexico_City");
    }
  }
}

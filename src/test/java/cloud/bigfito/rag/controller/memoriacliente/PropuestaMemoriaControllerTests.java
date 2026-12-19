package cloud.bigfito.rag.controller.memoriacliente;

import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.model.memoriacliente.DecisionMemoria;
import cloud.bigfito.rag.model.memoriacliente.ExcepcionMemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.ResultadoDecisionMemoria;
import cloud.bigfito.rag.service.acceso.OperadorAutenticadoService;
import cloud.bigfito.rag.service.memoria.ControlConcurrenciaConversacion;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.DecisionMemoriaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El navegador envía solo el turno y la decisión, por POST con CSRF; el cliente y la
 * conversación salen de la sesión del servidor (RF-04 y RF-44).
 */
@WebMvcTest(PropuestaMemoriaController.class)
@WithMockUser(username = "prueba.it.mem")
@Import({OperadorAutenticadoService.class, ControlConcurrenciaConversacion.class})
class PropuestaMemoriaControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ControlConcurrenciaConversacion controlConcurrencia;

    @MockitoBean
    private DecisionMemoriaService decisionService;

    @AfterEach
    void liberar() {
        controlConcurrencia.liberar("mem2-conversacion");
    }

    @Test
    void sinTokenCsrfSeRechazaYNoSeDecideNada() throws Exception {
        mockMvc.perform(post("/memoria-cliente/decision").session(sesion())
                        .param("turnId", "t1").param("decision", "approved"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(decisionService);
    }

    @Test
    void usaSoloElTurnoYLaDecisionYTomaClienteYConversacionDeLaSesionDelServidor() throws Exception {
        when(decisionService.decidir(anyString(), anyString(), any(), anyString(), any()))
                .thenReturn(new ResultadoDecisionMemoria(DecisionMemoria.APROBADA, false, "Prefiere devolver sus compras en la tienda física de su país."));

        mockMvc.perform(post("/memoria-cliente/decision").with(csrf()).session(sesion())
                        .param("turnId", "t1")
                        .param("decision", "approved")
                        .param("clienteId", "910099")
                        .param("conversacionId", "conversacion-ajena")
                        .param("contenido", "Texto inventado en el navegador"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home"))
                .andExpect(flash().attribute(PropuestaMemoriaController.AVISO_MEMORIA, "Memoria guardada con tu aprobación."));

        verify(decisionService).decidir(eq("mem2-conversacion"), eq("prueba.it.mem"), eq(910001L), eq("t1"),
                eq(DecisionMemoria.APROBADA));
    }

    @Test
    void conUnTurnoEnCursoNoSeDecideYSeAvisa() throws Exception {
        controlConcurrencia.intentarAdquirir("mem2-conversacion");

        mockMvc.perform(post("/memoria-cliente/decision").with(csrf()).session(sesion())
                        .param("turnId", "t1").param("decision", "discarded"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute(PropuestaMemoriaController.ERROR_MEMORIA,
                        ExcepcionMemoriaCliente.Codigo.TURNO_EN_CURSO.mensajeOperador()));
        verifyNoInteractions(decisionService);
    }

    @Test
    void siFallaElServicioDeVectoresLaPantallaLoDiceYLaPropuestaSiguePendiente() throws Exception {
        when(decisionService.decidir(anyString(), anyString(), any(), anyString(), any()))
                .thenThrow(new ExcepcionMemoriaCliente(ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE, "caído"));

        mockMvc.perform(post("/memoria-cliente/decision").with(csrf()).session(sesion())
                        .param("turnId", "t1").param("decision", "approved"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute(PropuestaMemoriaController.ERROR_MEMORIA,
                        ExcepcionMemoriaCliente.Codigo.VECTOR_NO_DISPONIBLE.mensajeOperador()));
    }

    @Test
    void unaDecisionDesconocidaNoLlegaAlServicio() throws Exception {
        mockMvc.perform(post("/memoria-cliente/decision").with(csrf()).session(sesion())
                        .param("turnId", "t1").param("decision", "guardar-todo"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(PropuestaMemoriaController.ERROR_MEMORIA));
        verifyNoInteractions(decisionService);
    }

    private static MockHttpSession sesion() {
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(ConversacionMemoriaService.CONVERSACION_SESION, "mem2-conversacion");
        sesion.setAttribute(ClienteController.CLIENTE_SESION, 910001L);
        return sesion;
    }
}

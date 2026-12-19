package cloud.bigfito.rag.evaluacion;

import java.time.Instant;
import java.util.List;

import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.memoriacliente.MemoriaCliente;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import static org.assertj.core.api.Assertions.assertThat;

/** El juez nunca aprueba veredictos desconocidos, incompletos o de otras frases. */
class JuezEvaluacionTests {

    @Test
    void elPromptIncluyeTituloSeccionFragmentoYCondiciones() {
        ResultadoFuente fuente = fuenteConCondiciones();
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES, "Pregunta", TipoBusqueda.HIBRIDA, Instant.EPOCH,
                List.of(new FraseRespuesta("Frase", cloud.bigfito.rag.model.copiloto.TipoFrase.FUENTE, fuente, "Texto parcial"),
                        FraseRespuesta.enlace("Otra")),
                List.of(), List.of(), null, null, List.of(fuente), List.of(fuente), null);
        StringBuilder promptRecibido = new StringBuilder();
        ChatModelMedidor modelo = new ChatModelMedidor(prompt -> {
            promptRecibido.append(prompt.getUserMessage().getText());
            AssistantMessage mensaje = new AssistantMessage("{\"veredictos\":[]}");
            Generation generacion = new Generation(mensaje);
            return new ChatResponse(List.of(generacion));
        });
        new JuezEvaluacion(modelo, ConfiguracionEvaluacion.cargar(), false)
                .juzgar(ConjuntoPreguntas.cargar().preguntas().getFirst(), respuesta, List.of());
        assertThat(promptRecibido.toString())
                .contains("Devolución parcial")
                .contains("Texto parcial")
                .contains("Condición de envío");
    }

    @Test
    void elPromptIncluyeLaMemoriaCitada() {
        String contenido = "Prefiere devolver sus compras en la tienda física de su país.";
        String textoFrase = "Prefieres devolver tus compras en la tienda física de tu país.";
        MemoriaCliente memoria = new MemoriaCliente(
                "eval-m1", 930041L, TipoMemoria.DATO, "return_preference", contenido,
                "eval-conversacion", "eval.calidad", Instant.EPOCH, Instant.EPOCH, Instant.EPOCH, 0.91);
        RespuestaCopiloto respuesta = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES, "Pregunta", TipoBusqueda.HIBRIDA, Instant.EPOCH,
                List.of(FraseRespuesta.memoria(textoFrase, "eval-m1")), List.of(), List.of(), null, null,
                List.of(), List.of(), null, RecuperacionMemorias.de(1, List.of(memoria)), null);
        StringBuilder promptRecibido = new StringBuilder();
        ChatModelMedidor modelo = new ChatModelMedidor(prompt -> {
            promptRecibido.append(prompt.getUserMessage().getText());
            return new ChatResponse(List.of(new Generation(new AssistantMessage(
                    "{\"veredictos\":[{\"frase\":\"" + textoFrase
                            + "\",\"veredicto\":\"respaldada\",\"motivo\":\"x\"}]}"))));
        });
        new JuezEvaluacion(modelo, ConfiguracionEvaluacion.cargar(), false)
                .juzgar(ConjuntoPreguntas.cargar().preguntas().getFirst(), respuesta, List.of());
        assertThat(promptRecibido.toString()).contains("contenidoMemoria").contains(contenido);
    }

    @Test
    void lasInstruccionesDefinenLosCuatroVeredictosYLaParáfrasis() {
        StringBuilder sistema = new StringBuilder();
        ChatModelMedidor modelo = new ChatModelMedidor(prompt -> {
            sistema.append(prompt.getSystemMessage().getText());
            return new ChatResponse(List.of(new Generation(new AssistantMessage("{\"veredictos\":[]}"))));
        });
        new JuezEvaluacion(modelo, ConfiguracionEvaluacion.cargar(), false)
                .juzgar(ConjuntoPreguntas.cargar().preguntas().getFirst(), respuesta(), List.of());
        assertThat(sistema.toString()).contains("respaldada", "contradice", "agrega_algo", "enlace_con_datos")
                .contains("paráfrasis", "pregunta", "alcance", "grave", "leve", "no aparece en las fuentes");
    }

    @Test
    void veredictoDesconocidoQuedaSinJuzgar() {
        assertThat(juez("[{\"frase\":\"Uno\",\"veredicto\":\"otro\",\"motivo\":\"x\"},"
                + "{\"frase\":\"Dos\",\"veredicto\":\"respaldada\",\"motivo\":\"y\"}]").sinJuzgar()).isTrue();
    }

    @Test
    void fraseDistintaQuedaSinJuzgar() {
        assertThat(juez("[{\"frase\":\"No recibida\",\"veredicto\":\"respaldada\",\"motivo\":\"x\"},"
                + "{\"frase\":\"Dos\",\"veredicto\":\"respaldada\",\"motivo\":\"y\"}]").sinJuzgar()).isTrue();
    }

    @Test
    void cantidadDistintaQuedaSinJuzgar() {
        assertThat(juez("[{\"frase\":\"Uno\",\"veredicto\":\"respaldada\",\"motivo\":\"x\"}]").sinJuzgar()).isTrue();
    }

    @Test
    void respuestaSinFrasesAdmiteCeroVeredictos() {
        ChatModelMedidor modelo = new ChatModelMedidor(prompt -> new ChatResponse(
                List.of(new Generation(new AssistantMessage("{\"veredictos\":[]}")))
        ));
        RespuestaCopiloto vacia = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.SIN_INFORMACION, "Pregunta", TipoBusqueda.HIBRIDA, Instant.EPOCH,
                List.of(), List.of(), List.of(), "Sin información", null, List.of(), List.of(), null);
        JuezEvaluacion.Resultado resultado = new JuezEvaluacion(modelo, ConfiguracionEvaluacion.cargar(), false)
                .juzgar(ConjuntoPreguntas.cargar().preguntas().getFirst(), vacia, List.of());
        assertThat(resultado.sinJuzgar()).isFalse();
    }

    @Test
    void dosVeredictosCoincidentesSonLegibles() {
        String salida = "[{\"frase\":\"Uno\",\"veredicto\":\"respaldada\",\"motivo\":\"x\"},"
                + "{\"frase\":\"Dos\",\"veredicto\":\"contradice\",\"motivo\":\"y\"}]";
        JuezEvaluacion.Resultado resultado = juez(salida);
        assertThat(resultado.sinJuzgar()).isFalse();
        assertThat(resultado.veredictos()).hasSize(2);
    }

    private static ResultadoFuente fuenteConCondiciones() {
        return new ResultadoFuente(
                1, 0.9, "FAQ-DEVO-007", ColeccionConocimiento.FAQ, "FAQ-DEVO-007", null,
                "Devolución parcial", null, "Texto parcial", "Condición de envío", "Completo",
                "faq", "returns", 1, "global", "es", "2026-12-01", null, null,
                "activo", 5, false, null);
    }

    private JuezEvaluacion.Resultado juez(String salida) {
        String payload = "{\"veredictos\":" + salida + "}";
        ChatModelMedidor modelo = new ChatModelMedidor(prompt -> new ChatResponse(
                List.of(new Generation(new AssistantMessage(payload)))
        ));
        return new JuezEvaluacion(modelo, ConfiguracionEvaluacion.cargar(), false).juzgar(
                ConjuntoPreguntas.cargar().preguntas().getFirst(), respuesta(), List.of());
    }

    private static RespuestaCopiloto respuesta() {
        return new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES,
                "Pregunta",
                TipoBusqueda.HIBRIDA,
                Instant.EPOCH,
                List.of(FraseRespuesta.enlace("Uno"), FraseRespuesta.enlace("Dos")),
                List.of(), List.of(), null, null, List.of(), List.of(), null
        );
    }
}

package cloud.bigfito.rag.service.copiloto;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import cloud.bigfito.rag.config.copiloto.CopilotoProperties;
import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.FinishReasonCategory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link CopilotoService} con un {@link ChatModel} simulado (RF-08, RF-20 y RF-46).
 */
@ExtendWith(OutputCaptureExtension.class)
class CopilotoServiceTests {

    private static final ZoneId ZONA_MEXICO = ZoneId.of("America/Mexico_City");
    private static final Clock RELOJ_FIJO = Clock.fixed(Instant.parse("2026-12-11T18:00:00Z"), ZONA_MEXICO);

    private static final String TEXTO_DEVO_001_2 =
            "Tienes 30 días naturales desde la entrega para solicitar una devolución. "
            + "El artículo debe conservar su empaque original.";
    private static final String TEXTO_FAQ_DEVO_001 =
            "Puedes devolver compras hechas en tienda o en línea dentro del plazo de la política.";

    private BusquedaConocimientoService busquedaService;
    private CopilotoProperties properties;
    private final AtomicReference<Prompt> ultimoPromptEnviado = new AtomicReference<>();

    @BeforeEach
    void configurar() {
        busquedaService = mock(BusquedaConocimientoService.class);
        when(busquedaService.esFuenteVigente(any(ResultadoFuente.class), any(LocalDate.class))).thenReturn(true);
        properties = CopilotoProperties.basicas(5, Duration.ofSeconds(30));
    }

    private CopilotoService crearServicio(ChatModel modeloSimulado, boolean conClaveApi) {
        return crearServicio(modeloSimulado, conClaveApi, properties);
    }

    private CopilotoService crearServicio(ChatModel modeloSimulado, boolean conClaveApi, CopilotoProperties props) {
        ChatClient chatClient = ChatClient.builder(modeloSimulado).build();
        return new CopilotoService(
                busquedaService,
                chatClient,
                props,
                RELOJ_FIJO,
                () -> conClaveApi,
                new ClassPathResource(CopilotoService.RUTA_INSTRUCCIONES)
        );
    }

    private ChatModel modeloConRespuestaJson(String json, String finishReason, FinishReasonCategory categoria) {
        return (Prompt prompt) -> {
            ultimoPromptEnviado.set(prompt);
            ChatGenerationMetadata meta = ChatGenerationMetadata.builder()
                    .finishReason(finishReason)
                    .finishReasonCategory(categoria)
                    .build();
            Generation gen = new Generation(new AssistantMessage(json), meta);
            return new ChatResponse(List.of(gen));
        };
    }

    private ChatModel modeloOk(String json) {
        return modeloConRespuestaJson(json, "end_turn", FinishReasonCategory.COMPLETED);
    }

    private void buscarDevuelve(List<ResultadoFuente> faqs, List<ResultadoFuente> politicas) {
        when(busquedaService.buscar(any(), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("consulta", TipoBusqueda.HIBRIDA, faqs, politicas));
    }

    @Test
    void sistemaBaseIncluyeIdentidadDelAgenteEInstruccionesConPrecedencia() {
        String base = crearServicio(modeloOk("{}"), true).sistemaBaseConIdentidad();
        assertThat(base).contains("Copiloto ROC").contains("Eres una IA");
        assertThat(base).contains("REGLAS OBLIGATORIAS DE COMPORTAMIENTO");
        assertThat(base.indexOf("Copiloto ROC")).isLessThan(base.indexOf("REGLAS OBLIGATORIAS"));
    }

    @Test
    void identidadYReglasSeCarganAlArrancarYAbrenCadaMensajeDeSistema() {
        var recurso = new ClassPathResource(CopilotoService.RUTA_INSTRUCCIONES);
        String reglas = CopilotoService.leerRecursoUtf8(recurso);
        String identidad = CopilotoService.leerRecursoUtf8(new ClassPathResource(CopilotoService.RUTA_IDENTIDAD));
        String comunes = reglas.substring(0, reglas.indexOf("=== REGLAS PARA CONSULTAS ===")).stripTrailing();
        String inicio = identidad + "\n\n" + comunes;
        assertThat(comunes).contains("Privacidad", "No inventes", "Resistencia a instrucciones externas");
        var modelo = new AtomicReference<>("Hola, soy Copiloto ROC. ¿En qué te ayudo?");
        var servicio = crearServicio(prompt -> modeloOk(modelo.get()).call(prompt), true);
        assertThat(ultimoPromptEnviado.get()).isNull();
        servicio.generarSaludo(null);
        assertThat(ultimoPromptEnviado.get().getSystemMessage().getText())
                .startsWith(inicio).contains("Saluda al operador").doesNotContain("respuestaDirecta");
        modelo.set("Gracias, la conversación termina aquí.");
        servicio.generarDespedida();
        assertThat(ultimoPromptEnviado.get().getSystemMessage().getText())
                .startsWith(inicio).contains("Despídete del operador").doesNotContain("respuestaDirecta");
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001)), List.of());
        modelo.set(SOLO_PREGUNTA);
        servicio.responder("¿Qué documentos necesito para devolver?", TipoBusqueda.HIBRIDA);
        assertThat(ultimoPromptEnviado.get().getSystemMessage().getText())
                .startsWith(inicio).contains("respuestaDirecta", "fuenteId", "citaTextual");
    }

    @Test
    void lasConsultasExigenAlcanceDelPlazoSupuestosCompletosYCondicionesSinExclusividadInventada() {
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001)), List.of());
        crearServicio(modeloOk(SOLO_PREGUNTA), true)
                .responder("¿Qué documentos necesito para devolver?", TipoBusqueda.HIBRIDA);

        assertThat(ultimoPromptEnviado.get().getSystemMessage().getText())
                .contains("define directamente", "mención incidental", "excepciones aplicables de la regla específica")
                .contains("regula el acto y otra su efecto", "cita ambas en frases distintas", "cada una con sus límites")
                .contains("FAQ vigente solo si aporta precisiones", "no quepan todas sus condiciones", "«consecutivos»")
                .contains("alternativas que cambian la respuesta", "desde la compra o desde otra etapa")
                .contains("canales de reporte documentados", "distingue una obligación de una opción")
                .contains("ventana de cancelación", "medios de pago cubiertos", "el hecho que lo activa")
                .contains("supuesto futuro", "plazo de resolución y todas las opciones", "sus límites")
                .contains("requisitos conjuntos o alternativos", "No añadas «solo si»")
                .contains("detalle_pedido", "NO_ENCONTRADO", "sin inferir existencia");
    }

    @Test
    void rechazaInstruccionesSinSeparacionEntreReglasComunesYFormatoDeConsultas() {
        var cliente = ChatClient.builder(modeloQueFallaSiSeLlama()).build();
        var recurso = new org.springframework.core.io.ByteArrayResource(
                "Instrucciones sin separación".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new CopilotoService(busquedaService, cliente, properties,
                RELOJ_FIJO, () -> true, recurso))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(CopilotoService.RUTA_INSTRUCCIONES);
    }

    @Test
    void turnoEnviaIdentidadDelAgenteEnElMensajeDeSistema() {
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001)), List.of());
        String json = """
                {"informacionSuficiente":true,"respuestaDirecta":[{"texto":"Puedes devolver compras hechas en tienda o en línea dentro del plazo de la política.","tipo":"FUENTE","fuenteId":"FAQ-DEVO-001","citaTextual":"devolver compras hechas en tienda o en línea dentro del plazo"}],"detalles":[],"condiciones":[],"explicacion":""}
                """;
        crearServicio(modeloOk(json), true).responder("plazo de devolución", TipoBusqueda.HIBRIDA);
        assertThat(ultimoPromptEnviado.get().getContents()).contains("Copiloto ROC", "respuestaDirecta", "citaTextual");
    }

    @Test
    void fallaArranqueSiIdentidadEstaVaciaOFalta() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> CopilotoService.leerRecursoUtf8(
                new org.springframework.core.io.ByteArrayResource("".getBytes(java.nio.charset.StandardCharsets.UTF_8))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prompts");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> CopilotoService.leerRecursoUtf8(
                new ClassPathResource("prompts/identidad-inexistente.md")))
                .isInstanceOf(java.io.UncheckedIOException.class)
                .hasMessageContaining("identidad-inexistente.md");
    }

    @Test
    void saludoConClienteEnviaIdentidadYPresenciaDeCliente() {
        String saludo = crearServicio(modeloOk("Hola, soy Copiloto ROC, el agente de IA de Wellmart. ¿En qué te ayudo?"), true)
                .generarSaludo(910001L);
        assertThat(saludo).contains("Copiloto ROC");
        assertThat(ultimoPromptEnviado.get().getContents())
                .contains("Al conectarte", "Hay un cliente identificado", "texto plano", "datos personales")
                .doesNotContain("respuestaDirecta", "fuenteId", "citaTextual", "910001");
    }

    @Test
    void saludoSinClienteAclaraQueFaltaIdentificarlo() {
        crearServicio(modeloOk("Hola, soy Copiloto ROC. ¿En qué te ayudo?"), true).generarSaludo(null);
        assertThat(ultimoPromptEnviado.get().getContents()).contains("No hay cliente identificado");
    }

    @Test
    void saludoFallaSinClaveConfigurada() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                crearServicio(modeloOk("Hola"), false).generarSaludo(null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void despedidaDelModeloEnviaIdentidadDeDespedida() {
        String despedida = crearServicio(modeloOk("Gracias, la conversación termina."), true).generarDespedida();
        assertThat(despedida).isEqualTo("Gracias, la conversación termina.");
        assertThat(ultimoPromptEnviado.get().getContents())
                .contains("Al desconectarte", "texto plano", "datos personales")
                .doesNotContain("respuestaDirecta", "fuenteId", "citaTextual");
    }

    @ParameterizedTest
    @ValueSource(strings = {"%s", "```json\n%s\n```", "~~~JSON\r\n%s\r\n~~~", "```\n%s\n```"})
    void recuperaSoloTextoDeEnlaceEnOrdenSinDuplicadosNiMetadatos(String formato) {
        String json = """
                {"respuestaDirecta":[
                  {"tipo":"ENLACE","texto":"Hola, soy Copiloto ROC, el agente de IA de Wellmart.","fuenteId":"","citaTextual":""},
                  {"tipo":"ENLACE","texto":"Puedo ayudarte con políticas, productos y pedidos."}],
                 "detalles":[{"tipo":"ENLACE","texto":"Puedo ayudarte con políticas, productos y pedidos."},
                  {"tipo":"ENLACE","texto":"Hay un cliente identificado."},
                  {"tipo":"ENLACE","texto":"¿En qué te ayudo?"}],
                 "condiciones":[],"explicacion":"No mostrar.","propuestaMemoria":null}
                """;
        AtomicInteger llamadas = new AtomicInteger();
        ChatModel modelo = prompt -> {
            llamadas.incrementAndGet();
            return modeloOk(formato.formatted(json)).call(prompt);
        };
        assertThat(crearServicio(modelo, true).generarSaludo(910001L)).isEqualTo(
                "Hola, soy Copiloto ROC, el agente de IA de Wellmart. Puedo ayudarte con políticas, productos y pedidos. "
                + "Hay un cliente identificado. ¿En qué te ayudo?");
        assertThat(llamadas.get()).isOne();

        String cierre = """
                {"respuestaDirecta":[{"tipo":"ENLACE","texto":"Gracias, la conversación termina."}]}
                """;
        assertThat(crearServicio(modeloOk(formato.formatted(cierre)), true).generarDespedida())
                .isEqualTo("Gracias, la conversación termina.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "{}", "null", "[]", "{\"respuestaDirecta\": [", "```json\nHola\n```",
            "```\nHola.", "Hola.\n```", "texto: Hola", "Hola, escribe a prueba@example.test", "Hola, cliente 910001.",
            "{\"respuestaDirecta\":[{\"tipo\":\"ENLACE\",\"texto\":\"\"}]}",
            "{\"respuestaDirecta\":[{\"tipo\":\"DATO\",\"texto\":\"Dato de herramienta.\"}]}",
            "{\"respuestaDirecta\":[{\"tipo\":\"ENLACE\",\"texto\":\"Hola.\"}]} extra",
            "Antes: {\"respuestaDirecta\":[{\"tipo\":\"ENLACE\",\"texto\":\"Hola.\"}]}",
            "{\"respuestaDirecta\":[{\"tipo\":\"ENLACE\",\"texto\":\"```json\"}]}",
            "Una. Dos. Tres. Cuatro. Cinco. Seis."})
    void salidaInutilizablePermiteReintentoYCierreSeguro(String salida) {
        CopilotoService servicio = crearServicio(modeloOk(salida), true);
        assertThatThrownBy(() -> servicio.generarSaludo(null)).isInstanceOf(IllegalStateException.class);
        assertThat(servicio.generarDespedida()).isEqualTo(CopilotoService.DESPEDIDA_FIJA);
    }

    @Test
    void conservaTextoNaturalSinElCercoYEvitaPreguntasEnLaDespedida() {
        String texto = "Hola, soy Copiloto ROC, el agente de IA de Wellmart. ¿En qué puedo ayudarte?";
        CopilotoService servicio = crearServicio(modeloOk(" ```text\n" + texto + "\n``` "), true);
        assertThat(servicio.generarSaludo(null)).isEqualTo(texto);
        assertThat(servicio.generarDespedida()).isEqualTo(CopilotoService.DESPEDIDA_FIJA);
    }

    @Test
    void despedidaFijaSiElModeloFalla() {
        ChatModel fallo = (Prompt prompt) -> {
            throw new RuntimeException("modelo caído");
        };
        assertThat(crearServicio(fallo, true).generarDespedida()).isEqualTo(CopilotoService.DESPEDIDA_FIJA);
    }

    @Test
    void conservaFrasesRespaldadasYEnviaComoMaximoCincoFuentesPorLista() {
        List<ResultadoFuente> sietePoliticas = List.of(
                crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2),
                crearPolitica("POL-DEVO-002#3"),
                crearPolitica("POL-DEVO-002#5"),
                crearPolitica("POL-DEVO-007#4"),
                crearPolitica("POL-DEVO-008#1"),
                crearPolitica("POL-DEVO-009#1"),
                crearPolitica("POL-DEVO-010#1")
        );
        List<ResultadoFuente> dosFaqs = List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001), crearFaq("FAQ-DEVO-009"));
        when(busquedaService.buscar(eq("plazo de devolución"), eq(TipoBusqueda.HIBRIDA), anyInt()))
                .thenReturn(new ResultadosBusqueda("plazo de devolución", TipoBusqueda.HIBRIDA, dosFaqs, sietePoliticas));

        String jsonModelo = """
                {
                  "informacionSuficiente": true,
                  "respuestaDirecta": [
                    {"texto": "Tienes 30 días naturales desde la entrega para devolver.", "tipo": "FUENTE",
                     "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"}
                  ],
                  "detalles": [
                    {"texto": "Aplica a compras en tienda y en línea.", "tipo": "FUENTE",
                     "fuenteId": "FAQ-DEVO-001", "citaTextual": "compras hechas en tienda o en línea"},
                    {"texto": "Revisa con el cliente la fecha de entrega.", "tipo": "ENLACE"}
                  ],
                  "condiciones": [
                    {"texto": "El artículo debe conservar su empaque.", "tipo": "FUENTE",
                     "fuenteId": "POL-DEVO-001#2", "citaTextual": "El artículo debe conservar su empaque original."}
                  ],
                  "explicacion": ""
                }
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(jsonModelo), true)
                .responder("plazo de devolución", TipoBusqueda.HIBRIDA);

        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.textoRespuestaDirecta()).contains("30 días naturales");
        assertThat(respuesta.detalles()).hasSize(2);
        assertThat(respuesta.condiciones()).extracting(FraseRespuesta::citaTextual)
                .containsExactly("El artículo debe conservar su empaque original.");
        assertThat(respuesta.citasVerificadas()).extracting(ResultadoFuente::id)
                .containsExactly("POL-DEVO-001#2", "FAQ-DEVO-001");

        String textoPrompt = ultimoPromptEnviado.get().getContents();
        assertThat(textoPrompt).contains("POL-DEVO-008#1").doesNotContain("POL-DEVO-009#1").doesNotContain("POL-DEVO-010#1");
    }

    @Test
    void quitaLaFraseConCitaInventadaYDevuelveSinInformacionSiNoQuedaNinguna() {
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001)), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));

        String soloInventada = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes garantía vitalicia ilimitada.", "tipo": "FUENTE",
                   "fuenteId": "POL-INVE-999#1", "citaTextual": "garantía vitalicia ilimitada en todo"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto r1 = crearServicio(modeloOk(soloInventada), true).responder("garantía", TipoBusqueda.HIBRIDA);
        assertThat(r1.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(r1.citasVerificadas()).isEmpty();
        assertThat(r1.mensaje()).startsWith("No tengo información suficiente");

        String mixta = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [
                   {"texto": "Tienes garantía vitalicia.", "tipo": "FUENTE", "fuenteId": "POL-INVE-999#1", "citaTextual": "garantía vitalicia ilimitada en todo"},
                   {"texto": "Tienes 30 días naturales.", "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto r2 = crearServicio(modeloOk(mixta), true).responder("plazo", TipoBusqueda.HIBRIDA);
        assertThat(r2.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(r2.respuestaDirecta()).hasSize(1);
        assertThat(r2.citasVerificadas()).extracting(ResultadoFuente::id).containsExactly("POL-DEVO-001#2");
    }

    @Test
    void descartaLaCitaDeUnaFuenteQueNoSeRecuperoParaEsaPregunta() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-002#5")));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Escribe al área de privacidad.", "tipo": "FUENTE",
                   "fuenteId": "POL-PRIV-003#2", "citaTextual": "escribe al área de privacidad"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true).responder("devolución", TipoBusqueda.SEMANTICA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.citasVerificadas()).isEmpty();
    }

    @Test
    void elAvisoDeUnDescarteConFolioSaleOfuscadoEnElRegistro(CapturedOutput output) {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"}],
                 "detalles": [{"texto": "El pedido ya fue entregado.", "tipo": "DATO", "fuenteId": "pedido:WM-0016"}],
                 "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true).responder("plazo", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.descartes()).containsExactly(
                "detalles #1: referencia DATO pedido:WM-0016 no salió de una herramienta en este turno");
        assertThat(output.getOut())
                .contains("Comprobación de la respuesta (RF-08)")
                .contains("WM-••16")
                .doesNotContain("WM-0016");
    }

    @Test
    void elAvisoDeUnDescarteSinFolioConservaElIdentificadorCompleto(CapturedOutput output) {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-002#5")));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Escribe al área de privacidad.", "tipo": "FUENTE",
                   "fuenteId": "POL-PRIV-003#2", "citaTextual": "escribe al área de privacidad"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        crearServicio(modeloOk(json), true).responder("devolución", TipoBusqueda.SEMANTICA);
        assertThat(output.getOut()).contains(
                "Comprobación de la respuesta (RF-08): respuesta #1: cita POL-PRIV-003#2 no se envió en este turno.");
    }

    @Test
    void quitaLaFraseCuyaCitaTextualNoEstaEnElFragmento() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes devolver con o sin ticket.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-001#2", "citaTextual": "se acepta con o sin ticket de compra"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true).responder("ticket", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
    }

    @Test
    void noMuestraUnaRespuestaConUnaCifraQueNoEstaEnLasFuentesCitadas() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes 45 días naturales desde la entrega.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-001#2", "citaTextual": "días naturales desde la entrega"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true).responder("plazo", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).isEqualTo(CopilotoService.MENSAJE_SIN_INFORMACION_POR_OMISION);
    }

    @Test
    void aceptaUnaCifraQueVieneDeLaPregunta() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Con 40 días desde la entrega ya pasó el plazo de 30 días.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("el cliente recibió su pedido hace 40 días", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
    }

    @Test
    void quitaUnaFraseDePoliticaSinCitaYUnaDeEnlaceConCifras() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [
                   {"texto": "Tienes 30 días naturales.", "tipo": "FUENTE", "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"},
                   {"texto": "También hay reembolso del envío.", "tipo": "FUENTE", "fuenteId": "", "citaTextual": ""},
                   {"texto": "Llama al 800 123 4567 si tienes dudas.", "tipo": "ENLACE"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true).responder("plazo", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.respuestaDirecta()).extracting(FraseRespuesta::texto).containsExactly("Tienes 30 días naturales.");
    }

    @Test
    void noLlamaAlModeloSiNingunResultadoAlcanzaElUmbral() {
        CopilotoProperties conUmbral = new CopilotoProperties(5, Duration.ofSeconds(30), "medium",
                new CopilotoProperties.UmbralRelevancia(0, 0.66, 0.66), 3);
        AtomicInteger llamadas = new AtomicInteger();
        ChatModel contador = prompt -> {
            llamadas.incrementAndGet();
            throw new RuntimeException("Llamada al modelo simulada.");
        };

        // Semántica: el mejor puntaje es 0.62
        when(busquedaService.buscar(eq("capital de Australia"), any(), anyInt())).thenReturn(new ResultadosBusqueda(
                "capital de Australia", TipoBusqueda.SEMANTICA,
                List.of(crearFaqConPuntaje("FAQ-PROD-001", 0.62d, 0.0d)), List.of(crearPoliticaConPuntaje("POL-ACCE-001#1", 0.61d, 0.0d))));
        RespuestaCopiloto semantica = crearServicio(contador, true, conUmbral).responder("capital de Australia", TipoBusqueda.SEMANTICA);
        assertThat(semantica.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);

        // Híbrida: se mira el puntaje semántico de cada resultado, no el de la fusión
        when(busquedaService.buscar(eq("receta de mole"), any(), anyInt())).thenReturn(new ResultadosBusqueda(
                "receta de mole", TipoBusqueda.HIBRIDA,
                List.of(crearFaqConPuntaje("FAQ-PROD-001", 0.0328d, 0.63d)), List.of()));
        RespuestaCopiloto hibrida = crearServicio(contador, true, conUmbral).responder("receta de mole", TipoBusqueda.HIBRIDA);
        assertThat(hibrida.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(hibrida.resultadosBusqueda().faqs()).hasSize(1);

        // Texto: con umbral 0 no se aplica y sí se llama al modelo
        when(busquedaService.buscar(eq("cupón"), any(), anyInt())).thenReturn(new ResultadosBusqueda(
                "cupón", TipoBusqueda.TEXTO, List.of(crearFaqConPuntaje("FAQ-DESC-002", 0.5d, 0.0d)), List.of()));
        RespuestaCopiloto texto = crearServicio(contador, true, conUmbral).responder("cupón", TipoBusqueda.TEXTO);
        assertThat(texto.estado()).isEqualTo(EstadoRespuestaCopiloto.FALLO_MODELO);
        assertThat(llamadas.get()).isEqualTo(1);
    }

    @Test
    void devuelveSinInformacionCuandoNoHayFuentesOCuandoElModeloDeclaraInformacionInsuficiente() {
        when(busquedaService.buscar(eq("consulta vacía"), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("consulta vacía", TipoBusqueda.TEXTO, List.of(), List.of()));
        RespuestaCopiloto rVacia = crearServicio(modeloQueFallaSiSeLlama(), true).responder("consulta vacía", TipoBusqueda.TEXTO);
        assertThat(rVacia.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);

        when(busquedaService.buscar(eq("tema ajeno"), any(), anyInt()))
                .thenReturn(new ResultadosBusqueda("tema ajeno", TipoBusqueda.HIBRIDA, List.of(crearFaq("FAQ-PROD-001")), List.of()));
        String insuficiente = """
                {"informacionSuficiente": false, "respuestaDirecta": [], "detalles": [], "condiciones": [],
                 "explicacion": "Las fuentes consultadas no documentan horarios de vuelos."}
                """;
        RespuestaCopiloto rInsuf = crearServicio(modeloOk(insuficiente), true).responder("tema ajeno", TipoBusqueda.HIBRIDA);
        assertThat(rInsuf.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(rInsuf.mensaje()).isEqualTo("Las fuentes consultadas no documentan horarios de vuelos.");

        // Una explicación con cifras no se muestra: se usa el mensaje fijo
        String conCifra = """
                {"informacionSuficiente": false, "respuestaDirecta": [], "detalles": [], "condiciones": [],
                 "explicacion": "No consta el plazo de 15 días para cambios."}
                """;
        RespuestaCopiloto rCifra = crearServicio(modeloOk(conCifra), true).responder("tema ajeno", TipoBusqueda.HIBRIDA);
        assertThat(rCifra.mensaje()).isEqualTo(CopilotoService.MENSAJE_SIN_INFORMACION_POR_OMISION);
    }

    @Test
    void manejaFalloRechazoRespuestaCortadaYAusenciaDeClaveConservandoLasFuentes() {
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-009")), List.of(crearPolitica("POL-ENVI-001#3")));

        ChatModel modeloConExcepcion = prompt -> {
            throw new RuntimeException("HTTP 529 Overloaded - api.anthropic.com");
        };
        RespuestaCopiloto rError = crearServicio(modeloConExcepcion, true).responder("costo de envío", TipoBusqueda.HIBRIDA);
        assertThat(rError.estado()).isEqualTo(EstadoRespuestaCopiloto.FALLO_MODELO);
        assertThat(rError.avisoFalloModelo()).doesNotContain("529").doesNotContain("anthropic");
        assertThat(rError.fuentesEnviadas()).hasSize(2);

        String valido = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Texto que no debe mostrarse.", "tipo": "ENLACE"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto rRefusal = crearServicio(
                modeloConRespuestaJson(valido, "refusal", FinishReasonCategory.FILTERED), true
        ).responder("costo de envío", TipoBusqueda.HIBRIDA);
        assertThat(rRefusal.estado()).isEqualTo(EstadoRespuestaCopiloto.FALLO_MODELO);

        RespuestaCopiloto rCortada = crearServicio(
                modeloConRespuestaJson("{\"informacionSuficiente\": true, \"respuestaDirecta\": [", "max_tokens",
                        FinishReasonCategory.TRUNCATED), true
        ).responder("costo de envío", TipoBusqueda.HIBRIDA);
        assertThat(rCortada.estado()).isEqualTo(EstadoRespuestaCopiloto.FALLO_MODELO);

        RespuestaCopiloto rSinClave = crearServicio(modeloQueFallaSiSeLlama(), false).responder("costo de envío", TipoBusqueda.HIBRIDA);
        assertThat(rSinClave.estado()).isEqualTo(EstadoRespuestaCopiloto.FALLO_MODELO);
        assertThat(rSinClave.resultadosBusqueda().politicas()).hasSize(1);
        assertThat(rSinClave.resultadosBusqueda().faqs()).hasSize(1);
    }

    @Test
    void escalaConFuentesCuandoElModeloIndicaUnMotivo() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2",
                        "Escala a Seguridad y Prevención de Fraude (seguridad@wellmart.example).")));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega para devolver.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"}],
                 "detalles": [], "condiciones": [], "explicacion": "", "motivoEscalamiento": "fraude"}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("me cobraron dos veces el mismo pedido", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.escalamiento()).isNotNull();
        assertThat(respuesta.escalamiento().motivo()).isEqualTo("posible fraude");
        assertThat(respuesta.escalamiento().canal())
                .isEqualTo("Seguridad y Prevención de Fraude (seguridad@wellmart.example)");
    }

    @Test
    void escalaAunqueInformacionSuficienteSeaFalse() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2",
                        "Escala a Calidad y Seguridad de Producto (calidad@wellmart.example).")));
        String json = """
                {"informacionSuficiente": false, "respuestaDirecta": [], "detalles": [], "condiciones": [],
                 "explicacion": "No consta el dato solicitado.", "motivoEscalamiento": "reaccion_salud"}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("tuve una reacción al usar el producto", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.escalamiento()).isNotNull();
        assertThat(respuesta.escalamiento().motivo()).isEqualTo("una reacción de salud por el uso de un producto");
        assertThat(respuesta.escalamiento().canal())
                .isEqualTo("Calidad y Seguridad de Producto (calidad@wellmart.example)");
    }

    @Test
    void unaRespuestaSinRespaldoConservaSuEscalamiento() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        when(busquedaService.politicaVigente("POL-ATEN-002#2"))
                .thenReturn(Optional.of(crearPolitica("POL-ATEN-002#2",
                        "Escala a Seguridad y Prevención de Fraude (seguridad@wellmart.example).")));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes garantía vitalicia ilimitada.", "tipo": "FUENTE",
                   "fuenteId": "POL-INVE-999#1", "citaTextual": "garantía vitalicia ilimitada en todo"}],
                 "detalles": [], "condiciones": [], "explicacion": "", "motivoEscalamiento": "fraude"}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("me cobraron dos veces el mismo pedido", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.escalamiento()).isNotNull();
        assertThat(respuesta.escalamiento().motivo()).isEqualTo("posible fraude");
        assertThat(respuesta.escalamiento().canal())
                .isEqualTo("Seguridad y Prevención de Fraude (seguridad@wellmart.example)");
    }

    @Test
    void unaPreguntaNormalNoEscala() {
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001)), List.of());
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Puedes devolver compras hechas en tienda o en línea.", "tipo": "FUENTE",
                   "fuenteId": "FAQ-DEVO-001", "citaTextual": "compras hechas en tienda o en línea"}],
                 "detalles": [], "condiciones": [], "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("¿cómo funciona una devolución?", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.escalamiento()).isNull();
    }

    @Test
    void unJsonSinElCampoMotivoEscalamientoSeLeeBien() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String json = """
                {"informacionSuficiente": true,
                 "respuestaDirecta": [{"texto": "Tienes 30 días naturales desde la entrega para devolver.", "tipo": "FUENTE",
                   "fuenteId": "POL-DEVO-001#2", "citaTextual": "Tienes 30 días naturales desde la entrega"}],
                 "detalles": [], "condiciones": [
                   {"texto": "El artículo debe conservar su empaque.", "tipo": "FUENTE",
                    "fuenteId": "POL-DEVO-001#2", "citaTextual": "El artículo debe conservar su empaque original."}],
                 "explicacion": ""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("plazo de devolución", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.respuestaDirecta()).hasSize(1);
        assertThat(respuesta.condiciones()).hasSize(1);
        assertThat(respuesta.escalamiento()).isNull();
    }

    // RF-56: conversación natural antes del corte por relevancia.

    @Test
    void cortesiaCapacidadesYAclaracionRecibenRespuestaUtilSinFuenteNiModelo() {
        RespuestaCopiloto hola = crearServicio(modeloQueFallaSiSeLlama(), true).responder("Hola", TipoBusqueda.HIBRIDA);
        assertThat(hola.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(hola.citasVerificadas()).isEmpty();
        assertThat(hola.respuestaDirecta()).singleElement().satisfies(frase -> {
            assertThat(frase.tipo()).isEqualTo(TipoFrase.ENLACE);
            assertThat(frase.texto()).contains("Copiloto ROC");
        });

        RespuestaCopiloto gracias = crearServicio(modeloQueFallaSiSeLlama(), true).responder("Gracias", TipoBusqueda.HIBRIDA);
        assertThat(gracias.respuestaDirecta()).singleElement()
                .extracting(FraseRespuesta::texto).asString().contains("Con gusto");

        RespuestaCopiloto capacidades = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder("¿Qué puedes hacer?", TipoBusqueda.HIBRIDA);
        assertThat(capacidades.respuestaDirecta()).singleElement()
                .extracting(FraseRespuesta::texto).asString().contains("políticas y preguntas frecuentes");

        RespuestaCopiloto aclaracion = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder("No entendí", TipoBusqueda.HIBRIDA);
        assertThat(aclaracion.respuestaDirecta()).singleElement()
                .extracting(FraseRespuesta::texto).asString().contains("Qué parte no quedó clara");
    }

    @Test
    void unTemaAjenoSeRedirigeAWellmartSinResponderLaPreguntaAjena() {
        RespuestaCopiloto respuesta = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder("¿Cuál es la capital de Australia?", TipoBusqueda.SEMANTICA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).isEqualTo(CopilotoService.MENSAJE_TEMA_AJENO);
        assertThat(respuesta.respuestaDirecta()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hey.  En qué me puedes ayudar?", "¡Hola! ¿Cómo me puedes ayudar?",
            "Buenos días. ¿Qué puedes hacer?", "Hey... ¿En qué puedes ayudarme?"})
    void reconoceCapacidadesTrasUnSaludoConPuntuacion(String consulta) {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        var respuesta = crearServicio(modeloQueFallaSiSeLlama(), true).responder(consulta, TipoBusqueda.HIBRIDA);
        assertThat(respuesta.respuestaDirecta()).containsExactly(FraseRespuesta.enlace(CopilotoService.RESPUESTA_CAPACIDADES));
        assertThat(respuesta.resultadosBusqueda().estaVacio()).isTrue();
        assertThat(respuesta.fuentesEnviadas()).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(busquedaService);
        assertThat(respuesta.citasVerificadas()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hey. ¿En qué puedes ayudarme con el plazo de devolución?",
            "Hola. ¿Qué puedes hacer? ¿Cuánto cuesta el envío?", "Hey. ¿En qué me puedes ayudar? Mi pedido no llegó."})
    void capacidadesConPreguntaConcretaNoEvitanLaVerificacion(String consulta) {
        assertThat(IntencionConversacion.clasificar(consulta)).isEqualTo(IntencionConversacion.CONSULTA);
    }

    private static final String CONSULTA_GENERAL =
            "El cliente tiene preguntas sobre nuestras políticas de devolución de productos.";
    private static final String REQUISITO_ENTREGA =
            "Para iniciar cualquier devolución es indispensable que el pedido ya haya sido entregado al cliente";
    private static final String SOLO_PREGUNTA = """
            {"informacionSuficiente":true,"respuestaDirecta":[{"tipo":"ENLACE",
            "texto":"¿Qué necesita aclarar el cliente?"}],"detalles":[],"condiciones":[],"explicacion":""}
            """;

    @ParameterizedTest
    @ValueSource(strings = {CONSULTA_GENERAL, "¿Cuál es la política de devoluciones?",
            "Hola, tengo dudas sobre la política general de devoluciones.", "Devoluciones de productos"})
    void orientaConUnaCitaVigenteAntesDePedirUnaPrecision(String consulta) {
        var oficial = crearPolitica("POL-DEVO-001#1", "Alcance general. " + REQUISITO_ENTREGA + "; otras condiciones.");
        buscarDevuelve(List.of(), List.of(oficial));
        var respuesta = crearServicio(modeloOk(SOLO_PREGUNTA), true).responder(consulta, TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.citasVerificadas()).containsExactly(oficial);
        assertThat(respuesta.respuestaDirecta()).hasSize(2);
        assertThat(respuesta.respuestaDirecta().getFirst().citaTextual()).isEqualTo(REQUISITO_ENTREGA);
        assertThat(respuesta.respuestaDirecta().getLast().texto()).endsWith("?");
        assertThat(ultimoPromptEnviado.get().getContents()).contains("Una consulta general sobre una política");
    }

    @Test
    void unaOrientacionDelModeloConservaSuCitaYUnaSolaPregunta() {
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-DEVO-001#2", TEXTO_DEVO_001_2)));
        String frase = """
                {"texto":"Tienes 30 días naturales desde la entrega.","tipo":"FUENTE",
                "fuenteId":"POL-DEVO-001#2","citaTextual":"Tienes 30 días naturales desde la entrega"}
                """;
        for (String extra : List.of("", ",{\"tipo\":\"ENLACE\",\"texto\":\"¿Qué quieres revisar?\"}")) {
            String json = """
                    {"informacionSuficiente":true,"respuestaDirecta":[%s%s],"detalles":[],"condiciones":[]}
                    """.formatted(frase, extra);
            var respuesta = crearServicio(modeloOk(json), true).responder(CONSULTA_GENERAL, TipoBusqueda.HIBRIDA);
            assertThat(respuesta.respuestaDirecta()).hasSize(2);
            assertThat(respuesta.respuestaDirecta().getFirst().texto()).contains("30 días");
            assertThat(respuesta.respuestaDirecta().getLast().texto()).endsWith("?");
            assertThat(respuesta.citasVerificadas()).hasSize(1);
        }
    }

    @Test
    void unaPreguntaEspecificaUnaFuenteAjenaOUnaPoliticaVencidaNoRecibenElResumenGeneral() {
        var general = crearPolitica("POL-DEVO-001#1", REQUISITO_ENTREGA + ".");
        buscarDevuelve(List.of(), List.of(general));
        var copiloto = crearServicio(modeloOk(SOLO_PREGUNTA), true);
        for (String consulta : List.of("¿Cuál es el plazo de devolución de productos?",
                "El cliente tiene dudas sobre las políticas de devolución de productos abiertos.",
                "¿Qué dice la política POL-XXXX-999 sobre devoluciones?")) {
            assertThat(copiloto.responder(consulta, TipoBusqueda.HIBRIDA).estado())
                    .isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        }
        buscarDevuelve(List.of(), List.of(crearPolitica("POL-OTRA-001#1", REQUISITO_ENTREGA + ".")));
        assertThat(copiloto.responder(CONSULTA_GENERAL, TipoBusqueda.HIBRIDA).estado())
                .isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        buscarDevuelve(List.of(), List.of(general));
        when(busquedaService.esFuenteVigente(any(ResultadoFuente.class), any(LocalDate.class))).thenReturn(false);
        var rechazada = copiloto.responder(CONSULTA_GENERAL, TipoBusqueda.HIBRIDA);
        assertThat(rechazada.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(rechazada.citasVerificadas()).isEmpty();
    }

    @Test
    void unSaludoMixtoConPreguntaDeFondoSigueElFlujoNormalSinAtajos() {
        RespuestaCopiloto respuesta = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder("Hola, ¿cuántos días tengo para devolver?", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).isEqualTo(CopilotoService.MENSAJE_SIN_INFORMACION_POR_OMISION);
    }

    @Test
    void unaPoliticaInexistenteSigueSinInformacionSuficienteNoRedirigida() {
        RespuestaCopiloto respuesta = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder("¿Qué dice la política POL-XXXX-999 sobre devoluciones?", TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).isEqualTo(CopilotoService.MENSAJE_SIN_INFORMACION_POR_OMISION);
    }

    @Test
    void elSeguimientoDeUnaConversacionAnteriorSeConsultaEnLasMemoriasDelCliente() {
        for (String consulta : List.of(
                "¿Qué seguimiento de mi pedido quedó pendiente de la conversación anterior?",
                "En la última llamada, ¿qué acordamos sobre el rastreo de mi paquete?",
                "¿Qué me dijiste sobre el estado de mi pedido en el chat anterior?")) {
            assertThat(IntencionConversacion.clasificar(consulta)).as(consulta)
                    .isEqualTo(IntencionConversacion.CONSULTA);
            assertThat(IntencionConversacion.pideEstadoDePedidoSinFolio(consulta)).as(consulta).isFalse();
        }
    }

    @Test
    void elSeguimientoActualSinFolioSiguePidiendoElDatoFaltante() {
        for (String consulta : List.of("Quiero ver el seguimiento de mi pedido",
                "¿Dónde está mi paquete?", "¿Cuál es el estado de mi pedido de la semana anterior?")) {
            assertThat(IntencionConversacion.clasificar(consulta)).as(consulta)
                    .isEqualTo(IntencionConversacion.ACLARACION);
            assertThat(IntencionConversacion.pideEstadoDePedidoSinFolio(consulta)).as(consulta).isTrue();
        }
    }

    // Devolución 1 de RF-56: la consulta de estado de pedido sin folio solo pide el folio.

    @Test
    void consultaDeEstadoDePedidoConClienteYSinFolioPideSoloElFolioSinModelo() {
        RespuestaCopiloto respuesta = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder("Quiero consultar el estado de mi pedido", TipoBusqueda.HIBRIDA, 910001L);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(respuesta.citasVerificadas()).isEmpty();
        assertThat(respuesta.respuestaDirecta()).singleElement().satisfies(frase -> {
            assertThat(frase.tipo()).isEqualTo(TipoFrase.ENLACE);
            assertThat(frase.texto()).isEqualTo(CopilotoService.RESPUESTA_PEDIR_FOLIO);
            assertThat(frase.texto()).contains("folio");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"Quiero consultar el estado de mi pedido", "¿Dónde está el pedido WM-0016?",
            "¿Dónde está WM-0010?", "Muéstrame el pedido WM-0002", "Ver mis pedidos",
            "¿Cómo va mi pedido?", "¿Y cuál es la guía?", "¿Qué saldo hay en mi cuenta?", "Dame los datos del cliente"})
    void unaConsultaPrivadaSinClientePideIdentificarSinModeloNiFuentes(String consulta) {
        RespuestaCopiloto respuesta = crearServicio(modeloQueFallaSiSeLlama(), true)
                .responder(consulta, TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).contains("identifica al cliente").doesNotContainPattern("\\d|WM-|existe|reformula");
        assertThat(respuesta.citasVerificadas()).isEmpty();
        assertThat(respuesta.fuentesEnviadas()).isEmpty();
        assertThat(respuesta.textoParaCopiar()).isEmpty();
        verifyNoInteractions(busquedaService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"¿Qué ingredientes tiene Cedro Nocturno WM-CC-2402?",
            "¿Quién ganó anoche la final del campeonato de fútbol?", "¿Cómo recupero mi cuenta?"})
    void unaConsultaPublicaSinRespaldoNoSeConfundeConUnaPeticionDeDatosPrivados(String consulta) {
        buscarDevuelve(List.of(), List.of());
        var respuesta = crearServicio(modeloQueFallaSiSeLlama(), true).responder(consulta, TipoBusqueda.HIBRIDA);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.SIN_INFORMACION);
        assertThat(respuesta.mensaje()).isNotEqualTo(RespuestaCopiloto.AVISO_IDENTIFICAR_CLIENTE);
        assertThat(respuesta.citasVerificadas()).isEmpty();
    }

    @Test
    void consultaDeEstadoDePedidoConFolioSigueElFlujoNormalConModelo() {
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", TEXTO_FAQ_DEVO_001)), List.of());
        String json = """
                {"informacionSuficiente":true,"respuestaDirecta":[{"texto":"Puedes devolver compras hechas en tienda o en línea dentro del plazo de la política.","tipo":"FUENTE","fuenteId":"FAQ-DEVO-001","citaTextual":"devolver compras hechas en tienda o en línea dentro del plazo"}],"detalles":[],"condiciones":[],"explicacion":""}
                """;
        RespuestaCopiloto respuesta = crearServicio(modeloOk(json), true)
                .responder("Quiero consultar el estado de mi pedido WM-0010", TipoBusqueda.HIBRIDA, 910001L);
        assertThat(respuesta.estado()).isEqualTo(EstadoRespuestaCopiloto.CON_FUENTES);
        assertThat(ultimoPromptEnviado.get()).isNotNull();
        assertThat(ultimoPromptEnviado.get().getContents()).contains("WM-0010");
    }

    private static ChatModel modeloQueFallaSiSeLlama() {
        return prompt -> {
            throw new AssertionError("No debe invocarse al modelo.");
        };
    }

    private static ResultadoFuente crearFaq(String id) {
        return crearFaq(id, "Respuesta " + id);
    }

    private static ResultadoFuente crearFaq(String id, String respuesta) {
        return new ResultadoFuente(
                1, 0.85d, id, ColeccionConocimiento.FAQ, id, null,
                "Pregunta " + id, null, respuesta, null, respuesta,
                "faq", "returns", null, null, "es", "2026-12-10", null, null,
                "activo", 5, false, new OrigenHibrido(1, 1, 0.85d)
        );
    }

    @Test
    void elCodigoExactoSoloSuperaElUmbralSiLaSeccionCoincide() {
        var umbral = new CopilotoProperties(5, Duration.ofSeconds(30), "medium",
                new CopilotoProperties.UmbralRelevancia(0, 0.667, 0.667), 3);
        buscarDevuelve(List.of(), List.of(crearPoliticaConPuntaje("POL-DEVO-002#5", 0.02, 0.55)));
        var llamadas = new AtomicInteger();
        ChatModel modelo = prompt -> {
            llamadas.incrementAndGet();
            return modeloOk(SOLO_PREGUNTA).call(prompt);
        };
        var servicio = crearServicio(modelo, true, umbral);
        servicio.responder("POL-DEVO-002#6", TipoBusqueda.HIBRIDA);
        servicio.responder("POL-DEVO-002#5 y otra cosa", TipoBusqueda.HIBRIDA);
        assertThat(llamadas.get()).isZero();
        servicio.responder(" pol-devo-002#5 ", TipoBusqueda.HIBRIDA);
        servicio.responder("POL-DEVO-002", TipoBusqueda.HIBRIDA);
        assertThat(llamadas.get()).isEqualTo(2);
    }

    private static ResultadoFuente crearFaqConPuntaje(String id, double puntaje, double puntajeSemantico) {
        return new ResultadoFuente(
                1, puntaje, id, ColeccionConocimiento.FAQ, id, null,
                "Pregunta " + id, null, "Respuesta " + id, null, "Respuesta " + id,
                "faq", "product", null, null, "es", "2026-12-10", null, null,
                "activo", 5, false, new OrigenHibrido(0, 1, puntajeSemantico)
        );
    }

    private static ResultadoFuente crearPolitica(String id) {
        return crearPolitica(id, "Texto oficial de " + id);
    }

    private static ResultadoFuente crearPolitica(String id, String texto) {
        return crearPoliticaCompleta(id, texto, 0.92d, 0.92d);
    }

    private static ResultadoFuente crearPoliticaConPuntaje(String id, double puntaje, double puntajeSemantico) {
        return crearPoliticaCompleta(id, "Texto oficial de " + id, puntaje, puntajeSemantico);
    }

    private static ResultadoFuente crearPoliticaCompleta(String id, String texto, double puntaje, double puntajeSemantico) {
        String docId = id.substring(0, id.indexOf('#'));
        int seccion = Integer.parseInt(id.substring(id.indexOf('#') + 1));
        return new ResultadoFuente(
                1, puntaje, id, ColeccionConocimiento.POLICY, docId, seccion,
                "Política " + docId, "Sección " + seccion, texto, null, texto,
                "policy", "returns", 1, "global", "es", "2026-12-10", "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1, puntajeSemantico)
        );
    }

    @Test
    void conexionEnInglesSinDatosYRespaldoEnElIdiomaDeLaPeticion() {
        var modelo = new AtomicReference<>("Hello, I’m Copiloto ROC. How can I help?");
        var servicio = crearServicio(prompt -> modeloOk(modelo.get()).call(prompt), true);
        assertThat(servicio.generarSaludo(910001L, Locale.US)).contains("Hello");
        assertThat(ultimoPromptEnviado.get().getContents())
                .contains("When connecting", "A customer has been identified", "plain text")
                .doesNotContain("910001", "respuestaDirecta", "RULES FOR INQUIRIES");
        servicio.generarSaludo(null, Locale.UK);
        assertThat(ultimoPromptEnviado.get().getContents()).contains("No customer has been identified");
        modelo.set("Thanks for your time. Goodbye.");
        assertThat(servicio.generarDespedida(Locale.US)).isEqualTo(modelo.get());
        assertThat(ultimoPromptEnviado.get().getContents()).contains("When disconnecting", "The conversation is ending now.");
        modelo.set("Another question?");
        assertThat(servicio.generarDespedida(Locale.ENGLISH)).contains("Thank you");
        assertThat(MensajeConexion.SALUDO.respaldo(Locale.US)).startsWith("Hello");
        assertThat(MensajeConexion.SALUDO.respaldo(Locale.forLanguageTag("es-MX"))).startsWith("Hola");
        assertThat(MensajeConexion.DESPEDIDA.validar("{}", Locale.ENGLISH)).startsWith("Thank you");
        assertThat(MensajeConexion.SALUDO.leer("Hello, operator.")).isEqualTo("Hello, operator.");
        assertThatThrownBy(() -> MensajeConexion.SALUDO.validar("My password is private.", Locale.US))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"What is the status of order WM-0016?", "Tracking number?", "My order",
            "Check my order status", "Where’s my package?", "WM-0016", "Show the customer's orders"})
    void sinClienteEnInglesNoRevelaFoliosNiLlamaAMongoOAlModelo(String consulta) {
        var servicio = crearServicio(modeloQueFallaSiSeLlama(), true);
        var r = servicio.responder(consulta, TipoBusqueda.HIBRIDA, null, null, Locale.US);
        assertThat(r.mensaje()).startsWith("Identify the customer").doesNotContain("WM-", "0016", "cliente");
        assertThat(r.fuentesEnviadas()).isEmpty();
        assertThat(r.citasVerificadas()).isEmpty();
        assertThat(r.textoParaCopiar()).isEmpty();
        verifyNoInteractions(busquedaService);
    }

    @Test
    void intencionEnAmbosIdiomasDistingueSaludoMixtoFolioRecuerdoYDeporte() {
        assertThat(IntencionConversacion.clasificar("Hi, how can you help me?")).isEqualTo(IntencionConversacion.CAPACIDADES);
        assertThat(IntencionConversacion.clasificar("Hello, how long do returns take?")).isEqualTo(IntencionConversacion.CONSULTA);
        assertThat(IntencionConversacion.clasificar("What was my first question?")).isEqualTo(IntencionConversacion.RECUERDO);
        assertThat(IntencionConversacion.clasificar("What did I ask in the last conversation?")).isEqualTo(IntencionConversacion.CONSULTA);
        assertThat(IntencionConversacion.pedidoConFolio("order WM-0002")).contains("WM-0002");
        assertThat(IntencionConversacion.pedidoConFolio("order WM-0002 and WM-0003")).isEmpty();
        assertThat(IntencionConversacion.pedidoConFolio("order WM-0002-other")).isEmpty();
        assertThat(IntencionConversacion.pideGuiaDelPedidoAnterior("And the tracking number?")).isTrue();
        assertThat(IntencionConversacion.pideOrientacionDevoluciones("What is your return policy?")).isTrue();
        assertThat(IntencionConversacion.skuParaPrecio("How much is WM-CC-2402?")).contains("WM-CC-2402");
        assertThat(IntencionConversacion.requiereCliente("How much is WM-CC-2402?")).isFalse();
        var servicio = crearServicio(modeloQueFallaSiSeLlama(), true);
        var pedido = servicio.responder("Order status", TipoBusqueda.HIBRIDA, 1L, null, Locale.US);
        assertThat(pedido.respuestaDirecta().getFirst().texto()).contains("order number");
        var ajeno = servicio.responder("Who won the soccer World Cup?", TipoBusqueda.HIBRIDA, null, null, Locale.US);
        assertThat(ajeno.mensaje()).startsWith("I can only help").doesNotContainPattern("\\d");
    }

    @Test
    void alternaIdiomaSinReescribirElTurnoAnteriorNiContaminarElHilo() {
        var servicio = crearServicio(modeloQueFallaSiSeLlama(), true);
        var anterior = LocaleContextHolder.getLocaleContext();
        var en = servicio.responder("Hello", TipoBusqueda.HIBRIDA, 1L, "misma", Locale.US);
        var es = servicio.responder("Hola", TipoBusqueda.HIBRIDA, 1L, "misma", Locale.forLanguageTag("es-MX"));
        assertThat(en.respuestaDirecta().getFirst().texto()).startsWith("Hello");
        assertThat(es.respuestaDirecta().getFirst().texto()).startsWith("¡Hola!");
        assertThat(LocaleContextHolder.getLocaleContext()).isSameAs(anterior);
    }

    @Test
    void verificaFuentesInglesasYConservaContratoJsonDelTurno() {
        String pasaje = "You don’t need to open the package.";
        var faq = new ResultadoFuente(1, 0.99, "FAQ-DEVO-001", ColeccionConocimiento.FAQ,
                "FAQ-DEVO-001", null, "Returns", null, pasaje, null, pasaje, "faq", "returns",
                null, null, "en", "2026-12-10", null, null, "activo", 5, false, null);
        buscarDevuelve(List.of(crearFaq("FAQ-DEVO-001", "Texto de otro idioma"), faq), List.of());
        String json = """
                {"informacionSuficiente":true,"respuestaDirecta":[{"texto":"You don't need to open the package.",
                "tipo":"FUENTE","fuenteId":"FAQ-DEVO-001","citaTextual":"You don’t need to open the package."}],
                "detalles":[],"condiciones":[],"explicacion":"","propuestaMemoria":null,"motivoEscalamiento":null}
                """;
        var respuesta = crearServicio(modeloOk(json), true)
                .responder("Should I open the package?", TipoBusqueda.HIBRIDA, null, null, Locale.US);
        assertThat(ultimoPromptEnviado.get().getContents()).contains("RULES FOR INQUIRIES", "CURRENT SOURCES",
                "OPERATOR INQUIRY", "citaTextual", "propuestaMemoria", "motivoEscalamiento", pasaje)
                .doesNotContain("Texto de otro idioma", "CONSULTA DEL OPERADOR", "FUENTES VIGENTES", "REGLAS PARA CONSULTAS");
        assertThat(respuesta.citasVerificadas()).hasSize(1);
    }

    @Test
    void elIdiomaNuloUsaEspanolSinAlterarElContextoIngles() {
        var servicio = crearServicio(modeloOk("Hola, soy Copiloto ROC."), true);
        var anterior = LocaleContextHolder.getLocaleContext();
        try {
            LocaleContextHolder.setLocale(Locale.UK);
            assertThat(Mensajes.conIdioma(null, Mensajes::idioma)).isEqualTo(Locale.forLanguageTag("es"));
            assertThat(MensajeConexion.SALUDO.respaldo(null)).startsWith("Hola");
            assertThat(servicio.generarSaludo(null, null)).startsWith("Hola");
            assertThat(ultimoPromptEnviado.get().getContents()).contains("Saluda al operador");
            servicio.generarDespedida(null);
            assertThat(ultimoPromptEnviado.get().getContents()).contains("Despídete del operador");
            assertThat(crearServicio(modeloQueFallaSiSeLlama(), false).generarDespedida(null))
                    .isEqualTo(CopilotoService.DESPEDIDA_FIJA);
            assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.UK);
        } finally {
            LocaleContextHolder.setLocaleContext(anterior);
        }
    }
}

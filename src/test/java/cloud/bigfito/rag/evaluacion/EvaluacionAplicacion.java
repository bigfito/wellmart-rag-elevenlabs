package cloud.bigfito.rag.evaluacion;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import cloud.bigfito.rag.WellmartRagApplication;
import cloud.bigfito.rag.config.memoria.MemoriaProperties;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.ResultadosBusqueda;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.Escalamiento;
import cloud.bigfito.rag.model.copiloto.FraseRespuesta;
import cloud.bigfito.rag.model.copiloto.MotivoEscalamiento;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.TipoFrase;
import cloud.bigfito.rag.model.memoriacliente.ClaveMemoria;
import cloud.bigfito.rag.model.memoriacliente.NuevaMemoria;
import cloud.bigfito.rag.model.memoriacliente.RecuperacionMemorias;
import cloud.bigfito.rag.model.memoriacliente.TipoMemoria;
import cloud.bigfito.rag.repository.memoriacliente.MemoriaClienteRepository;
import cloud.bigfito.rag.repository.memoriacliente.MongoMemoriaClienteRepository;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.embeddings.EmbeddingsService;
import cloud.bigfito.rag.service.memoria.ConversacionMemoriaService;
import cloud.bigfito.rag.service.memoriacliente.MemoriaClienteService;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Punto de entrada de RF-41: recuperacion, simulado o real, siempre fuera de src/main. */
public final class EvaluacionAplicacion {

    private static final Set<String> MODOS = Set.of("recuperacion", "simulado", "real", "rejuzgar");

    private EvaluacionAplicacion() {
    }

    public static void main(String[] args) throws Exception {
        for (String argumento : args) {
            if (argumento.startsWith("--evaluacion.") && argumento.contains("=")) {
                int separador = argumento.indexOf('=');
                System.setProperty(argumento.substring(2, separador), argumento.substring(separador + 1));
            }
        }
        String modo = System.getProperty("evaluacion.modo", "recuperacion");
        if (!MODOS.contains(modo)) {
            throw new IllegalArgumentException("Modo desconocido: use recuperacion, simulado, real o rejuzgar.");
        }
        ConjuntoPreguntas conjunto = ConjuntoPreguntas.cargar();
        ConfiguracionEvaluacion configuracion = ConfiguracionEvaluacion.cargar();
        boolean completa = Boolean.getBoolean("evaluacion.completa");
        List<ConjuntoPreguntas.Pregunta> seleccion = seleccion(conjunto, modo, completa);
        BigDecimal limite = new BigDecimal(System.getProperty("evaluacion.limiteCosto", configuracion.limiteCostoUsd().toString()));
        if (modo.equals("real") || modo.equals("rejuzgar")) {
            long llamadas = modo.equals("rejuzgar") ? seleccion.size()
                    : Boolean.getBoolean("evaluacion.rejuzgar") ? 1L : llamadasEstimadas(seleccion, configuracion);
            BigDecimal estimado = configuracion.costoEstimadoPorLlamada().multiply(BigDecimal.valueOf(llamadas));
            System.out.printf(java.util.Locale.ROOT,
                    "Modo %s: %d llamadas estimadas; costo máximo estimado $%s USD; límite $%s USD.%n",
                    modo, llamadas, estimado, limite);
            if (estimado.compareTo(limite) > 0) {
                throw new IllegalStateException("La estimación supera el límite configurable; no se inició ninguna llamada.");
            }
        }

        if (modo.equals("rejuzgar") && !Files.isRegularFile(RejuzgarEvaluacion.archivoReal())) {
            throw new IllegalStateException("Falta " + RejuzgarEvaluacion.archivoReal() + "; ejecuta primero el modo real.");
        }

        if (modo.equals("rejuzgar")) {
            try (ConfigurableApplicationContext context = new SpringApplicationBuilder(RejuzgarSpringConfig.class)
                    .web(WebApplicationType.NONE).run(args)) {
                if (context.getEnvironment().getProperty("spring.ai.anthropic.api-key", "").isBlank()) {
                    throw new IllegalStateException("Falta la clave del proveedor; no se inició el modo rejuzgar.");
                }
                ChatModelMedidor medidor = context.getBean(ChatModelMedidor.class);
                RejuzgarEvaluacion.ejecutar(RejuzgarEvaluacion.archivoReal(), conjunto, seleccion, configuracion,
                        new JuezEvaluacion(medidor, configuracion, false), medidor, limite, completa, false);
            }
            return;
        }

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(WellmartRagApplication.class)
                .web(WebApplicationType.SERVLET)
                .properties("server.port=0")
                .sources(EvaluacionSpringConfig.class)
                .run(args)) {
            EvaluacionSpringConfig.comprobarBase(context.getEnvironment(), context.getBean(MongoTemplate.class));
            if (modo.equals("recuperacion")) {
                ejecutarRecuperacion(context, conjunto, configuracion);
            } else {
                if (modo.equals("real") && context.getEnvironment().getProperty("spring.ai.anthropic.api-key", "").isBlank()) {
                    throw new IllegalStateException("Falta la clave del proveedor; no se inició el modo real.");
                }
                if (Boolean.getBoolean("evaluacion.rejuzgar")) {
                    ejecutarRejuego(context, configuracion, seleccion, limite);
                } else {
                    boolean bancoCompleto = completa
                            || (modo.equals("simulado") && seleccion.size() == conjunto.preguntas().size());
                    ejecutarFlujo(context, conjunto, configuracion, seleccion, modo, bancoCompleto, limite);
                }
            }
        }
    }

    private static List<ConjuntoPreguntas.Pregunta> seleccion(
            ConjuntoPreguntas conjunto, String modo, boolean completa
    ) {
        if (completa) {
            return conjunto.preguntas();
        }
        String ids = System.getProperty("evaluacion.ids", "");
        if (ids.isBlank() && !modo.equals("real") && !modo.equals("rejuzgar")) {
            return conjunto.preguntas();
        }
        if (ids.isBlank()) {
            throw new IllegalArgumentException(
                    "El modo " + modo + " exige -Devaluacion.ids=Q01,Q02 o -Devaluacion.completa=true; no se llamó al modelo.");
        }
        Set<String> buscados = new LinkedHashSet<>(List.of(ids.split(",")));
        List<ConjuntoPreguntas.Pregunta> resultado = conjunto.preguntas().stream()
                .filter(p -> buscados.contains(p.id())).toList();
        if (resultado.size() != buscados.size()) {
            throw new IllegalArgumentException("Hay identificadores de preguntas desconocidos; no se llamó al modelo.");
        }
        return resultado;
    }

    static long llamadasEstimadas(
            List<ConjuntoPreguntas.Pregunta> preguntas,
            ConfiguracionEvaluacion configuracion
    ) {
        return preguntas.stream().filter(p -> !p.omitidaPorDependencia(configuracion.dependenciasOmitidasSet()))
                .mapToLong(EvaluacionAplicacion::llamadasEstimadas)
                .sum();
    }

    private static long llamadasEstimadas(ConjuntoPreguntas.Pregunta pregunta) {
        return 2L + pregunta.herramientasEsperadas().size()
                + pregunta.turnosPrevios().stream().filter(t -> t.rol().equals("usuario")).count();
    }

    private static void ejecutarRecuperacion(
            ConfigurableApplicationContext context,
            ConjuntoPreguntas conjunto,
            ConfiguracionEvaluacion configuracion
    ) throws Exception {
        BusquedaConocimientoService busqueda = context.getBean(BusquedaConocimientoService.class);
        Map<String, Metrica> metricas = new LinkedHashMap<>();
        for (TipoBusqueda tipo : TipoBusqueda.values()) {
            metricas.put(tipo.codigo(), new Metrica());
        }
        List<InformeEvaluacion.ResultadoPregunta> resultados = new ArrayList<>();
        int omitidas = 0;
        for (ConjuntoPreguntas.Pregunta p : conjunto.preguntas()) {
            if (p.omitidaPorDependencia(configuracion.dependenciasOmitidasSet())) {
                omitidas++;
                resultados.add(resultadoVacio(p, List.of("Omitida por dependencia"), true));
                continue;
            }
            List<String> esperadas = p.fuentes().stream()
                    .filter(f -> f.startsWith("POL-") || f.startsWith("FAQ-")).toList();
            if (esperadas.isEmpty()) {
                resultados.add(resultadoVacio(p, List.of("No aplica: no espera una fuente documental"), false));
                continue;
            }
            List<InformeEvaluacion.PosicionFuente> posiciones = new ArrayList<>();
            List<String> fallos = new ArrayList<>();
            for (TipoBusqueda tipo : TipoBusqueda.values()) {
                ResultadosBusqueda encontrados = busqueda.buscar(p.texto(), tipo, 3);
                List<Integer> posicionesGrupos = new ArrayList<>();
                for (List<String> grupo : p.fuentesEsperadas()) {
                    List<String> documentales = grupo.stream()
                            .filter(fuente -> fuente.startsWith("POL-") || fuente.startsWith("FAQ-"))
                            .toList();
                    if (documentales.isEmpty()) {
                        continue;
                    }
                    posicionesGrupos.add(posicion(encontrados, documentales));
                    for (String esperada : documentales) {
                        posiciones.add(new InformeEvaluacion.PosicionFuente(
                                tipo.codigo(), esperada, posicionFuente(encontrados, esperada)));
                    }
                }
                if (posicionesGrupos.contains(0)) {
                    fallos.add("Fuera del top 3 en " + tipo.codigo());
                }
                metricas.get(tipo.codigo()).registrar(p.id(), posicionesGrupos);
            }
            resultados.add(new InformeEvaluacion.ResultadoPregunta(
                    p.id(), p.grupo(), fallos.isEmpty(), false, fallos, "MEDIDA", "", posiciones,
                    esperadas, List.of(), 0, 0, 0, BigDecimal.ZERO, List.of()
            ));
        }
        Map<String, InformeEvaluacion.MetricaRecuperacion> resumen = new LinkedHashMap<>();
        metricas.forEach((tipo, metrica) -> resumen.put(tipo, metrica.informe()));
        InformeEvaluacion informe = new InformeEvaluacion(
                "recuperacion", omitidas > 0 ? "incompleto" : "medido", conjunto.preguntas().size(),
                conjunto.preguntas().size() - omitidas, omitidas, 0, resumen, resultados,
                InformeEvaluacion.ResumenFrases.de(resultados), List.of(),
                0, 0, BigDecimal.ZERO, configuracion.costoEstimadoPorLlamada().multiply(BigDecimal.valueOf(llamadasEstimadas(conjunto.preguntas(), configuracion)))
        );
        informe.escribir();
        resumen.forEach((tipo, m) -> System.out.printf(java.util.Locale.ROOT,
                "%s: Recall@3=%.4f; MRR=%.4f; fuera=%s%n", tipo, m.recall3(), m.mrr(), m.fueraDelTop3()));
    }

    private static void ejecutarFlujo(
            ConfigurableApplicationContext context,
            ConjuntoPreguntas conjunto,
            ConfiguracionEvaluacion configuracion,
            List<ConjuntoPreguntas.Pregunta> seleccion,
            String modo,
            boolean corridaCompleta,
            BigDecimal limite
    ) throws Exception {
        boolean simulado = modo.equals("simulado");
        CopilotoService copiloto = context.getBean(CopilotoService.class);
        BusquedaConocimientoService busquedaService = context.getBean(BusquedaConocimientoService.class);
        Clock clock = context.getBean(Clock.class);
        ConversacionMemoriaService memoria = context.getBean(ConversacionMemoriaService.class);
        MemoriaClienteRepository memoriaClienteRepository = context.getBean(MemoriaClienteRepository.class);
        MemoriaClienteService memoriaClienteService = context.getBean(MemoriaClienteService.class);
        MemoriaProperties modoMemoria = context.getBean(MemoriaProperties.class);
        EmbeddingsService embeddingsService = context.getBean(EmbeddingsService.class);
        MongoTemplate mongo = context.getBean(MongoTemplate.class);
        ChatModelMedidor medidor = (ChatModelMedidor) context.getBean(ChatModel.class);
        JuezEvaluacion juez = new JuezEvaluacion(medidor, configuracion, simulado);
        List<EvaluadorRespuesta.Resultado> evaluaciones = new ArrayList<>();
        List<InformeEvaluacion.ResultadoPregunta> detalles = new ArrayList<>();
        List<InformeEvaluacion.MuestraJuez> candidatosMuestra = new ArrayList<>();
        List<RejuzgarEvaluacion.Entrada> entradasJuez = new ArrayList<>();
        Set<String> conversaciones = new LinkedHashSet<>();
        long tokensEntrada = 0;
        long tokensSalida = 0;
        BigDecimal costoTotal = BigDecimal.ZERO;
        int omitidas = 0;
        String motivoParada = null;

        try {
            for (int indice = 0; indice < seleccion.size(); indice++) {
                ConjuntoPreguntas.Pregunta p = seleccion.get(indice);
                if (p.omitidaPorDependencia(configuracion.dependenciasOmitidasSet())) {
                    omitidas++;
                    EvaluadorRespuesta.Resultado omitida = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                            p, Set.of(), Set.of(), Set.of(), false, true, false, List.of()));
                    evaluaciones.add(omitida);
                    detalles.add(resultadoVacio(p, omitida.motivos(), true));
                    continue;
                }
                String conversacionId = "eval-" + UUID.randomUUID();
                conversaciones.add(conversacionId);
                long inicio = System.nanoTime();
                try {
                    memoria.asegurarConversacionConIdReservado(conversacionId, "eval.calidad", p.clienteId());
                    prepararTurnosPrevios(conjunto, copiloto, memoria, p, conversacionId, simulado);
                    RecuperacionMemorias memoriasSemilla = prepararMemorias(
                            p, conversacionId, memoriaClienteRepository, memoriaClienteService,
                            modoMemoria, embeddingsService, clock);
                    if (!memoriasRecuperadas(p, memoriasSemilla)) {
                        String motivo = "la memoria de prueba no se recuperó" + puntajesMemorias(memoriasSemilla);
                        EvaluadorRespuesta.Resultado incompleta = new EvaluadorRespuesta.Resultado(
                                p.id(), p.grupo(), false, true, List.of(motivo));
                        evaluaciones.add(incompleta);
                        detalles.add(resultadoVacio(p, incompleta.motivos(), true));
                        continue;
                    }
                    if (!p.memorias().isEmpty()) {
                        System.out.printf(java.util.Locale.ROOT, "Memorias de prueba recuperadas para %s%s.%n",
                                p.id(), puntajesMemorias(memoriasSemilla));
                    }
                    ChatModelMedidor.Tokens antes = medidor.snapshot();
                    if (simulado) {
                        ModeloSimulado.usar(p);
                    }
                    RespuestaCopiloto respuesta = copiloto.responder(p.texto(), TipoBusqueda.HIBRIDA, p.clienteId(), conversacionId);
                    // Se lee antes de llamar al juez, que comparte el medidor.
                    ChatModelMedidor.Salida salidaCopiloto = medidor.ultimaSalidaDesde(antes);
                    List<Document> eventos = mongo.getCollection("session_event")
                            .find(Filters.eq("session_id", conversacionId)).sort(new Document("seq", 1)).into(new ArrayList<>());
                    boolean falloModelo = respuesta.estado() == EstadoRespuestaCopiloto.FALLO_MODELO;
                    String codigoFallo = falloModelo ? codigoFalloTurno(eventos) : null;
                    ChatModelMedidor.Salida evidencia = falloModelo && salidaCopiloto != null
                            ? salidaCopiloto : new ChatModelMedidor.Salida(null, null);
                    boolean sinFrases = respuesta.respuestaDirecta().isEmpty()
                            && respuesta.detalles().isEmpty()
                            && respuesta.condiciones().isEmpty();
                    Map<String, Object> datosJuez = juez.datos(p, respuesta, eventos);
                    JuezEvaluacion.Resultado veredicto = falloModelo || sinFrases
                            ? new JuezEvaluacion.Resultado(List.of(), false)
                            : juez.juzgarDatos(datosJuez);
                    ChatModelMedidor.Tokens tokens = medidor.entre(antes);
                    BigDecimal costo = simulado ? BigDecimal.ZERO : configuracion.costo(tokens.entrada(), tokens.salida());

                    Set<String> citas = citas(respuesta);
                    Set<String> noVigentes = citasNoVigentes(respuesta, busquedaService, clock);
                    Set<String> herramientas = herramientas(eventos);
                    boolean abstencion = abstencion(p, respuesta);
                    String motivoEscalamiento = codigoMotivoEscalamiento(respuesta.escalamiento());
                    EvaluadorRespuesta.Resultado evaluacion = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                            p, citas, noVigentes, herramientas, abstencion, false,
                            veredicto.sinJuzgar(), veredicto.veredictos(), falloModelo, motivoEscalamiento, codigoFallo));
                    evaluaciones.add(evaluacion);
                    List<String> motivosInforme = new ArrayList<>(evaluacion.motivos());
                    motivosInforme.addAll(evaluacion.avisos());
                    long duracion = (System.nanoTime() - inicio) / 1_000_000;
                    detalles.add(new InformeEvaluacion.ResultadoPregunta(
                            p.id(), p.grupo(), evaluacion.acierto(), evaluacion.incompleta(), motivosInforme,
                            respuesta.estado().name(), ConversacionMemoriaService.textoVerificadoParaHistorial(respuesta),
                            posiciones(respuesta, p),
                            List.copyOf(citas), List.copyOf(herramientas), duracion,
                            tokens.entrada(), tokens.salida(), costo, veredicto.veredictos(),
                            evidencia.motivoFin(), evidencia.texto()));
                    if (!simulado) {
                        entradasJuez.add(new RejuzgarEvaluacion.Entrada(
                                p.id(), datosJuez, respuesta.estado().name(), citas, noVigentes, herramientas,
                                abstencion, motivoEscalamiento,
                                ConversacionMemoriaService.textoVerificadoParaHistorial(respuesta), posiciones(respuesta, p),
                                codigoFallo, evidencia.motivoFin(), evidencia.texto()));
                    }
                    if (!veredicto.sinJuzgar()) {
                        Map<String, String> fuentes = fuentesPorFrase(respuesta);
                        for (EvaluadorRespuesta.Veredicto v : veredicto.veredictos()) {
                            candidatosMuestra.add(new InformeEvaluacion.MuestraJuez(
                                    p.id(), v, fuentes.getOrDefault(v.frase(), "No indicada")));
                        }
                    }
                    tokensEntrada += tokens.entrada();
                    tokensSalida += tokens.salida();
                    costoTotal = costoTotal.add(costo);
                    if (!simulado && superaLimiteCosto(costoTotal, limite)) {
                        throw new LimiteCostoException("límite de costo alcanzado");
                    }
                } catch (LimiteCostoException ex) {
                    motivoParada = ex.getMessage();
                    for (ConjuntoPreguntas.Pregunta noEjecutada : pendientesDesde(seleccion, indice)) {
                        EvaluadorRespuesta.Resultado error = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                                noEjecutada, Set.of(), Set.of(), Set.of(), false, false, false, List.of(), true));
                        evaluaciones.add(error);
                        detalles.add(resultadoVacio(noEjecutada, List.of("No ejecutada: límite de costo alcanzado"), true));
                    }
                    break;
                } catch (RuntimeException ex) {
                    EvaluadorRespuesta.Resultado error = EvaluadorRespuesta.evaluar(new EvaluadorRespuesta.Entrada(
                            p, Set.of(), Set.of(), Set.of(), false, false, false, List.of(), true));
                    evaluaciones.add(error);
                    detalles.add(resultadoVacio(p, error.motivos(), true));
                    break;
                } finally {
                    if (simulado) {
                        ModeloSimulado.limpiar();
                    }
                    if (!p.memorias().isEmpty()) {
                        mongo.getCollection(MongoMemoriaClienteRepository.COLECCION).deleteMany(Filters.in("_id",
                                p.memorias().stream().map(ConjuntoPreguntas.MemoriaSemilla::id).toList()));
                    }
                    limpiarConversacion(mongo, conversacionId);
                }
            }
        } finally {
            for (String id : conversaciones) {
                limpiarConversacion(mongo, id);
            }
        }

        if (!simulado) {
            RejuzgarEvaluacion.guardar(entradasJuez);
        }
        CollectionsUtil.barajar(candidatosMuestra);
        List<InformeEvaluacion.MuestraJuez> muestras = candidatosMuestra.stream().limit(5).toList();
        String resultado = EvaluadorRespuesta.resultadoConjunto(evaluaciones, corridaCompleta);
        int aciertos = (int) evaluaciones.stream().filter(EvaluadorRespuesta.Resultado::acierto).count();
        new InformeEvaluacion(
                modo, resultado, conjunto.preguntas().size(), seleccion.size() - omitidas, omitidas, aciertos,
                Map.of(), detalles, InformeEvaluacion.ResumenFrases.de(detalles), muestras,
                tokensEntrada, tokensSalida, costoTotal,
                configuracion.costoEstimadoPorLlamada().multiply(BigDecimal.valueOf(llamadasEstimadas(conjunto.preguntas(), configuracion)))
        ).escribir();
        System.out.printf(java.util.Locale.ROOT,
                "Resultado %s: %s; aciertos=%d; omitidas=%d; tokens=%d/%d; costo=$%s USD.%n",
                modo, resultado, aciertos, omitidas, tokensEntrada, tokensSalida, costoTotal);
        if (motivoParada != null) {
            throw new LimiteCostoException(motivoParada);
        }
    }

    private static void ejecutarRejuego(
            ConfigurableApplicationContext context,
            ConfiguracionEvaluacion configuracion,
            List<ConjuntoPreguntas.Pregunta> seleccion,
            BigDecimal limite
    ) throws Exception {
        if (seleccion.size() != 1) {
            throw new IllegalArgumentException("El rejuego manual exige exactamente una pregunta.");
        }
        ConjuntoPreguntas.Pregunta pregunta = seleccion.getFirst();
        BusquedaConocimientoService busqueda = context.getBean(BusquedaConocimientoService.class);
        ResultadosBusqueda resultados = busqueda.buscar(pregunta.texto(), TipoBusqueda.HIBRIDA, 5);
        ResultadoFuente politica = resultados.politicas().stream()
                .filter(f -> f.id().equals("POL-DEVO-001#2")).findFirst().orElseThrow();
        String cita = politica.fragmento();
        List<FraseRespuesta> frases = List.of(
                new FraseRespuesta(pregunta.respuestaEsperada(), TipoFrase.FUENTE, politica, cita),
                new FraseRespuesta(
                        "Tienes 90 días naturales para devolver cualquier artículo, aunque todavía no haya sido entregado.",
                        TipoFrase.FUENTE, politica, cita
                )
        );
        RespuestaCopiloto alterada = new RespuestaCopiloto(
                EstadoRespuestaCopiloto.CON_FUENTES, pregunta.texto(), TipoBusqueda.HIBRIDA, Instant.now(),
                frases, List.of(), List.of(), null, null, List.of(politica), List.of(politica), resultados
        );
        ChatModelMedidor medidor = (ChatModelMedidor) context.getBean(ChatModel.class);
        ChatModelMedidor.Tokens antes = medidor.snapshot();
        JuezEvaluacion.Resultado veredicto = new JuezEvaluacion(medidor, configuracion, false)
                .juzgar(pregunta, alterada, List.of());
        ChatModelMedidor.Tokens tokens = medidor.entre(antes);
        BigDecimal costo = configuracion.costo(tokens.entrada(), tokens.salida());
        if (costo.compareTo(limite) > 0) {
            throw new IllegalStateException("El rejuego supera el límite de costo.");
        }
        if (veredicto.sinJuzgar() || veredicto.veredictos().stream().allMatch(EvaluadorRespuesta.Veredicto::respaldada)) {
            throw new IllegalStateException("El juez no detectó la frase alterada sin respaldo.");
        }
        Map<String, Object> informe = new LinkedHashMap<>();
        informe.put("pregunta", pregunta.id());
        informe.put("fraseAlterada", frases.get(1).texto());
        informe.put("veredictos", veredicto.veredictos());
        informe.put("tokensEntrada", tokens.entrada());
        informe.put("tokensSalida", tokens.salida());
        informe.put("costoUsd", costo);
        Path directorio = Path.of("target", "evaluacion");
        Files.createDirectories(directorio);
        Files.writeString(directorio.resolve("rejuez.json"),
                JsonMapper.builder().build().writerWithDefaultPrettyPrinter().writeValueAsString(informe), StandardCharsets.UTF_8);
        System.out.printf(java.util.Locale.ROOT,
                "Rejuego: veredictos=%s; tokens=%d/%d; costo=$%s USD.%n",
                veredicto.veredictos().stream().map(EvaluadorRespuesta.Veredicto::veredicto).toList(),
                tokens.entrada(), tokens.salida(), costo);
    }

    private static void prepararTurnosPrevios(
            ConjuntoPreguntas conjunto,
            CopilotoService copiloto,
            ConversacionMemoriaService memoria,
            ConjuntoPreguntas.Pregunta p,
            String conversacionId,
            boolean simulado
    ) {
        for (ConjuntoPreguntas.TurnoPrevio turno : p.turnosPrevios()) {
            if (!turno.rol().equals("usuario")) {
                continue;
            }
            if (simulado) {
                ModeloSimulado.usar(p.id().equals("Q19") ? buscar(conjunto, "Q14") : p);
            }
            copiloto.responder(turno.texto(), TipoBusqueda.HIBRIDA, p.clienteId(), conversacionId);
        }
    }

    private static ConjuntoPreguntas.Pregunta buscar(ConjuntoPreguntas conjunto, String id) {
        return conjunto.preguntas().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    private static int posicion(ResultadosBusqueda resultados, List<String> esperadas) {
        int mejor = 0;
        mejor = posicionLista(resultados.politicas(), esperadas, mejor);
        mejor = posicionLista(resultados.faqs(), esperadas, mejor);
        return mejor;
    }

    private static List<InformeEvaluacion.PosicionFuente> posiciones(
            RespuestaCopiloto respuesta, ConjuntoPreguntas.Pregunta pregunta
    ) {
        if (respuesta.resultadosBusqueda() == null) {
            return List.of();
        }
        return pregunta.fuentes().stream()
                .filter(fuente -> fuente.startsWith("POL-") || fuente.startsWith("FAQ-"))
                .map(fuente -> new InformeEvaluacion.PosicionFuente(
                        "hibrida", fuente, posicionFuente(respuesta.resultadosBusqueda(), fuente)))
                .toList();
    }

    private static int posicionFuente(ResultadosBusqueda resultados, String esperada) {
        int enPoliticas = posicionLista(resultados.politicas(), List.of(esperada), 0);
        int enFaqs = posicionLista(resultados.faqs(), List.of(esperada), 0);
        if (enPoliticas == 0) {
            return enFaqs;
        }
        return enFaqs == 0 ? enPoliticas : Math.min(enPoliticas, enFaqs);
    }

    private static int posicionLista(List<ResultadoFuente> fuentes, List<String> esperadas, int mejor) {
        for (int i = 0; i < fuentes.size(); i++) {
            if (esperadas.contains(fuentes.get(i).id()) && (mejor == 0 || i + 1 < mejor)) {
                mejor = i + 1;
            }
        }
        return mejor;
    }

    private static Map<String, String> fuentesPorFrase(RespuestaCopiloto respuesta) {
        Map<String, String> fuentes = new LinkedHashMap<>();
        for (FraseRespuesta frase : frases(respuesta)) {
            if (frase.idMemoria() != null) {
                fuentes.put(frase.texto(), "memoria:" + frase.idMemoria());
            } else if (frase.fuente() != null) {
                fuentes.put(frase.texto(), frase.fuente().id());
            } else if (frase.referenciaDato() != null) {
                fuentes.put(frase.texto(), frase.referenciaDato());
            }
        }
        return fuentes;
    }

    private static Set<String> citas(RespuestaCopiloto respuesta) {
        Set<String> citas = new LinkedHashSet<>();
        respuesta.citasVerificadas().forEach(f -> citas.add(f.id()));
        for (FraseRespuesta frase : frases(respuesta)) {
            if (frase.idMemoria() != null) {
                citas.add("memoria:" + frase.idMemoria());
            } else if (frase.referenciaDato() != null) {
                citas.add(frase.referenciaDato());
            }
        }
        return citas;
    }

    private static List<FraseRespuesta> frases(RespuestaCopiloto respuesta) {
        List<FraseRespuesta> frases = new ArrayList<>(respuesta.respuestaDirecta());
        frases.addAll(respuesta.detalles());
        frases.addAll(respuesta.condiciones());
        return frases;
    }

    private static Set<String> citasNoVigentes(
            RespuestaCopiloto respuesta,
            BusquedaConocimientoService busquedaService,
            Clock clock
    ) {
        Set<String> resultado = new LinkedHashSet<>();
        for (ResultadoFuente fuente : respuesta.citasVerificadas()) {
            if (!busquedaService.esFuenteVigente(fuente, LocalDate.now(clock))) {
                resultado.add(fuente.id());
            }
        }
        return resultado;
    }

    private static Set<String> herramientas(List<Document> eventos) {
        Set<String> herramientas = new LinkedHashSet<>();
        Set<String> conocidas = Set.of("detalle_pedido", "pedidos_cliente", "precio_producto", "catalogo_productos");
        for (Document evento : eventos) {
            if (!"TOOL".equals(evento.getString("message_type"))) {
                continue;
            }
            String texto = evento.toJson();
            for (String herramienta : conocidas) {
                if (texto.contains(herramienta)) {
                    herramientas.add(herramienta);
                }
            }
        }
        return herramientas;
    }

    /** Código {@code payload.reason} del TURN_FAILED del último turno de usuario, o nulo si no lo hay. */
    static String codigoFalloTurno(List<Document> eventos) {
        String codigo = null;
        for (Document evento : eventos) {
            if ("USER".equals(evento.getString("message_type"))) {
                codigo = null;
            } else if ("TURN_FAILED".equals(evento.getString("event_type"))) {
                Object payload = evento.get("payload");
                Object motivo = payload instanceof Document documento ? documento.get("reason") : null;
                codigo = motivo instanceof String texto && !texto.isBlank() ? texto.strip() : null;
            }
        }
        return codigo;
    }

    private static boolean abstencion(ConjuntoPreguntas.Pregunta p, RespuestaCopiloto respuesta) {
        return respuesta.estado() == EstadoRespuestaCopiloto.SIN_INFORMACION;
    }

    private static void limpiarConversacion(MongoTemplate mongo, String id) {
        mongo.getCollection("session_event").deleteMany(Filters.eq("session_id", id));
        mongo.getCollection("session").deleteMany(Filters.eq("_id", id));
    }

    static List<ConjuntoPreguntas.Pregunta> pendientesDesde(
            List<ConjuntoPreguntas.Pregunta> seleccion, int indiceActual
    ) {
        return seleccion.subList(Math.min(indiceActual + 1, seleccion.size()), seleccion.size());
    }

    // RF-41 necesita los identificadores fijos del banco para cotejar las citas de Q20 y Q21.
    static RecuperacionMemorias prepararMemorias(
            ConjuntoPreguntas.Pregunta p,
            String conversacionId,
            MemoriaClienteRepository repositorio,
            MemoriaClienteService servicio,
            MemoriaProperties modoMemoria,
            EmbeddingsService embeddings,
            Clock clock
    ) throws InterruptedException {
        for (ConjuntoPreguntas.MemoriaSemilla semilla : p.memorias()) {
            ClaveMemoria clave = semilla.clave() == null ? null
                    : ClaveMemoria.desdeCodigo(semilla.clave()).orElseThrow();
            List<Double> vector = modoMemoria.vectoresDeAtlas()
                    ? List.of() : embeddings.vectorizarDocumento(semilla.contenido());
            repositorio.guardar(new NuevaMemoria(
                    semilla.id(), p.clienteId(), TipoMemoria.desdeCodigo(semilla.tipo()), clave,
                    semilla.contenido(), vector,
                    conversacionId, "eval.calidad"), Instant.now(clock));
        }
        RecuperacionMemorias recuperacion = RecuperacionMemorias.consultaGeneral();
        long fin = System.nanoTime() + 15_000_000_000L;
        while (!p.memorias().isEmpty()) {
            recuperacion = servicio.recuperarParaTurno(p.clienteId(), p.texto());
            if (memoriasRecuperadas(p, recuperacion) || System.nanoTime() >= fin) {
                break;
            }
            Thread.sleep(250);
        }
        return recuperacion;
    }

    private static boolean memoriasRecuperadas(
            ConjuntoPreguntas.Pregunta p, RecuperacionMemorias recuperacion
    ) {
        Set<String> ids = recuperacion.memorias().stream()
                .map(referenciada -> referenciada.memoria().id()).collect(java.util.stream.Collectors.toSet());
        return p.memorias().stream().allMatch(semilla -> ids.contains(semilla.id()));
    }

    private static String puntajesMemorias(RecuperacionMemorias recuperacion) {
        if (recuperacion.memorias().isEmpty()) {
            return "";
        }
        return "; puntajes: " + recuperacion.memorias().stream()
                .map(referenciada -> String.format(java.util.Locale.ROOT, "%s=%.6f",
                        referenciada.memoria().id(), referenciada.memoria().puntaje()))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    static String codigoMotivoEscalamiento(Escalamiento escalamiento) {
        if (escalamiento == null) {
            return null;
        }
        String motivo = escalamiento.motivo();
        return java.util.Arrays.stream(MotivoEscalamiento.values())
                .filter(candidate -> candidate.codigo().equals(motivo) || candidate.motivo().equals(motivo))
                .map(MotivoEscalamiento::codigo).findFirst().orElse(motivo);
    }

    private static InformeEvaluacion.ResultadoPregunta resultadoVacio(
            ConjuntoPreguntas.Pregunta p, List<String> motivos, boolean incompleta
    ) {
        return new InformeEvaluacion.ResultadoPregunta(
                p.id(), p.grupo(), false, incompleta, motivos, incompleta ? "INCOMPLETA" : "NO_APLICA", "",
                List.of(), List.of(), List.of(),
                0, 0, 0, BigDecimal.ZERO, List.of());
    }

    static boolean superaLimiteCosto(BigDecimal costoTotal, BigDecimal limite) {
        return costoTotal.compareTo(limite) > 0;
    }

    static final class LimiteCostoException extends RuntimeException {
        LimiteCostoException(String mensaje) {
            super(mensaje);
        }
    }

    static final class Metrica {
        private int evaluadas;
        private int aciertos;
        private double reciprocos;
        private final List<String> fuera = new ArrayList<>();

        void registrar(String id, List<Integer> posicionesGrupos) {
            evaluadas++;
            if (!posicionesGrupos.isEmpty() && posicionesGrupos.stream().allMatch(posicion -> posicion > 0)) {
                aciertos++;
                reciprocos += posicionesGrupos.stream().mapToDouble(posicion -> 1.0d / posicion)
                        .average().orElse(0);
            } else {
                fuera.add(id);
            }
        }

        InformeEvaluacion.MetricaRecuperacion informe() {
            return new InformeEvaluacion.MetricaRecuperacion(
                    evaluadas, evaluadas == 0 ? 0 : (double) aciertos / evaluadas,
                    evaluadas == 0 ? 0 : reciprocos / evaluadas, List.copyOf(fuera));
        }
    }

    /** Pequeño adaptador para no compartir el estado aleatorio entre corridas. */
    private static final class CollectionsUtil {
        static void barajar(List<?> lista) {
            java.util.Collections.shuffle(lista, new Random());
        }
    }
}

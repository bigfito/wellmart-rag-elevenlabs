package cloud.bigfito.rag.mockups;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.busqueda.*;
import cloud.bigfito.rag.model.catalogo.*;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.conversacion.*;
import cloud.bigfito.rag.model.conversacion.rastro.*;
import cloud.bigfito.rag.model.copiloto.EstadoRespuestaCopiloto;
import cloud.bigfito.rag.model.copiloto.RespuestaCopiloto;
import cloud.bigfito.rag.model.fuentes.CriterioOrden;
import cloud.bigfito.rag.model.fuentes.PresentadorFuentes;
import cloud.bigfito.rag.model.historial.*;
import cloud.bigfito.rag.model.memoriacliente.*;
import cloud.bigfito.rag.model.pedido.*;
import cloud.bigfito.rag.service.catalogo.CatalogoFaqService;
import cloud.bigfito.rag.service.catalogo.CatalogoPoliticaService;
import cloud.bigfito.rag.service.cliente.ClienteService;
import cloud.bigfito.rag.service.historial.HistorialService;
import cloud.bigfito.rag.service.pedido.PedidoService;
import org.springframework.web.servlet.ModelAndView;

import static cloud.bigfito.rag.model.busqueda.TipoBusqueda.HIBRIDA;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Corte fijo del corpus Wellmart y del pedido de 02-datos-sinteticos.sql. */
final class DatosDemo {
    static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    static final Instant AHORA = Instant.parse("2026-12-18T18:00:00Z");
    static final String OPERADOR = "operador.demo";
    static final String HISTORIAL = "consulta-demo";
    private static final String PREGUNTA = "Compré hace 35 días y recibí el pedido hace 21. ¿Aún puedo devolverlo?";
    private static final String PEDIDO = "¿Dónde está el pedido WM-0016 y qué puedo hacer si ya se retrasó?";
    private static final String FAQ = "FAQ-DEVO-001";
    private static final String POL = "POL-DEVO-001";
    private static final String FECHA = "2026-12-10";
    private static final Path CORPUS = Path.of("knowledge-base/fuentes");

    final ClienteService clientes = mock(ClienteService.class);
    final PedidoService pedidos = mock(PedidoService.class);
    final HistorialService historial = mock(HistorialService.class);
    final CatalogoFaqService faqs = mock(CatalogoFaqService.class);
    final CatalogoPoliticaService politicas = mock(CatalogoPoliticaService.class);
    private final ResultadoFuente plazo;
    private final ResultadoFuente pregunta;
    private final ResultadoFuente retraso;

    DatosDemo() throws IOException {
        var ana = new ClientePerfil(1L, "Ana", "Solís", "ana.solis@correo.demo", "+525500010001", 1);
        when(clientes.revalidar(1L)).thenReturn(Optional.of(ana));
        prepararPedido(ana);
        plazo = prepararPolitica();
        pregunta = prepararFaq();
        retraso = fuentePolitica("POL-ENVI-004", "Incidencias de entrega", "shipping", 1,
                secciones("pol-envi-004").getFirst());
        prepararHistorial();
    }

    private static List<SeccionPolitica> secciones(String nombre) throws IOException {
        var texto = Files.readString(CORPUS.resolve("policies/" + nombre + ".txt"));
        return Pattern.compile("(?m)^Sección (\\d+)\\. (.+)\\R(.+)$").matcher(texto).results()
                .map(m -> new SeccionPolitica(Integer.parseInt(m.group(1)), m.group(2), m.group(3))).toList();
    }

    private ResultadoFuente prepararPolitica() throws IOException {
        var secciones = secciones("pol-devo-001");
        var ficha = new FilaPolitica(POL, "Política general de devoluciones", "returns", "reglas generales",
                "policy", 1, "all", "2026-01-01", null, FECHA, secciones.size(),
                secciones.stream().mapToInt(s -> s.texto().length()).sum(), "active", 2);
        var doc = new DocumentoPolitica(ficha, secciones, List.of(), List.of(FAQ), "global", "es",
                null, null, null, null, "Dirección de Atención a Clientes de Wellmart", false, false, null);
        when(politicas.consultar(any())).thenReturn(CatalogoPoliticaService.Resultado.catalogo(
                new PaginaPoliticas(List.of(ficha), 1, 1, 25)));
        when(politicas.leer(POL)).thenReturn(new CatalogoPoliticaService.Lectura.Ok(doc));
        return fuentePolitica(POL, ficha.nombre(), ficha.categoria(), 2, secciones.get(1));
    }

    private static ResultadoFuente fuentePolitica(String id, String titulo, String categoria,
                                                  int version, SeccionPolitica seccion) {
        return new ResultadoFuente(1, 0.0328, id + "#" + seccion.numero(), ColeccionConocimiento.POLICY,
                id, seccion.numero(), titulo, seccion.titulo(), seccion.texto(), null, seccion.texto(),
                "policy", categoria, version, "global", "es", FECHA, "2026-01-01", null,
                "active", 1, false, new OrigenHibrido(1, 1));
    }

    private ResultadoFuente prepararFaq() throws IOException {
        var campos = Files.readAllLines(CORPUS.resolve("faqs/faq-devoluciones.txt")).stream()
                .dropWhile(linea -> !linea.equals("ID: " + FAQ)).takeWhile(linea -> !linea.isBlank())
                .map(linea -> linea.split(": ", 2)).filter(par -> par.length == 2)
                .collect(java.util.stream.Collectors.toMap(par -> par[0], par -> par[1]));
        var doc = new DocumentoFaq(FAQ, campos.get("Pregunta"), campos.get("Respuesta"), campos.get("Condiciones"),
                List.of(campos.get("Preguntas alternativas").split(" \\| ")),
                List.of(campos.get("Palabras clave").split(", ")), List.of(plazo.id()),
                "returns", "elegibilidad", "general", null, "return_timeframe", "es", false, FECHA,
                "activo", campos.get("Respuesta").length());
        var fila = new FilaFaq(FAQ, doc.pregunta(), doc.categoria(), doc.subcategoria(), doc.alcance(),
                null, FECHA, doc.tamano(), doc.estado(), false);
        when(faqs.consultar(any())).thenReturn(ResultadoCatalogo.catalogo(new PaginaFaqs(List.of(fila), 1, 1, 25)));
        when(faqs.leer(FAQ)).thenReturn(new LecturaFaq.Ok(doc));
        return new ResultadoFuente(1, 0.0311, FAQ, ColeccionConocimiento.FAQ, FAQ, null, doc.pregunta(), null,
                doc.respuesta(), doc.condiciones(), doc.respuesta(), "faq", "returns", 1, "global", "es",
                FECHA, null, null, "activo", 0, false, new OrigenHibrido(8, 1));
    }

    private void prepararPedido(ClientePerfil ana) {
        var fecha = AHORA.atZone(ZONA).minusDays(10).toOffsetDateTime();
        var envio = new PedidoEnvio("WM-0016", "enviada", "envio", "Centro Envíos", "CE-1016", fecha,
                LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 16), null, new BigDecimal("99.00"), null, null);
        var linea = new LineaPedido("WM-FR-3101", "Ámbar de Mercado", "Bruma Perfumada", "236 ml", 1,
                new BigDecimal("329.00"), new BigDecimal("32.90"), new BigDecimal("296.10"));
        var total = linea.importe().add(envio.costoEnvio());
        var resumen = new PedidoResumen("WM-0016", "enviada", "ecommerce", "MX", "MXN", "envio", fecha,
                1L, "Ana", "Solís", ana.correo(), ana.telefono(), null, null, null, null, null, null, null, null, "MX",
                linea.precioUnitario(), linea.descuento(), envio.costoEnvio(), total, "NUBES15", "pagado",
                envio.paqueteria(), envio.numeroGuia(), envio.fechaEnvio(), envio.fechaEntregaEstimada(), null,
                0L, 0L, BigDecimal.ZERO);
        var pago = new PagoPedido("tarjeta", "capturado", total, "AUT-2016", fecha);
        var detalle = new PedidoPantalla(resumen, List.of(linea), List.of(pago), envio, List.of());
        when(pedidos.detalleDeCliente("WM-0016", 1)).thenReturn(Optional.of(detalle));
        when(pedidos.listarDeCliente(1)).thenReturn(List.of(new PedidoListado("WM-0016", "enviada",
                "ecommerce", "envio", fecha, "MXN", total, 0L, 0L)));
    }

    void fuentes(ModelAndView vista) {
        var resultados = PresentadorFuentes.presentar(List.of(pregunta), List.of(plazo), HIBRIDA,
                CriterioOrden.RELEVANCIA, CriterioOrden.RELEVANCIA, 1, 1);
        vista.addObject("consulta", "plazo de devolución").addObject("modalidades", TipoBusqueda.values())
                .addObject("tipo", HIBRIDA).addObject("ordenFaqs", CriterioOrden.RELEVANCIA)
                .addObject("ordenPoliticas", CriterioOrden.RELEVANCIA)
                .addObject("faqs", resultados.faqs()).addObject("politicas", resultados.politicas());
    }

    private void prepararHistorial() {
        var inicio = AHORA.minus(Duration.ofDays(1));
        var resumen = new ResumenConversacion(HISTORIAL, "Retraso del pedido WM-0016", inicio, OPERADOR);
        var turno = respuesta(PEDIDO, "El pedido sigue en tránsito con Centro Envíos, guía CE-1016. "
                + "La entrega estimada era el 16 de diciembre. Ya puedes reportar el retraso a atención a clientes.",
                retraso, inicio);
        when(historial.tamanoValido(0)).thenReturn(50);
        when(historial.listar(1, OrdenHistorial.desdeCodigo(null), 1, 50))
                .thenReturn(new PaginaConversaciones(List.of(resumen), 1, 50, 1, 1, false));
        when(historial.abrir(HISTORIAL, 1)).thenReturn(Optional.of(new HistorialService.LecturaConversacion(
                resumen, List.of(turno), List.of(rastro(turno, inicio)))));
    }

    private VistaTurno respuesta(String consulta, String texto, ResultadoFuente fuente, Instant hora) {
        var cita = VistaFuente.desde(fuente, HIBRIDA);
        var frase = new VistaFrase(texto, true, cita.claveDom(), cita.etiquetaCita(), cita.fragmento(), false, null);
        var faqsVista = fuente == plazo ? List.of(VistaFuente.desde(pregunta, HIBRIDA)) : List.<VistaFuente>of();
        return new VistaTurno(EstadoRespuestaCopiloto.CON_FUENTES, consulta, HIBRIDA.etiqueta(), hora.toString(),
                FormateadorMarcaWellmart.formatearInstante(hora, ZONA), List.of(frase), List.of(), List.of(),
                null, null, texto + " [" + cita.etiquetaCita() + "]", List.of(cita), List.of(cita),
                List.of(cita), faqsVista);
    }

    private static VistaRastro rastro(VistaTurno turno, Instant hora) {
        var citas = turno.citas().stream().map(f ->
                new VistaFuenteRastro(f.id(), f.etiquetaCita(), "policy", 1, 1)).toList();
        return new VistaRastro("turno-demo", List.of(
                new VistaPaso("knowledge_search", hora, EstadoPaso.OK, "Búsqueda híbrida"),
                new VistaPaso("validity_check", hora.plusMillis(430), EstadoPaso.OK, "Fuente vigente"),
                new VistaPaso("answer", hora.plusMillis(850), EstadoPaso.OK, "Cita verificada")),
                citas, citas, List.of(), null, Duration.ofMillis(850), null);
    }

    private static VistaTurno aviso(String consulta, String mensaje) {
        return new VistaTurno(EstadoRespuestaCopiloto.SIN_INFORMACION, consulta, HIBRIDA.etiqueta(), AHORA.toString(),
                FormateadorMarcaWellmart.formatearInstante(AHORA, ZONA), List.of(), List.of(), List.of(),
                mensaje, null, "", List.of(), List.of(), List.of(), List.of());
    }

    void conversacion(ModelAndView vista, String pagina) {
        var turno = switch (pagina) {
            case "home", "home-sin-cliente" -> respuesta(PREGUNTA + (pagina.equals("home")
                    ? " Prefiero devolver en tienda." : ""), "Sí, aún estás dentro del plazo. "
                    + "Los 30 días naturales cuentan desde la recepción. Han pasado 21. "
                    + "Para confirmar la devolución hay que revisar el motivo y el estado del producto.", plazo, AHORA);
            case "home-escalamiento" -> respuesta("Mi pedido WM-0016 se retrasó. Quiero hablar con un supervisor.",
                    "La entrega estimada ya venció. Solicita un rastreo prioritario a Centro Envíos.", retraso, AHORA)
                    .conAvisoEscalamiento(new VistaAvisoEscalamiento("La clienta solicita hablar con un supervisor",
                            "Atención a clientes", "Abrir un folio de rastreo para WM-0016."));
            case "home-abstencion" -> aviso("¿Cuándo llegará exactamente mi pedido WM-0016?",
                    "La guía no confirma una nueva fecha de entrega.");
            case "home-acceso-pedidos" -> aviso("Muéstrame el pedido WM-0002.",
                    RespuestaCopiloto.AVISO_PRIVACIDAD_PEDIDOS);
            case "home-actividad-cancelado" -> aviso(PEDIDO, "Pregunta cancelada");
            default -> aviso(PEDIDO, "");
        };
        if (pagina.equals("home")) {
            turno = turno.conPropuestaMemoria(new VistaPropuestaMemoria("turno-demo", "return_preference",
                    "Cómo prefiere devolver", "Prefiere devolver en tienda.", null));
            vista.addObject("rastros", List.of(rastro(turno, AHORA)));
        }
        if (vista.getModel().get("clienteSeleccionado") != null) {
            var memoria = new VistaMemoriaCliente(TipoMemoria.RESUMEN, "Resumen", "Consultó el retraso de WM-0016.",
                    "2026-12-17T18:05:00Z", "17 dic 2026, 12:05", OPERADOR, "2027-12-17", "17 dic 2027");
            vista.addObject("memoriasCliente", VistaPanelMemorias.de(List.of(memoria)));
        }
        vista.addObject("zonaHoraria", ZONA).addObject("conversacionActivaId", "conversacion-demo")
                .addObject("turnos", List.of(turno)).addObject("vista", turno).addObject("envioId", "envio-demo");
    }
}

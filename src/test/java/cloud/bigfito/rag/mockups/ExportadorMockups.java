package cloud.bigfito.rag.mockups;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Locale;

import cloud.bigfito.rag.config.busqueda.BusquedaProperties;
import cloud.bigfito.rag.controller.acceso.LoginController;
import cloud.bigfito.rag.controller.catalogo.FaqsController;
import cloud.bigfito.rag.controller.catalogo.PoliticasController;
import cloud.bigfito.rag.controller.cliente.ClienteController;
import cloud.bigfito.rag.controller.conversacion.ConversacionController;
import cloud.bigfito.rag.controller.fuentes.FuentesController;
import cloud.bigfito.rag.controller.historial.HistorialController;
import cloud.bigfito.rag.controller.pedido.PedidoController;
import cloud.bigfito.rag.service.busqueda.BusquedaConocimientoService;
import cloud.bigfito.rag.service.copiloto.CopilotoService;
import cloud.bigfito.rag.service.pedido.PresentadorEstados;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jsoup.Jsoup;
import org.springframework.mock.web.MockServletContext;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static cloud.bigfito.rag.mockups.DatosDemo.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exportación explícita con MVC aislado, sin iniciar Spring Boot ni sus conexiones. */
public final class ExportadorMockups {
    record Pantalla(String grupo, String nombre, String titulo, String ruta) {
        public String archivo() { return nombre + ".html"; }
    }

    private static Pantalla actividad(String estado, String titulo) {
        return new Pantalla("Actividad del agente", "home-actividad-" + estado, titulo, "/home");
    }

    static final List<Pantalla> PANTALLAS = List.of(
            new Pantalla("Conversación", "home", "Ana Solís · Fuentes, rastro y memoria", "/home"),
            new Pantalla("Conversación", "home-sin-cliente", "Sin cliente · Compra y recepción", "/home"),
            new Pantalla("Conversación", "home-escalamiento", "Escalamiento por retraso", "/home"),
            new Pantalla("Conversación", "home-abstencion", "Información insuficiente", "/home"),
            new Pantalla("Conversación", "home-acceso-pedidos", "Acceso a un pedido ajeno", "/home"),
            actividad("trabajando", "Trabajando"),
            actividad("expandido", "Pasos del turno"),
            actividad("fallida", "Actividad fallida"),
            actividad("cancelado", "Pregunta cancelada"),
            actividad("reconectando", "Reconectando"),
            new Pantalla("Clientes", "pedidos", "Pedidos de Ana Solís", "/pedidos"),
            new Pantalla("Clientes", "pedido-detalle", "Pedido WM-0016", "/pedidos/WM-0016"),
            new Pantalla("Clientes", "historial", "Historial de conversaciones", "/historial"),
            new Pantalla("Clientes", "historial-detalle", "Conversación anterior", "/historial/" + HISTORIAL),
            new Pantalla("Conocimiento", "fuentes", "Fuentes · Búsqueda híbrida", "/fuentes"),
            new Pantalla("Conocimiento", "faqs", "Preguntas frecuentes", "/faqs"),
            new Pantalla("Conocimiento", "faq-detalle", "FAQ-DEVO-001", "/faqs/FAQ-DEVO-001"),
            new Pantalla("Conocimiento", "politicas", "Políticas", "/politicas"),
            new Pantalla("Conocimiento", "politica-detalle", "POL-DEVO-001", "/politicas/POL-DEVO-001"),
            new Pantalla("Acceso y errores", "login", "Inicio de sesión", "/login"),
            new Pantalla("Acceso y errores", "login-error", "Credenciales incorrectas", "/login?error=1"),
            new Pantalla("Acceso y errores", "login-bloqueado", "Cuenta bloqueada", "/login?locked=1"),
            new Pantalla("Acceso y errores", "error", "Error controlado", "/error"));

    /** Ejecuta el perfil exportar-mockups desde la raíz del repositorio. */
    public static void main(String[] args) throws Exception {
        try (var contexto = new StaticWebApplicationContext()) {
            contexto.setServletContext(new MockServletContext());
            contexto.refresh();
            var mvc = configurar(contexto, new DatosDemo());
            var salida = new CatalogoEstatico();
            for (var pantalla : PANTALLAS) {
                boolean identificada = !pantalla.nombre().equals("home-sin-cliente");
                String panel = pantalla.ruta().equals("/home")
                        ? renderizar(mvc, "/historial/panel", "panel", identificada) : "";
                salida.agregar(pantalla, renderizar(mvc, pantalla.ruta(), pantalla.nombre(), identificada), panel);
            }
            salida.publicar(renderizar(mvc, "/index", "index", false));
            System.out.println("Catálogo validado con " + PANTALLAS.size() + " vistas y un índice.");
        }
    }

    private static String renderizar(MockMvc mvc, String ruta, String pagina, boolean identificada) throws Exception {
        var solicitud = get(ruta).locale(Locale.forLanguageTag("es-MX")).requestAttr("paginaDemo", pagina);
        if (identificada) solicitud.sessionAttr(ClienteController.CLIENTE_SESION, 1L);
        String html = mvc.perform(solicitud).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        if (!ruta.equals("/historial/panel")) {
            validarEstilos(pagina, html);
        }
        return html;
    }

    /** El índice usa rutas relativas y las vistas MVC usan rutas desde la raíz. */
    private static void validarEstilos(String pagina, String html) {
        var hojas = Jsoup.parse(html).select("link[rel=stylesheet]").eachAttr("href").stream()
                .map(href -> href.replaceFirst("^/", "")).toList();
        var esperadas = new java.util.ArrayList<>(List.of("css/wellmart.css", "css/base.css"));
        if (pagina.startsWith("home")) {
            esperadas.add("css/conversacion.css");
        } else if (pagina.startsWith("login")) {
            esperadas.add("css/acceso.css");
        } else if (!pagina.equals("index")) {
            if (pagina.startsWith("historial")) esperadas.add("css/conversacion.css");
            esperadas.add("css/paginas.css");
            if (pagina.startsWith("pedido")) esperadas.add("css/pedido.css");
        }
        if (!hojas.equals(esperadas)) {
            throw new IllegalStateException("Hojas de estilo inesperadas en " + pagina + ": " + hojas);
        }
    }

    private static MockMvc configurar(StaticWebApplicationContext contexto, DatosDemo datos) {
        var plantillas = new ClassLoaderTemplateResolver();
        plantillas.setPrefix("templates/");
        plantillas.setSuffix(".html");
        plantillas.setCharacterEncoding("UTF-8");
        var motor = new SpringTemplateEngine();
        motor.setTemplateResolver(plantillas);
        var vistas = new ThymeleafViewResolver();
        vistas.setTemplateEngine(motor);
        vistas.setCharacterEncoding("UTF-8");
        var estados = new PresentadorEstados();
        return MockMvcBuilders.standaloneSetup(
                new LoginController(contexto.getBeanProvider(java.time.ZoneId.class)),
                new ConversacionController(mock(CopilotoService.class), datos.clientes, estados, ZONA),
                new FuentesController(mock(BusquedaConocimientoService.class), mock(BusquedaProperties.class)),
                new PedidoController(datos.clientes, datos.pedidos, estados, ZONA),
                new HistorialController(datos.historial, datos.clientes, ZONA),
                new FaqsController(datos.faqs),
                new PoliticasController(datos.politicas, Clock.fixed(AHORA, ZONA)),
                new VistasAuxiliares())
                .setViewResolvers(vistas).addInterceptors(new ModeloDemo(datos)).build();
    }

    @Controller
    static class VistasAuxiliares {
        @GetMapping("/index")
        ModelAndView indice() {
            var grupos = new java.util.LinkedHashMap<String, List<Pantalla>>();
            for (var pantalla : PANTALLAS) {
                grupos.computeIfAbsent(pantalla.grupo(), k -> new java.util.ArrayList<>()).add(pantalla);
            }
            return new ModelAndView("mockups/indice").addObject("grupos", grupos)
                    .addObject("cantidad", PANTALLAS.size());
        }

        @GetMapping("/error")
        String error() { return "error"; }
    }

    private record ModeloDemo(DatosDemo datos) implements HandlerInterceptor {
        @Override
        public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler,
                               ModelAndView vista) {
            String pagina = (String) request.getAttribute("paginaDemo");
            vista.addObject("operadorNombre", "Operador Demo").addObject("operadorIniciales", "OD")
                    .addObject("operadorUsuario", OPERADOR).addObject("anioActual", 2026);
            if (pagina.startsWith("home")) datos.conversacion(vista, pagina);
            if (pagina.equals("fuentes")) {
                // RF-58 redirige a FAQs. Solo la exportación recupera la plantilla con un listado fijo.
                if (!"redirect:/faqs".equals(vista.getViewName())) {
                    throw new IllegalStateException("Revisar el contrato de /fuentes");
                }
                vista.setViewName("fuentes");
                datos.fuentes(vista);
            }
        }
    }
}

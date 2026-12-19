package cloud.bigfito.rag.mockups;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import tools.jackson.databind.json.JsonMapper;

import static cloud.bigfito.rag.mockups.ExportadorMockups.*;

/** Convierte las vistas ya renderizadas en una colección navegable mediante file://. */
final class CatalogoEstatico {
    private static final Path DESTINO = Path.of("target", "mockups-v2");
    private static final Path ESTATICOS = Path.of("src/main/resources/static");
    private static final String ADAPTADOR = "js/mockups-estatico.js";
    private static final Set<String> DIRECTORIOS = Set.of("assets", "css", "js", "fragments", "capturas");
    private static final Pattern URL_CSS = Pattern.compile("url\\(['\"]?([^)'\"\\s]+)");
    private static final Pattern PROHIBIDO = Pattern.compile(
            "(?i)_csrf|localhost|\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b|file:/|[a-z]:[\\\\/](?:Users|02 - programming)"
            + "|mongodb(?:\\+srv)?://|jdbc:|sk-[\\w-]{20,}|AKIA[A-Z0-9]{16}|BEGIN .*PRIVATE KEY"
            + "|\\bBearer\\s+\\S+|\\bfetch\\s*\\(|localStorage|sessionStorage|document\\.cookie");
    private final Map<String, Document> paginas = new LinkedHashMap<>();
    private final Map<String, String> rutas = new HashMap<>();
    private final Map<String, String> iconos = new HashMap<>();

    CatalogoEstatico() throws IOException {
        for (var pantalla : PANTALLAS) rutas.putIfAbsent(pantalla.ruta(), pantalla.archivo());
        rutas.put("/historial/panel", "historial.html");
        // iconos.js incluye también los trazos de menú y envío que no tienen un SVG aparte.
        String js = Files.readString(ESTATICOS.resolve("js/iconos.js"));
        var mapa = JsonMapper.builder().build().readTree(js.substring(js.indexOf('{'), js.lastIndexOf('}') + 1));
        mapa.properties().forEach(e -> iconos.put(e.getKey(), e.getValue().asString()));
    }

    void agregar(Pantalla pantalla, String html, String panel) {
        Document doc = Jsoup.parse(html);
        if (!panel.isEmpty()) {
            doc.expectFirst("#panel-historial").html(panel);
            doc.select("#historial-estado, noscript").remove();
            doc.select(".chat-avatar-operador").forEach(avatar -> avatar.text("OD"));
            if (pantalla.nombre().startsWith("home-actividad-")) actividad(doc, pantalla.nombre());
        }
        preparar(doc);
        paginas.put(pantalla.archivo(), doc);
    }

    private void preparar(Document doc) {
        doc.nodeStream(Comment.class).toList().forEach(Comment::remove);
        doc.select("script, input[name=_csrf], input[name=envioId]").remove();
        doc.select("[data-ejecuciones-url]").removeAttr("data-ejecuciones-url");
        doc.select("form[method=post]").attr("action", "#").attr("novalidate", "");
        doc.head().appendElement("script").attr("src", ADAPTADOR).attr("defer", "");
        for (String atributo : List.of("src", "href", "action")) {
            for (var nodo : doc.select("[" + atributo + "]")) {
                String valor = nodo.attr(atributo);
                if (valor.startsWith("/")) nodo.attr(atributo, relativa(valor));
            }
        }
        // El historial conserva las citas en el turno, sin el panel RF-66 de /home.
        for (var cita : doc.select("a[data-cite]")) {
            if (doc.getElementById("fuente-" + cita.attr("data-cite")) == null) {
                cita.attr("href", "#source-dialog");
            }
        }
        // La navegación pide help-circle, ausente en iconos.js. RF-66 ya usa este icono para FAQs.
        doc.select("[data-icon=help-circle]").attr("data-icon", "message-circle");
        for (var nodo : doc.select("[data-icon]")) {
            String nombre = nodo.attr("data-icon");
            String trazos = Objects.requireNonNull(iconos.get(nombre), "Icono desconocido " + nombre);
            nodo.prepend("<svg class=\"icon\" viewBox=\"0 0 24 24\" aria-hidden=\"true\" focusable=\"false\">"
                    + trazos + "</svg>");
        }
        doc.outputSettings().prettyPrint(false);
    }

    private String relativa(String valor) {
        if (valor.startsWith("/css/") || valor.startsWith("/assets/")) return valor.substring(1);
        String ruta = valor.split("[?#]", 2)[0];
        String destino = Objects.requireNonNull(rutas.get(ruta), "Ruta sin maqueta " + valor);
        return destino + (valor.contains("#") ? valor.substring(valor.indexOf('#')) : "");
    }

    /** Reproduce el DOM que chat.js completa al recibir AGENT_ACTIVITY, sin iniciar el canal. */
    private static void actividad(Document doc, String pagina) {
        if (pagina.endsWith("-cancelado")) return;
        doc.select("#thread-list .thread-item-status").remove();
        doc.select("#customer-query, #send-submit, #desconectar").attr("disabled", "");
        var bloque = doc.expectFirst("#actividad").removeAttr("hidden");
        boolean fallo = pagina.endsWith("-fallida");
        boolean expandida = fallo || pagina.endsWith("-expandido");
        boolean reconectando = pagina.endsWith("-reconectando");
        String titulo = reconectando ? "Reconectando…" : "El agente está trabajando…";
        bloque.expectFirst("#actividad-titulo").text(expandida ? "Actividad del agente" : titulo);
        bloque.attr("data-resumen", titulo);
        if (reconectando) {
            bloque.addClass("actividad-sin-canal");
            bloque.expectFirst("#actividad-nota").removeAttr("hidden").text(
                    "El turno continúa. Se muestran los últimos pasos recibidos. Podrás cancelar cuando vuelva la conexión.");
            bloque.expectFirst("#actividad-cancelar").attr("disabled", "");
        }
        var pasos = bloque.expectFirst("#actividad-pasos");
        if (expandida) {
            pasos.removeAttr("hidden");
            bloque.expectFirst("#actividad-vista").attr("aria-expanded", "true");
            bloque.expectFirst("#actividad-vista-texto").text("Ver menos");
        }
        paso(pasos, "COMPLETED", "circle-check", "Consulta del pedido", "Completada");
        if (fallo) paso(pasos, "FAILED", "alert-circle", "No se pudo consultar la memoria", "Fallida");
        paso(pasos, "RUNNING", "loader-2", "Redactando la respuesta", "En curso");
        paso(pasos, "PENDING", "clock", "Comprobación de vigencia", "Pendiente");
    }

    private static void paso(Element pasos, String estado, String icono, String texto, String etiqueta) {
        var fila = pasos.appendElement("li").addClass("actividad-paso").attr("data-estado", estado);
        fila.appendElement("span").attr("aria-hidden", "true").attr("data-icon", icono);
        fila.appendElement("span").text(texto);
        fila.appendElement("span").addClass("sr-only").text(etiqueta);
    }

    void publicar(String indice) throws IOException {
        var doc = Jsoup.parse(indice);
        preparar(doc);
        paginas.put("index.html", doc);
        validarEscenarios();
        Path adaptador = Path.of("src/test/resources/mockups/mockups-estatico.js");
        validarTexto(adaptador.toString(), Files.readString(adaptador));
        limpiar();
        for (String carpeta : List.of("assets", "css")) {
            try (var archivos = Files.walk(ESTATICOS.resolve(carpeta))) {
                for (Path archivo : archivos.filter(Files::isRegularFile).toList()) {
                    var destino = DESTINO.resolve(ESTATICOS.relativize(archivo));
                    Files.createDirectories(destino.getParent());
                    Files.copy(archivo, destino);
                }
            }
        }
        Files.createDirectories(DESTINO.resolve("js"));
        Files.copy(adaptador, DESTINO.resolve(ADAPTADOR));
        for (var pagina : paginas.entrySet()) {
            String html = pagina.getValue().outerHtml().replace("\r\n", "\n")
                    .replaceAll("(?m)[ \\t]+$", "").replaceAll("\\n{3,}", "\n\n").stripTrailing() + "\n";
            validarTexto(pagina.getKey(), html);
            Files.writeString(DESTINO.resolve(pagina.getKey()), html);
        }
        validar();
    }

    private void validarEscenarios() {
        for (var pantalla : PANTALLAS) {
            paginas.get("index.html").expectFirst("a[href=" + pantalla.archivo() + "]");
        }
        Document home = paginas.get("home.html");
        for (String selector : List.of(".cliente-nombre:contains(Ana Solís)", ".cliente-numero:contains(N.º 1)",
                ".cliente-contacto input:not([checked])", ".trail .trail-paso", ".memory-proposal",
                "#panel-historial a[href=historial-detalle.html]", "#panel-memoria .memory-item",
                ".fuentes-filtro input", "[data-citada=true] #fuente-POL-DEVO-001-2",
                "[data-citada=false] #fuente-FAQ-DEVO-001")) {
            home.expectFirst(selector);
        }
        Document anonima = paginas.get("home-sin-cliente.html");
        anonima.expectFirst("#client-form");
        if (!anonima.select(".cliente-activo, .memory-item, .memory-proposal, #datos-contacto").isEmpty()
                || anonima.text().contains("WM-0016")) {
            throw new IllegalStateException("Datos de cliente en la consulta anónima");
        }
        paginas.get("home-actividad-fallida.html").expectFirst("#actividad [data-estado=FAILED]");
        paginas.get("home-actividad-cancelado.html").expectFirst(".alert-title:contains(Pregunta cancelada)");
        paginas.get("home-escalamiento.html").expectFirst(".alert-title:contains(Este caso debe escalarse)");
        paginas.get("home-abstencion.html").expectFirst(".alert-title:contains(No tengo información suficiente)");
        paginas.get("home-acceso-pedidos.html").expectFirst(".alert-title:contains(Acceso a pedidos)");
    }

    private static void limpiar() throws IOException {
        Files.createDirectories(DESTINO);
        Path baseRepo = Path.of("").toRealPath();
        Path raiz = DESTINO.toRealPath();
        if (!raiz.equals(baseRepo.resolve(DESTINO)) || !raiz.startsWith(baseRepo.resolve("target"))) {
            throw new IOException("Directorio de mockups inesperado");
        }
        try (var entradas = Files.list(raiz)) {
            for (Path entrada : entradas.toList()) {
                String nombre = entrada.getFileName().toString();
                if (DIRECTORIOS.contains(nombre)) {
                    try (var arbol = Files.walk(entrada)) {
                        var archivos = arbol.sorted(Comparator.reverseOrder()).toList();
                        for (var archivo : archivos) {
                            if (!archivo.toRealPath().startsWith(raiz) || Files.isSymbolicLink(archivo)) {
                                throw new IOException("Ruta externa en " + archivo);
                            }
                        }
                        for (var archivo : archivos) Files.delete(archivo);
                    }
                } else if (nombre.endsWith(".html") || nombre.equals(".gitkeep")) {
                    Files.delete(entrada);
                }
            }
        }
    }

    private static void validarTexto(String archivo, String texto) {
        if (PROHIBIDO.matcher(texto).find()) throw new IllegalStateException("Contenido no permitido en " + archivo);
    }

    private void validar() throws IOException {
        for (String legado : List.of("capturas", "fragments", "inicio.html", "chat.html", "resultados.html",
                "conversacion.html", "cliente-identificado.html", "fuentes-consulta.html")) {
            if (Files.exists(DESTINO.resolve(legado))) throw new IOException("Archivo obsoleto " + legado);
        }
        for (var pagina : paginas.entrySet()) {
            for (String atributo : List.of("src", "href", "action")) {
                for (var nodo : pagina.getValue().select("[" + atributo + "]")) {
                    String valor = nodo.attr(atributo);
                    String[] partes = valor.split("#", 2);
                    String archivo = partes[0].isEmpty() ? pagina.getKey() : partes[0];
                    verificarArchivo(DESTINO, archivo);
                    if (partes.length == 2 && !partes[1].isEmpty()
                            && paginas.get(archivo).getElementById(partes[1]) == null) {
                        throw new IOException("Ancla rota en " + pagina.getKey() + " -> " + valor);
                    }
                }
            }
        }
        try (var hojas = Files.list(DESTINO.resolve("css"))) {
            for (Path hoja : hojas.toList()) {
                var url = URL_CSS.matcher(Files.readString(hoja));
                while (url.find()) verificarArchivo(hoja.getParent(), url.group(1));
            }
        }
    }

    private static void verificarArchivo(Path base, String referencia) throws IOException {
        Path archivo = base.resolve(referencia).normalize();
        if (!archivo.startsWith(DESTINO) || !Files.isRegularFile(archivo)) {
            throw new IOException("Recurso ausente o externo " + referencia);
        }
    }
}

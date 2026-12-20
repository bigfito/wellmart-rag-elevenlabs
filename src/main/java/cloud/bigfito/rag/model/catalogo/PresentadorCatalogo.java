package cloud.bigfito.rag.model.catalogo;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Arma la vista del catálogo y del detalle.
 * Los fragmentos {@code catalogo-*.html} leen estos registros para poder reutilizarlos en RF-61 y RF-62.
 */
public final class PresentadorCatalogo {

    private PresentadorCatalogo() {
    }

    public record Aviso(
            String clase,
            String rol,
            String icono,
            String titulo,
            String texto,
            String enlace,
            String enlaceTexto,
            String enlaceIcono
    ) {
    }

    public record CriteriosVista(
            String consulta,
            String consultaEnlace,
            TipoBusqueda tipo,
            OrdenCatalogo orden,
            DireccionCatalogo direccion,
            int tamano,
            int pagina,
            boolean buscando,
            boolean consultaVacia,
            boolean mostrarLimpiar,
            boolean direccionBloqueada,
            String ayuda,
            String hrefVolver
    ) {
    }

    public record Columna(
            String titulo,
            String clase,
            String orden,
            String direccion,
            boolean activa,
            String ariaSort,
            String icono,
            String etiqueta,
            String href
    ) {
    }

    public record FilaVisible(
            String lugar,
            String id,
            String pregunta,
            String fragmento,
            String origen,
            String notaTiempo,
            String categoria,
            String subcategoria,
            String alcance,
            String producto,
            String verificacion,
            String tamano,
            TextosFaq.Estado estado,
            String href
    ) {
    }

    public record NumeroPagina(int numero, String href) {
    }

    public record Paginacion(
            String resumen,
            Integer anterior,
            Integer siguiente,
            String hrefAnterior,
            String hrefSiguiente,
            List<NumeroPagina> numeros,
            int actual,
            boolean mostrarBotones
    ) {
        static Paginacion vacia() {
            return new Paginacion(null, null, null, null, null, List.of(), 1, false);
        }
    }

    public record Dato(String etiqueta, String valor, boolean mono) {
    }

    public record VistaListado(
            CriteriosVista criterios,
            String resumen,
            Aviso aviso,
            boolean mostrarTabla,
            boolean conLugar,
            List<Columna> columnas,
            List<FilaVisible> filas,
            Paginacion paginacion
    ) {
    }

    public record VistaDetalle(
            CriteriosVista criterios,
            boolean encontrado,
            String titulo,
            String tituloPestana,
            Aviso aviso,
            String id,
            TextosFaq.Estado estado,
            String pregunta,
            String respuesta,
            String condiciones,
            List<String> alternativas,
            List<String> palabrasClave,
            List<ReferenciaFuente> fuentes,
            List<Dato> ficha,
            boolean reintentar
    ) {
    }

    public static VistaListado listado(CriteriosCatalogo criterios, ResultadoCatalogo resultado) {
        if (resultado.fallo() == ResultadoCatalogo.Fallo.VECTORES) {
            return new VistaListado(
                    criterios(criterios),
                    Mensajes.texto("buscar.noDisponible"),
                    avisoVectores(criterios),
                    false,
                    false,
                    List.of(),
                    List.of(),
                    Paginacion.vacia()
            );
        }
        if (resultado.fallo() == ResultadoCatalogo.Fallo.DATOS) {
            return new VistaListado(
                    criterios(criterios),
                    Mensajes.texto("catalogo.sinDatos"),
                    avisoDatos(criterios),
                    false,
                    false,
                    List.of(),
                    List.of(),
                    Paginacion.vacia()
            );
        }
        if (resultado.busqueda() != null) {
            return deBusqueda(criterios, resultado.busqueda());
        }
        return deCatalogo(criterios, resultado.catalogo());
    }

    public static VistaDetalle detalle(CriteriosCatalogo criterios, LecturaFaq lectura, String id) {
        CriteriosVista vista = criterios(criterios);
        return switch (lectura) {
            case LecturaFaq.Invalido() -> error(vista, Mensajes.texto("catalogo.idInvalido"),
                    avisoInfo(Mensajes.texto("catalogo.errorId"), Mensajes.texto("catalogo.revisarEnlace")), null, false);
            case LecturaFaq.Ausente() -> error(vista, Mensajes.texto("catalogo.ausente"),
                    avisoInfo(Mensajes.texto("catalogo.errorAusente"), Mensajes.texto("catalogo.revisarId")), null, false);
            case LecturaFaq.Fallo() -> error(vista, Mensajes.texto("catalogo.detalle"), avisoFalloDetalle(criterios, id),
                    IdentificadorFaq.esValido(id) ? id : null, true);
            case LecturaFaq.Ok(var documento) -> encontrado(vista, documento);
        };
    }

    private static VistaListado deCatalogo(CriteriosCatalogo criterios, PaginaFaqs pagina) {
        long total = pagina.total();
        String resumen = Mensajes.texto(total == 1 ? "faq.una" : "faq.varias", total);
        List<FilaVisible> filas = pagina.filas().stream()
                .map(fila -> filaDe(criterios, pagina.pagina(), fila, null, null, null))
                .toList();
        return new VistaListado(
                criterios(criterios, pagina.pagina()),
                resumen,
                null,
                true,
                false,
                columnas(criterios, false),
                filas,
                paginacion(criterios, total, pagina.pagina(), pagina.tamano())
        );
    }

    private static VistaListado deBusqueda(CriteriosCatalogo criterios, List<FilaBusqueda> todas) {
        int total = todas.size();
        if (total == 0) {
            return new VistaListado(
                    criterios(criterios),
                    Mensajes.texto("buscar.cero"),
                    avisoSinResultados(criterios.consulta()),
                    false,
                    false,
                    List.of(),
                    List.of(),
                    Paginacion.vacia()
            );
        }
        int paginas = (int) Math.ceil(total / (double) criterios.tamano());
        int actual = Math.min(Math.max(criterios.pagina(), 1), paginas);
        int desde = (actual - 1) * criterios.tamano();
        List<FilaVisible> filas = todas.subList(desde, Math.min(total, desde + criterios.tamano())).stream()
                .map(fila -> filaDe(criterios, actual, fila.ficha(), Mensajes.texto("pagina.lugar", fila.lugar()), fila.fragmento(), fila.origen()))
                .toList();
        String resumen = Mensajes.texto(total == 1 ? "buscar.uno" : "buscar.varios", total,
                TextosFaq.nombreBusqueda(criterios.tipo()));
        return new VistaListado(
                criterios(criterios, actual),
                resumen,
                null,
                true,
                true,
                columnas(criterios, true),
                filas,
                paginacion(criterios, total, actual, criterios.tamano())
        );
    }

    private static FilaVisible filaDe(
            CriteriosCatalogo criterios, int pagina, FilaFaq fila, String lugar, String fragmento, String origen
    ) {
        String nota = lugar == null && Boolean.TRUE.equals(fila.sensibleAlTiempo()) ? Mensajes.texto("faq.nota") : null;
        String href = url("/faqs/" + fila.id(), criterios, criterios.tipo(), criterios.orden(),
                criterios.direccion(), criterios.tamano(), pagina);
        return new FilaVisible(
                lugar,
                fila.id(),
                fila.pregunta(),
                fragmento,
                origen,
                nota,
                TextosFaq.categoria(fila.categoria()),
                TextosFaq.texto(fila.subcategoria()),
                TextosFaq.alcance(fila.alcance(), fila.producto()),
                TextosFaq.texto(fila.producto()),
                TextosFaq.fecha(fila.verificacion()),
                TextosFaq.caracteres(fila.tamano()),
                TextosFaq.estado(fila.estado()),
                href
        );
    }

    private static Paginacion paginacion(CriteriosCatalogo criterios, long total, int actual, int tamano) {
        if (total <= 0) {
            return Paginacion.vacia();
        }
        int paginas = (int) Math.ceil(total / (double) tamano);
        int desde = (actual - 1) * tamano + 1;
        int hasta = (int) Math.min(total, (long) actual * tamano);
        List<NumeroPagina> numeros = new ArrayList<>();
        if (paginas > 1) {
            for (int n = 1; n <= paginas; n++) {
                numeros.add(new NumeroPagina(n, urlLista(criterios, criterios.tipo(), n)));
            }
        }
        return new Paginacion(
                Mensajes.texto("pagina.resumen", desde, hasta, total),
                actual > 1 ? actual - 1 : null,
                actual < paginas ? actual + 1 : null,
                actual > 1 ? urlLista(criterios, criterios.tipo(), actual - 1) : null,
                actual < paginas ? urlLista(criterios, criterios.tipo(), actual + 1) : null,
                List.copyOf(numeros),
                actual,
                paginas > 1
        );
    }

    private static List<Columna> columnas(CriteriosCatalogo criterios, boolean conLugar) {
        List<Columna> columnas = new ArrayList<>();
        if (conLugar) {
            columnas.add(new Columna(Mensajes.texto("campo.lugar"), "num", null, null, false, null, null, null, null));
        }
        columnas.add(ordenable(criterios, "id", Mensajes.texto("campo.id"), null));
        columnas.add(ordenable(criterios, "titulo", Mensajes.texto("campo.pregunta"), null));
        columnas.add(ordenable(criterios, "categoria", Mensajes.texto("campo.categoria"), null));
        columnas.add(new Columna(Mensajes.texto("campo.alcance"), null, null, null, false, null, null, null, null));
        columnas.add(ordenable(criterios, "verificacion", Mensajes.texto("campo.verificada"), null));
        columnas.add(ordenable(criterios, "tamano", Mensajes.texto("campo.tamano"), "num"));
        columnas.add(ordenable(criterios, "estado", Mensajes.texto("campo.estado"), null));
        return List.copyOf(columnas);
    }

    private static Columna ordenable(CriteriosCatalogo criterios, String codigo, String titulo, String clase) {
        boolean activa = criterios.orden().codigo().equals(codigo);
        boolean ascendente = criterios.direccion() == DireccionCatalogo.ASC;
        String siguiente = activa && ascendente ? "desc" : "asc";
        String aria = activa ? (ascendente ? "ascending" : "descending") : null;
        String icono = activa ? (ascendente ? "chevron-up" : "chevron-down") : null;
        String href = url("/faqs", criterios, criterios.tipo(),
                OrdenCatalogo.interpretar(codigo, true), DireccionCatalogo.interpretar(siguiente),
                criterios.tamano(), null);
        return new Columna(titulo, clase, codigo, siguiente, activa, aria, icono,
                Mensajes.texto("ordenar.por." + siguiente, titulo), href);
    }

    private static VistaDetalle encontrado(CriteriosVista criterios, DocumentoFaq documento) {
        String motivo = TextosFaq.motivoNoVigente(documento.estado());
        Aviso aviso = motivo == null ? null : new Aviso(
                "alert alert-warning", "status", "alert-triangle",
                Mensajes.texto("catalogo.noVigente"), motivo, null, null, null
        );
        return new VistaDetalle(
                criterios,
                true,
                documento.pregunta(),
                documento.id() + " | Wellmart ROC",
                aviso,
                documento.id(),
                TextosFaq.estado(documento.estado()),
                documento.pregunta(),
                TextosFaq.texto(documento.respuesta()),
                TextosFaq.texto(documento.condiciones()),
                documento.alternativas(),
                documento.palabrasClave(),
                ReferenciasFaq.interpretar(documento.fuentes(), documento.producto()),
                ficha(documento),
                false
        );
    }

    private static List<Dato> ficha(DocumentoFaq documento) {
        List<Dato> datos = new ArrayList<>();
        agregar(datos, Mensajes.texto("campo.categoria"), TextosFaq.categoria(documento.categoria()), false);
        agregar(datos, Mensajes.texto("campo.subcategoria"), TextosFaq.texto(documento.subcategoria()), false);
        agregar(datos, Mensajes.texto("campo.alcance"), TextosFaq.alcance(documento.alcance(), documento.producto()), false);
        agregar(datos, Mensajes.texto("campo.producto"), TextosFaq.texto(documento.producto()), false);
        agregar(datos, Mensajes.texto("campo.intencion"), TextosFaq.texto(documento.intencion()), true);
        agregar(datos, Mensajes.texto("campo.idioma"), TextosFaq.idioma(documento.idioma()), false);
        agregar(datos, Mensajes.texto("campo.cambia"), TextosFaq.siNo(documento.sensibleAlTiempo()), false);
        agregar(datos, Mensajes.texto("campo.ultimaVerificacion"), TextosFaq.fecha(documento.verificacion()), false);
        agregar(datos, Mensajes.texto("campo.estadoBase"), TextosFaq.texto(documento.estado()), true);
        agregar(datos, Mensajes.texto("campo.tamano"), TextosFaq.caracteres(documento.tamano()) + " " + Mensajes.texto("campo.caracteres"), false);
        return List.copyOf(datos);
    }

    private static void agregar(List<Dato> datos, String etiqueta, String valor, boolean mono) {
        if (valor != null && !valor.isBlank()) {
            datos.add(new Dato(etiqueta, valor, mono));
        }
    }

    private static VistaDetalle error(CriteriosVista criterios, String titulo, Aviso aviso, String id, boolean reintentar) {
        return new VistaDetalle(
                criterios, false, titulo, Mensajes.texto("faq.detalle"), aviso, id, null,
                null, null, null, List.of(), List.of(), List.of(), List.of(), reintentar
        );
    }

    private static CriteriosVista criterios(CriteriosCatalogo criterios) {
        return criterios(criterios, criterios.pagina());
    }

    private static CriteriosVista criterios(CriteriosCatalogo criterios, int pagina) {
        return new CriteriosVista(
                criterios.consulta(),
                criterios.buscando() ? criterios.consulta() : null,
                criterios.tipo(),
                criterios.orden(),
                criterios.direccion(),
                criterios.tamano(),
                pagina,
                criterios.buscando(),
                criterios.consultaVacia(),
                criterios.buscando(),
                criterios.buscando() && criterios.orden() == OrdenCatalogo.RELEVANCIA,
                TextosFaq.ayuda(criterios.tipo()),
                url("/faqs", criterios, criterios.tipo(), criterios.orden(), criterios.direccion(), criterios.tamano(), pagina)
        );
    }

    private static Aviso avisoVectores(CriteriosCatalogo criterios) {
        return new Aviso(
                "alert alert-warning", "status", "alert-triangle",
                Mensajes.texto("buscar.sinVectores"), Mensajes.texto("faq.errorVectores"),
                urlLista(criterios, TipoBusqueda.TEXTO, null), Mensajes.texto("buscar.usarTexto"), "search"
        );
    }

    private static Aviso avisoDatos(CriteriosCatalogo criterios) {
        String texto = criterios.buscando()
                ? Mensajes.texto("catalogo.reintentar")
                : Mensajes.texto("accion.repetir");
        return new Aviso(
                "alert alert-error", "alert", "alert-circle",
                Mensajes.texto("catalogo.error"), texto,
                urlLista(criterios, criterios.tipo(), criterios.pagina()), Mensajes.texto("accion.reintentar"), "refresh"
        );
    }

    private static Aviso avisoSinResultados(String consulta) {
        return new Aviso(
                "alert alert-info", "status", "info-circle",
                Mensajes.texto("faq.sinResultados", consulta),
                Mensajes.texto("buscar.sugerencia"),
                "/faqs", Mensajes.texto("faq.todas"), null
        );
    }

    private static Aviso avisoInfo(String titulo, String texto) {
        return new Aviso("alert alert-info", "status", "info-circle", titulo, texto, null, null, null);
    }

    private static Aviso avisoFalloDetalle(CriteriosCatalogo criterios, String id) {
        String enlace = IdentificadorFaq.esValido(id) ? urlDetalle(criterios, id) : urlLista(criterios, criterios.tipo(), criterios.pagina());
        return new Aviso(
                "alert alert-error", "alert", "alert-circle",
                Mensajes.texto("catalogo.errorDocumento"), Mensajes.texto("accion.repetir"),
                enlace, Mensajes.texto("accion.reintentar"), "refresh"
        );
    }

    private static String urlLista(CriteriosCatalogo criterios, TipoBusqueda tipo, Integer pagina) {
        return url("/faqs", criterios, tipo, criterios.orden(), criterios.direccion(), criterios.tamano(), pagina);
    }

    private static String urlDetalle(CriteriosCatalogo criterios, String id) {
        return url("/faqs/" + id, criterios, criterios.tipo(), criterios.orden(),
                criterios.direccion(), criterios.tamano(), criterios.pagina());
    }

    private static String url(
            String ruta,
            CriteriosCatalogo criterios,
            TipoBusqueda tipo,
            OrdenCatalogo orden,
            DireccionCatalogo direccion,
            int tamano,
            Integer pagina
    ) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(ruta);
        if (criterios.buscando()) {
            builder.queryParam("consulta", criterios.consulta());
        }
        builder.queryParam("tipo", tipo.codigo());
        builder.queryParam("orden", orden.codigo());
        builder.queryParam("direccion", direccion.codigo());
        builder.queryParam("tamano", tamano);
        if (pagina != null) {
            builder.queryParam("pagina", pagina);
        }
        // encode() deja el '+' literal y el contenedor lo lee como espacio. Se sustituye una sola vez.
        return builder.build().encode(StandardCharsets.UTF_8).toUriString().replace("+", "%2B");
    }
}

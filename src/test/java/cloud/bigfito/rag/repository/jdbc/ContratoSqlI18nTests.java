package cloud.bigfito.rag.repository.jdbc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.repository.pedido.PantallaPedidoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class ContratoSqlI18nTests {

    private static final Path ESQUEMA = Path.of("data-models/postgresql-model/01-esquema.sql");
    private static final Path MIGRACION = Path.of("data-models/postgresql-model/07-agregar-columnas-en.sql");
    private static final Path CONSULTAS = Path.of("data-models/postgresql-model/04-consultas-copiloto.sql");
    private static final Path VERIFICACION = Path.of("data-models/postgresql-model/05-verificar-datos.sql");
    private static final Set<String> VISTAS_MIGRADAS = Set.of(
            "v_detalle_orden", "v_devolucion", "v_orden_resumen", "v_precio_producto"
    );
    private static final Set<String> PALABRAS_SQL = Set.of(
            "SELECT", "FROM", "WHERE", "AS", "WITH", "WITHIN", "WITHIN GROUP", "ORDER", "BY", "GROUP",
            "ASC", "DESC", "LIMIT", "OFFSET", "DISTINCT", "ON", "AND", "OR", "NOT", "IN", "IS", "NULL",
            "TRUE", "FALSE", "CASE", "WHEN", "THEN", "ELSE", "END", "FILTER", "OVER", "PARTITION",
            "LEFT", "RIGHT", "INNER", "OUTER", "FULL", "JOIN", "LATERAL", "CROSS", "UNION", "ALL",
            "COALESCE", "NULLIF", "COUNT", "SUM", "MIN", "MAX", "AVG", "LOWER", "UPPER", "ROUND",
            "STRING_AGG", "CAST", "EXTRACT", "DATE", "TIME", "TIMESTAMP", "TIMESTAMPTZ", "TEXT",
            "INTEGER", "BIGINT", "NUMERIC", "BOOLEAN", "ILIKE", "LIKE", "BETWEEN", "CURRENT_DATE",
            "CURRENT_TIMESTAMP", "NOW", "ANY", "SOME", "EXISTS"
    );
    private static final Pattern INICIO_SELECT = Pattern.compile("\\bSELECT\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FROM_VISTA = Pattern.compile("\\bFROM\\s+(?:(?:retail\\.)?(v_\\w+))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEFINICION_VISTA = Pattern.compile(
            "VIEW\\s+(?:retail\\.)?(v_\\w+)\\s+WITH\\s*\\(security_invoker\\s*=\\s*false\\)\\s+AS\\s+SELECT\\s",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern ALIAS = Pattern.compile("(?i).*\\s+AS\\s+([a-zA-Z_]\\w*)$");
    private static final Pattern SIMPLE = Pattern.compile("(?:\\w+\\.)?(\\w+)");
    private static final Pattern ALIAS_FINAL = Pattern.compile("(?i)\\s+AS\\s+\\w+\\s*$");
    private static final Pattern IDENTIFICADOR = Pattern.compile("[a-zA-Z_]\\w*(?:\\.[a-zA-Z_]\\w*)?");
    private static final Pattern LITERAL = Pattern.compile("'(?:''|[^'])*'");

    @AfterEach
    void restaurarContexto() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void vistasContienenLasOnceColumnasEnYLaVerificacionDePrivilegios() throws Exception {
        Map<String, Set<String>> esperadas = Map.of(
                "v_detalle_orden", Set.of("nombre_en", "linea_en", "tamano_en"),
                "v_devolucion", Set.of("producto_en"),
                "v_orden_resumen", Set.of("pais_en", "envio_pais_en"),
                "v_precio_producto", Set.of("categoria_en", "pais_en", "nombre_en", "linea_en", "tamano_en")
        );
        String esquema = leer(ESQUEMA);
        String migracion = leer(MIGRACION);
        String verificacion = leer(VERIFICACION);

        for (String sql : List.of(esquema, migracion)) {
            Map<String, Set<String>> vistas = columnasExpuestasPorVista(sql);
            esperadas.forEach((vista, columnas) -> {
                assertThat(vistas.get(vista)).as("definición de %s", vista).isNotNull();
                assertThat(vistas.get(vista)).containsAll(columnas);
            });
        }
        esperadas.forEach((vista, columnas) -> columnas.forEach(columna ->
                assertThat(verificacion).contains("('" + vista + "', '" + columna + "')")
        ));
        assertThat(verificacion)
                .contains("wellmart_copilot sin escritura ni acceso a tablas base")
                .contains("'INSERT', 'UPDATE', 'DELETE', 'TRUNCATE', 'TRIGGER', 'REFERENCES'");
    }

    @Test
    void proyeccionesPantallaExistenEnEsquemaYMigracion() {
        for (Locale locale : List.of(Locale.forLanguageTag("es"), Locale.ENGLISH)) {
            ejecutarPantalla(locale);
        }
    }

    @Test
    void proyeccionesCopilotoExistenEnEsquemaYMigracion() {
        for (Locale locale : List.of(Locale.forLanguageTag("es"), Locale.ENGLISH)) {
            ejecutarCopiloto(locale);
        }
    }

    @Test
    void consultasSqlPreparadasExistenEnEsquemaYMigracion() throws Exception {
        List<Consulta> consultas = consultasDe(List.of(leer(CONSULTAS)));
        assertThat(consultas).isNotEmpty();
        consultas.forEach(this::comprobarConsultaEnAmbasDefiniciones);
    }

    @Test
    void migracionEsIdempotenteCompletaYSoloLectura() throws Exception {
        String sql = leer(MIGRACION);

        for (String codigo : List.of("MX", "CO", "PE", "CL", "AR", "ES", "PT")) {
            assertThat(sql).contains("WHEN '" + codigo + "'");
        }
        for (String categoria : List.of("Cuidado corporal", "Fragancia", "Hogar")) {
            assertThat(sql).contains("WHEN '" + categoria + "'");
        }
        Set<String> skus = new LinkedHashSet<>();
        Matcher skuMatcher = Pattern.compile("WHEN '(WM-(?:CC|FR|HG)-\\d{4})'").matcher(sql);
        while (skuMatcher.find()) {
            skus.add(skuMatcher.group(1));
        }
        assertThat(skus).hasSize(15);
        assertThat(contar(sql, "ADD COLUMN IF NOT EXISTS")).isEqualTo(5);
        assertThat(contarSentencias(sql, "CREATE OR REPLACE VIEW")).isEqualTo(4);
        assertThat(sql)
                .contains("ELSE nombre")
                .contains("ELSE linea")
                .contains("ELSE tamano")
                .doesNotContain("DROP SCHEMA", "DROP TABLE", "TRUNCATE");
        assertThat(sql).doesNotContainPattern("(?i)GRANT\\s+(INSERT|UPDATE|DELETE|TRUNCATE|TRIGGER|REFERENCES)");
        for (String vista : List.of(
                "v_cliente", "v_orden_resumen", "v_detalle_orden",
                "v_pago", "v_devolucion", "v_precio_producto"
        )) {
            assertThat(sql).contains("retail." + vista);
        }
        assertThat(sql).contains("GRANT SELECT ON");
    }

    @Test
    void validadorFallaSiSeEliminaNombreEnDeVistaPrecioProducto() throws Exception {
        String original = leer(ESQUEMA);
        String alterado = original.replace("    p.nombre_en,\n", "");
        Map<String, Set<String>> vistasOriginales = columnasExpuestasPorVista(original);
        Map<String, Set<String>> vistasAlteradas = columnasExpuestasPorVista(alterado);

        assertThat(vistasOriginales.get("v_precio_producto")).contains("nombre_en");
        assertThat(vistasAlteradas.get("v_precio_producto")).doesNotContain("nombre_en");
        assertThatThrownBy(() -> assertThat(vistasAlteradas.get("v_precio_producto")).contains("nombre_en"))
                .isInstanceOf(AssertionError.class);
    }

    private void ejecutarPantalla(Locale locale) {
        try {
            LocaleContextHolder.setLocale(locale);
            JdbcClient jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
            PantallaPedidoRepository repository = new PantallaPedidoRepository(jdbc);

            repository.resumenDeCliente("WM-0010", 1);
            repository.lineasDeCliente("WM-0010", 1);
            repository.devolucionesDeCliente("WM-0010", 1);

            List<Consulta> consultas = consultasDe(sqlCapturado(jdbc, 3));
            assertThat(consultas).hasSize(3);
            consultas.forEach(this::comprobarConsultaEnAmbasDefiniciones);
            if (Locale.ENGLISH.equals(locale)) {
                comprobarColumnasEn(consultas.get(0), "pais_en", "envio_pais_en");
                comprobarColumnasEn(consultas.get(1), "nombre_en", "linea_en", "tamano_en");
                comprobarColumnasEn(consultas.get(2), "producto_en");
            }
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    private void ejecutarCopiloto(Locale locale) {
        try {
            LocaleContextHolder.setLocale(locale);
            JdbcClient jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
            CopilotoPedidoRepository repository = new CopilotoPedidoRepository(jdbc);

            repository.pedidoPorFolio("WM-0010", 1);
            repository.lineasPorFolio("WM-0010", 1);
            repository.devolucionesPorFolio("WM-0010", 1);
            repository.precioPorSkuYPais("WM-CC-2401", "MX");
            repository.catalogoPorPais("MX");

            List<Consulta> consultas = consultasDe(sqlCapturado(jdbc, 5));
            assertThat(consultas).hasSize(5);
            consultas.forEach(this::comprobarConsultaEnAmbasDefiniciones);
            if (Locale.ENGLISH.equals(locale)) {
                comprobarColumnasEn(consultas.get(0), "pais_en");
                comprobarColumnasEn(consultas.get(1), "nombre_en", "linea_en", "tamano_en");
                comprobarColumnasEn(consultas.get(2), "producto_en");
                comprobarColumnasEn(consultas.get(3), "nombre_en", "linea_en", "tamano_en", "categoria_en", "pais_en");
                comprobarColumnasEn(consultas.get(4), "nombre_en", "linea_en", "tamano_en", "categoria_en");
            }
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    private void comprobarColumnasEn(Consulta consulta, String... esperadas) {
        assertThat(consulta.columnas()).contains(esperadas);
        comprobarConsultaEnAmbasDefiniciones(consulta);
    }

    private void comprobarConsultaEnAmbasDefiniciones(Consulta consulta) {
        if (!VISTAS_MIGRADAS.contains(consulta.vista())) {
            return;
        }
        for (Path archivo : List.of(ESQUEMA, MIGRACION)) {
            try {
                Map<String, Set<String>> vistas = columnasExpuestasPorVista(leer(archivo));
                assertThat(vistas.get(consulta.vista()))
                        .as("vista %s en %s", consulta.vista(), archivo)
                        .isNotNull()
                        .containsAll(consulta.columnas());
            } catch (Exception ex) {
                throw new AssertionError("No se pudo comprobar " + consulta.vista() + " en " + archivo, ex);
            }
        }
    }

    /** Extrae los nombres expuestos por cada CREATE [OR REPLACE] VIEW. */
    private static Map<String, Set<String>> columnasExpuestasPorVista(String sql) {
        Map<String, Set<String>> vistas = new LinkedHashMap<>();
        Matcher matcher = DEFINICION_VISTA.matcher(sql);
        while (matcher.find()) {
            UbicacionFrom from = buscarFromPrincipal(sql, matcher.end());
            String proyeccion = sql.substring(matcher.end(), from.inicio());
            Set<String> columnas = new LinkedHashSet<>();
            for (String expresion : dividirProyeccion(proyeccion)) {
                String limpia = expresion.trim();
                Matcher alias = ALIAS.matcher(limpia);
                if (alias.matches()) {
                    columnas.add(alias.group(1));
                    continue;
                }
                Matcher simple = SIMPLE.matcher(limpia);
                if (simple.matches()) {
                    columnas.add(simple.group(1));
                }
            }
            vistas.put(matcher.group(1), columnas);
        }
        return vistas;
    }

    /** Extrae las columnas fuente de cada SELECT, ignorando alias, funciones y literales. */
    private static Set<String> columnasReferenciadasEnSelect(String proyeccion) {
        Set<String> columnas = new LinkedHashSet<>();
        for (String expresion : dividirProyeccion(proyeccion)) {
            String sinAlias = ALIAS_FINAL.matcher(expresion).replaceAll("");
            String sinLiterales = LITERAL.matcher(sinAlias).replaceAll(" ");
            Matcher identificador = IDENTIFICADOR.matcher(sinLiterales);
            while (identificador.find()) {
                String candidato = identificador.group();
                if (!PALABRAS_SQL.contains(candidato.toUpperCase(Locale.ROOT))) {
                    columnas.add(candidato);
                }
            }
        }
        return columnas;
    }

    private static List<Consulta> consultasDe(List<String> textos) {
        List<Consulta> consultas = new ArrayList<>();
        for (String texto : textos) {
            Matcher select = INICIO_SELECT.matcher(texto);
            while (select.find()) {
                UbicacionFrom from = buscarFromPrincipal(texto, select.end());
                String proyeccion = texto.substring(select.end(), from.inicio());
                consultas.add(new Consulta(columnasReferenciadasEnSelect(proyeccion), from.vista()));
            }
        }
        return consultas;
    }

    /** Localiza el FROM principal sin confundirlo con el FROM de una subconsulta. */
    private static UbicacionFrom buscarFromPrincipal(String sql, int inicio) {
        Matcher from = FROM_VISTA.matcher(sql).region(inicio, sql.length());
        while (from.find()) {
            if (profundidad(sql, inicio, from.start()) == 0) {
                return new UbicacionFrom(from.group(1), from.start());
            }
        }
        throw new IllegalArgumentException("No se encontró FROM principal en el SELECT");
    }

    private static int profundidad(String sql, int inicio, int fin) {
        int nivel = 0;
        boolean literal = false;
        for (int i = inicio; i < fin; i++) {
            char caracter = sql.charAt(i);
            if (caracter == '\'') {
                if (literal && i + 1 < fin && sql.charAt(i + 1) == '\'') {
                    i++;
                    continue;
                }
                literal = !literal;
                continue;
            }
            if (literal) {
                continue;
            }
            if (caracter == '(') {
                nivel++;
            } else if (caracter == ')') {
                nivel--;
            }
        }
        return nivel;
    }

    private static List<String> dividirProyeccion(String proyeccion) {
        List<String> expresiones = new ArrayList<>();
        int nivel = 0;
        int inicio = 0;
        boolean literal = false;
        for (int i = 0; i <= proyeccion.length(); i++) {
            char caracter = i == proyeccion.length() ? ',' : proyeccion.charAt(i);
            if (caracter == '\'') {
                if (literal && i + 1 < proyeccion.length() && proyeccion.charAt(i + 1) == '\'') {
                    i++;
                    continue;
                }
                literal = !literal;
                continue;
            }
            if (literal) {
                continue;
            }
            if (caracter == '(') {
                nivel++;
            } else if (caracter == ')') {
                nivel--;
            } else if (caracter == ',' && nivel == 0) {
                expresiones.add(proyeccion.substring(inicio, i));
                inicio = i + 1;
            }
        }
        return expresiones;
    }

    private static List<String> sqlCapturado(JdbcClient jdbc, int llamadas) {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(llamadas)).sql(captor.capture());
        return captor.getAllValues();
    }

    private static String leer(Path archivo) throws Exception {
        return Files.readString(archivo, StandardCharsets.UTF_8);
    }

    private static int contar(String texto, String fragmento) {
        return texto.split(Pattern.quote(fragmento), -1).length - 1;
    }

    private static int contarSentencias(String texto, String sentencia) {
        Matcher matcher = Pattern.compile("(?m)^" + Pattern.quote(sentencia)).matcher(texto);
        int total = 0;
        while (matcher.find()) {
            total++;
        }
        return total;
    }

    private record Consulta(Set<String> columnas, String vista) {
    }

    private record UbicacionFrom(String vista, int inicio) {
    }
}

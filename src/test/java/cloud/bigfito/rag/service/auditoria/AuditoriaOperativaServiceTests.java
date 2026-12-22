package cloud.bigfito.rag.service.auditoria;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class AuditoriaOperativaServiceTests {

    private final AuditoriaOperativaService auditoria = new AuditoriaOperativaService();
    private final ListAppender<ILoggingEvent> registros = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(AuditoriaOperativaService.NOMBRE_LOGGER);
    private Level nivelPrevio;

    @BeforeEach
    void preparar() {
        MDC.clear();
        nivelPrevio = logger.getLevel();
        logger.setLevel(Level.INFO);
        registros.start();
        logger.addAppender(registros);
    }

    @AfterEach
    void limpiar() {
        logger.detachAppender(registros);
        logger.setLevel(nivelPrevio);
        MDC.clear();
    }

    @Test
    void escribeElFormatoDelContratoConElContextoDelMdc() {
        contexto();

        auditoria.registrar(EventoAuditoria.PEDIDO_DETALLE_CONSULTADO, ResultadoAuditoria.OK, Map.of("folio", "WM-0017"));

        assertThat(linea()).isEqualTo("evento=PEDIDO_DETALLE_CONSULTADO categoria=PEDIDOS resultado=OK "
                + "operador=maria.lopez reqId=a1b2c3d4 sessionHash=9f8e7d6c5b4a clienteId=2 "
                + "conversacionId=conv-123 folio=WM-0017");
        assertThat(registros.list.getFirst().getLevel()).isEqualTo(Level.INFO);
        assertThat(registros.list.getFirst().getLoggerName()).isEqualTo("wellmart.auditoria");
    }

    @Test
    void sinContextoUsaGuiones() {
        auditoria.registrar(EventoAuditoria.LOGOUT_OK, ResultadoAuditoria.OK);

        assertThat(linea()).isEqualTo("evento=LOGOUT_OK categoria=ACCESO resultado=OK operador=- reqId=- "
                + "sessionHash=- clienteId=- conversacionId=-");
    }

    @Test
    void ordenaLosAtributosAlfabeticamente() {
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("resultados", 3);
        atributos.put("campo", "correo");
        atributos.put("estado", "UNICO");

        auditoria.registrar(EventoAuditoria.CLIENTE_BUSCADO, ResultadoAuditoria.OK, atributos);

        assertThat(linea()).endsWith(" campo=correo estado=UNICO resultados=3");
    }

    @Test
    void losAtributosSustituyenAlContextoQueElEventoAcabaDeCambiar() {
        contexto();

        auditoria.registrar(EventoAuditoria.CLIENTE_SELECCIONADO, ResultadoAuditoria.OK,
                Map.of("clienteId", 7L, "conversacionId", "conv-9", "operador", "ines.molinari"));

        assertThat(linea()).contains("operador=ines.molinari ", " clienteId=7 ", "conversacionId=conv-9")
                .doesNotContain("maria.lopez", "conv-123").containsOnlyOnce("clienteId=");
    }

    @Test
    void registraConUnOperadorExplicito() {
        MdcAuditoria.actualizarOperador("maria.lopez");

        auditoria.registrarConOperador("raul.ceballos", EventoAuditoria.LOGIN_FAIL, ResultadoAuditoria.RECHAZADO,
                Map.of("operador", "otro", "ip", SanitizadorAuditoria.ofuscarIp("192.168.100.200")));
        auditoria.registrarConOperador("ana@correo.demo", EventoAuditoria.LOGIN_FAIL, ResultadoAuditoria.RECHAZADO, null);
        auditoria.registrarConOperador(null, EventoAuditoria.LOGIN_FAIL, ResultadoAuditoria.RECHAZADO, Map.of());

        assertThat(lineas().get(0)).contains("operador=raul.ceballos ", " ip=192.168.100.200");
        assertThat(lineas().get(1)).contains("operador=[REDACTADO] ");
        assertThat(lineas().get(2)).contains("operador=- ");
    }

    @Test
    void redactaDatosPersonalesYNoPermiteInyectarLineas() {
        MDC.put(MdcAuditoria.OPERADOR, "x\r\nevento=LOGIN_OK");
        Map<String, Object> atributos = new LinkedHashMap<>();
        atributos.put("motivo", "ana.solis@correo.demo");
        atributos.put("referencia", "Bearer abc");
        atributos.put("contacto", "+525500010001");
        atributos.put("folio", "WM-1\r\nevento=LOGIN_OK resultado=OK");

        auditoria.registrar(EventoAuditoria.TURNO_INICIADO, ResultadoAuditoria.OK, atributos);

        assertThat(registros.list).hasSize(1);
        assertThat(linea()).doesNotContain("\r", "\n", "ana.solis", "Bearer", "5500010001")
                .containsOnlyOnce("evento=").containsOnlyOnce("resultado=")
                .contains("motivo=[REDACTADO]", "referencia=[REDACTADO]", "contacto=[REDACTADO]");
    }

    @Test
    void descartaClavesProhibidasYReservadasSinMostrarSuValor() {
        Map<String, Object> atributos = new HashMap<>();
        atributos.put("nombre", "Ana");
        atributos.put("accessToken", "abc");
        atributos.put("evento", "LOGIN_OK");
        atributos.put("clave mala", "z");
        atributos.put(null, "z");
        atributos.put("folio", null);

        auditoria.registrar(EventoAuditoria.PEDIDOS_LISTADOS, ResultadoAuditoria.OK, atributos);

        assertThat(linea()).endsWith("conversacionId=- atributosOmitidos=5 folio=-").doesNotContain("Ana", "abc", "LOGIN_OK");
    }

    @Test
    void descartaHuellasDelContextoQueNoTienenLaFormaEsperada() {
        MDC.put(MdcAuditoria.SESSION_HASH, "JSESSIONID-REAL");
        MDC.put(MdcAuditoria.REQ_ID, "12345678");

        auditoria.registrar(EventoAuditoria.LOGIN_OK, ResultadoAuditoria.OK);

        assertThat(linea()).contains("reqId=12345678 sessionHash=- ");
    }

    @Test
    void unFalloAlFormatearNoLlegaAlNegocio() {
        Object ilegible = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("ana@correo.demo");
            }
        };
        assertThatCode(() -> {
            auditoria.registrar(EventoAuditoria.VOZ_TOOL_EJECUTADA, ResultadoAuditoria.ERROR, Map.of("herramienta", ilegible));
            auditoria.registrar(null, ResultadoAuditoria.OK);
            auditoria.registrar(EventoAuditoria.LOGIN_OK, null);
        }).doesNotThrowAnyException();

        assertThat(lineas()).singleElement().asString().endsWith("herramienta=[REDACTADO]");
    }

    @ParameterizedTest
    @EnumSource(EventoAuditoria.class)
    void cadaEventoDeclaraSuCategoria(EventoAuditoria evento) {
        auditoria.registrar(evento, ResultadoAuditoria.OK);
        assertThat(linea()).startsWith("evento=" + evento + " categoria=" + evento.categoria() + " resultado=OK ");
    }

    @Test
    void elContratoTieneTodosLosEventosEnSuCategoria() {
        Map<CategoriaAuditoria, Set<String>> porCategoria = Arrays.stream(EventoAuditoria.values()).collect(
                Collectors.groupingBy(EventoAuditoria::categoria, Collectors.mapping(Enum::name, Collectors.toSet())));

        assertThat(porCategoria).containsOnly(
                Map.entry(CategoriaAuditoria.ACCESO, Set.of("LOGIN_OK", "LOGIN_FAIL", "LOGIN_BLOQUEADO", "LOGOUT_OK",
                        "SESION_EXPIRADA", "ACCESO_NO_AUTENTICADO")),
                Map.entry(CategoriaAuditoria.IDIOMA, Set.of("IDIOMA_CAMBIADO")),
                Map.entry(CategoriaAuditoria.CLIENTE, Set.of("CLIENTE_BUSCADO", "CLIENTE_IDENTIFICADO",
                        "CLIENTE_SELECCIONADO", "CLIENTE_CAMBIADO", "CLIENTE_QUITADO")),
                Map.entry(CategoriaAuditoria.CONVERSACION, Set.of("AGENTE_CONECTADO",
                        "AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE", "AGENTE_DESCONECTADO", "TURNO_INICIADO",
                        "TURNO_CANCELADO", "TURNO_RECUPERADO")),
                Map.entry(CategoriaAuditoria.VOZ, Set.of("VOZ_SCRIBE_TOKEN", "VOZ_TTS_SINTETIZADO",
                        "VOZ_AGENTE_SESION_INICIADA", "VOZ_AGENTE_SESION_RECHAZADA", "VOZ_WEBHOOK_PROCESADO",
                        "VOZ_TOOL_EJECUTADA")),
                Map.entry(CategoriaAuditoria.MEMORIA, Set.of("MEMORIA_APROBADA", "MEMORIA_DESCARTADA", "MEMORIA_ELIMINADA")),
                Map.entry(CategoriaAuditoria.PEDIDOS, Set.of("PEDIDOS_LISTADOS", "PEDIDO_DETALLE_CONSULTADO")),
                Map.entry(CategoriaAuditoria.CATALOGOS, Set.of("CATALOGO_FAQ_CONSULTADO", "CATALOGO_POLITICA_CONSULTADA")),
                Map.entry(CategoriaAuditoria.HISTORIAL, Set.of("HISTORIAL_BUSCADO", "HISTORIAL_CONVERSACION_ABIERTA")));
        assertThat(ResultadoAuditoria.values()).extracting(Enum::name)
                .containsExactly("OK", "RECHAZADO", "BLOQUEADO", "ERROR");
    }

    private static void contexto() {
        MDC.put(MdcAuditoria.REQ_ID, "a1b2c3d4");
        MDC.put(MdcAuditoria.SESSION_HASH, "9f8e7d6c5b4a");
        MdcAuditoria.actualizarOperador("maria.lopez");
        MdcAuditoria.actualizarCliente(2L);
        MdcAuditoria.actualizarConversacion("conv-123");
    }

    private String linea() {
        assertThat(registros.list).hasSize(1);
        return lineas().getFirst();
    }

    private List<String> lineas() {
        return registros.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }
}

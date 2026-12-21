package cloud.bigfito.rag.service.voz;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.cliente.ClientePerfil;
import cloud.bigfito.rag.model.cliente.ExcepcionDatosCliente;
import cloud.bigfito.rag.model.pedido.LineaPedido;
import cloud.bigfito.rag.model.pedido.PedidoClienteLista;
import cloud.bigfito.rag.repository.copiloto.herramientas.CopilotoPedidoRepository;
import cloud.bigfito.rag.service.cliente.ClienteService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KeytermsClienteServiceTests {
    private static final Locale ES = Locale.forLanguageTag("es-MX");
    private static final long ID = 16L;
    private static final String FOLIO = "WM-0016";

    private final CopilotoPedidoRepository pedidos = mock(CopilotoPedidoRepository.class);
    private final ClienteService clientes = mock(ClienteService.class);
    private final KeytermsClienteService servicio = new KeytermsClienteService(pedidos, clientes);

    @Test
    void conservaOrdenYAcentosDeLosCatalogosSinConsultarDatosSiNoHayClienteORepositorio() {
        var es = servicio.obtenerKeyterms(null, ES);
        var en = servicio.obtenerKeyterms(null, Locale.US);

        assertThat(es).startsWith("Wellmart", "Wellmart ROC", "Círculo Aura", "Bonos Aura", "Río Guía")
                .contains("envíos", "devoluciones").doesNotContain("returns", "").doesNotHaveDuplicates();
        assertThat(en).startsWith("Wellmart", "Wellmart ROC", "Aura Circle", "Aura Credits", "Río Guía")
                .contains("shipping", "returns").doesNotContain("devoluciones", "").doesNotHaveDuplicates();
        assertThat(servicio.obtenerKeyterms(null, Locale.FRENCH)).isSameAs(es);
        assertThat(new KeytermsClienteService(null, clientes).obtenerKeyterms(ID, Locale.UK)).isSameAs(en);
        verifyNoInteractions(pedidos, clientes);
    }

    @Test
    void priorizaPedidosYProductosLocalizadosSinDuplicarNiCompartirDatosEntrePeticiones() {
        identificarCliente();
        when(pedidos.pedidosDeCliente(ID)).thenReturn(List.of(pedido(" wm-0016 "), pedido(FOLIO)));
        when(pedidos.lineasPorFolio(FOLIO, ID)).thenAnswer(invocacion -> {
            String producto = Locale.ENGLISH.equals(Mensajes.idioma()) ? "Hand cream" : "Crema de manos";
            return List.of(linea(" WM-CC-2401 ", producto),
                    linea("wm-cc-2401", producto.toUpperCase(Locale.ROOT)), linea(" ", "WELLMART"));
        });

        var es = Mensajes.conIdioma(Locale.ENGLISH, () -> {
            var resultado = servicio.obtenerKeyterms(ID, ES);
            assertThat(Mensajes.idioma()).isEqualTo(Locale.ENGLISH);
            return resultado;
        });
        var en = servicio.obtenerKeyterms(ID, Locale.US);
        assertThat(es).startsWith(FOLIO, "WM-CC-2401", "Crema de manos", "WELLMART", "Wellmart ROC")
                .doesNotContain("Hand cream", "Wellmart", "wm-cc-2401", "CREMA DE MANOS");
        assertThat(en).startsWith(FOLIO, "WM-CC-2401", "Hand cream", "WELLMART", "Wellmart ROC")
                .doesNotContain("Crema de manos", "Wellmart", "wm-cc-2401", "HAND CREAM");
        assertThat(servicio.obtenerKeyterms(null, ES)).doesNotContain(FOLIO, "WM-CC-2401", "Crema de manos");
    }

    @Test
    void rechazaDatosPersonalesTantoEnSkuComoEnProductoYDescartaFoliosInvalidos() {
        identificarCliente();
        when(pedidos.pedidosDeCliente(ID)).thenReturn(List.of(
                pedido(FOLIO), pedido("WM-1234567"), pedido("WM-0016@ejemplo.com"), pedido("ANA"), pedido(null)));
        var contaminadas = Stream.of(
                "ana@example.com", "+525512345678", "+52", "5512345678", "55 1234-5678", "1234567",
                "Av. Reforma 123", "calle Sol", "Avenida Central", "Colonia Sur", "Main Street", "1 Park Ave",
                "Ocean BLVD", "C.P. 12345", "ZIP 12345", "Ana", "MARIA", "López", "ruiz",
                "WM-ANA-2401", "WM_LOPEZ_2401", "WMANALOPEZ01", "Crema de María", "Kit RUIZ",
                "WM-Li-2401", "X".repeat(61))
                .map(valor -> linea(valor, valor));
        var seguras = Stream.of(linea("WM-CC-2401", "Crema de manos"), linea(null, "  "));
        when(pedidos.lineasPorFolio(FOLIO, ID)).thenReturn(Stream.concat(contaminadas, seguras).toList());

        var resultado = servicio.obtenerKeyterms(ID, ES);
        var esperados = Stream.concat(Stream.of(FOLIO, "WM-CC-2401", "Crema de manos"),
                servicio.obtenerKeyterms(null, ES).stream()).toList();
        assertThat(resultado).containsExactlyElementsOf(esperados);
        verify(pedidos, never()).lineasPorFolio("WM-1234567", ID);
    }

    @Test
    void limitaALosCincoPedidosMasRecientesYCienTerminosIncluidosLosFolios() {
        var sinPerfiles = new KeytermsClienteService(pedidos, null);
        when(pedidos.pedidosDeCliente(ID)).thenReturn(IntStream.rangeClosed(1, 6)
                .mapToObj(i -> pedido("WM-000" + i)).toList());
        when(pedidos.lineasPorFolio("WM-0005", ID)).thenReturn(IntStream.range(1000, 1100)
                .mapToObj(i -> linea("WM-CC-" + i, "Producto " + i)).toList());

        var resultado = sinPerfiles.obtenerKeyterms(ID, ES);
        assertThat(resultado).hasSize(100).doesNotHaveDuplicates()
                .startsWith("WM-0001", "WM-0002", "WM-0003", "WM-0004", "WM-0005", "WM-CC-1000")
                .doesNotContain("WM-0006", "Wellmart");
        verify(pedidos, never()).lineasPorFolio("WM-0006", ID);
    }

    @Test
    void anteFalloEnLineasDescartaInclusoPedidosYaLeidosYRestableceElIdioma() {
        identificarCliente();
        when(pedidos.pedidosDeCliente(ID)).thenReturn(List.of(pedido(FOLIO), pedido("WM-0015")));
        when(pedidos.lineasPorFolio(FOLIO, ID)).thenReturn(List.of(linea("WM-CC-2401", "Hand cream")));
        when(pedidos.lineasPorFolio("WM-0015", ID)).thenThrow(new DataAccessResourceFailureException("simulado"));
        Mensajes.conIdioma(ES, () -> {
            assertThat(servicio.obtenerKeyterms(ID, Locale.US)).isEqualTo(servicio.obtenerKeyterms(null, Locale.US));
            assertThat(Mensajes.idioma().getLanguage()).isEqualTo("es");
            return null;
        });
    }

    @Test
    void siNoSePuedeRevalidarElClienteSoloDevuelveElCatalogo() {
        when(clientes.revalidar(ID)).thenReturn(Optional.empty()).thenThrow(new ExcepcionDatosCliente());
        var base = servicio.obtenerKeyterms(null, ES);
        assertThat(servicio.obtenerKeyterms(ID, ES)).isEqualTo(base);
        assertThat(servicio.obtenerKeyterms(ID, ES)).isEqualTo(base);
        verifyNoInteractions(pedidos);
    }

    private void identificarCliente() {
        when(clientes.revalidar(ID)).thenReturn(Optional.of(
                new ClientePerfil(ID, "Ana María", "López Ruiz Li", "ana@example.com", "+525512345678", 2)));
    }

    private static PedidoClienteLista pedido(String folio) {
        return new PedidoClienteLista(folio, "estado", "canal", "entrega", null, null, null);
    }

    private static LineaPedido linea(String sku, String producto) {
        return new LineaPedido(sku, producto, "línea", "tamaño", 1, null, null, null);
    }
}

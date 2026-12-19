package cloud.bigfito.rag.model.fuentes;

import java.util.ArrayList;
import java.util.List;

import cloud.bigfito.rag.model.busqueda.ColeccionConocimiento;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.ResultadoFuente;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PresentadorFuentesTests {

    @Test
    @DisplayName("la página 2 de las FAQs no cambia la página de las políticas")
    void laPaginaDosDeLasFaqsNoCambiaLaPaginaDeLasPoliticas() {
        List<ResultadoFuente> faqs = lista(25, "FAQ-", ColeccionConocimiento.FAQ);
        List<ResultadoFuente> politicas = lista(15, "POL-", ColeccionConocimiento.POLICY);

        PresentadorFuentes.ListadoFuentes listado = PresentadorFuentes.presentar(
                faqs, politicas, TipoBusqueda.TEXTO,
                CriterioOrden.RELEVANCIA, CriterioOrden.RELEVANCIA,
                2, 1
        );

        assertThat(listado.faqs().pagina()).isEqualTo(2);
        assertThat(listado.faqs().elementos()).hasSize(10);
        assertThat(listado.faqs().elementos().getFirst().id()).isEqualTo("FAQ-011");
        assertThat(listado.faqs().total()).isEqualTo(25);
        assertThat(listado.politicas().pagina()).isEqualTo(1);
        assertThat(listado.politicas().elementos()).hasSize(10);
        assertThat(listado.politicas().elementos().getFirst().id()).isEqualTo("POL-001");
        assertThat(listado.politicas().total()).isEqualTo(15);
    }

    @Test
    @DisplayName("una página fuera de rango vuelve a la última y no se muestran más de 50")
    void unaPaginaFueraDeRangoVuelveALaUltimaYNoSeMuestranMasDeCincuenta() {
        List<ResultadoFuente> faqs = lista(60, "FAQ-", ColeccionConocimiento.FAQ);

        PresentadorFuentes.ListadoFuentes listado = PresentadorFuentes.presentar(
                faqs, List.of(), TipoBusqueda.TEXTO,
                CriterioOrden.IDENTIFICADOR_ASC, CriterioOrden.RELEVANCIA,
                99, 1
        );

        assertThat(listado.faqs().total()).isEqualTo(50);
        assertThat(listado.faqs().totalPaginas()).isEqualTo(5);
        assertThat(listado.faqs().pagina()).isEqualTo(5);
        assertThat(listado.faqs().elementos()).hasSize(10);
    }

    @Test
    @DisplayName("en texto el mayor puntaje queda primero")
    void enTextoElMayorPuntajeQuedaPrimero() {
        List<ResultadoFuente> faqs = List.of(
                fuente(2, 0.2d, "FAQ-BAJA", ColeccionConocimiento.FAQ, null),
                fuente(1, 0.9d, "FAQ-ALTA", ColeccionConocimiento.FAQ, null)
        );

        PresentadorFuentes.ListadoFuentes listado = PresentadorFuentes.presentar(
                faqs, List.of(), TipoBusqueda.TEXTO,
                CriterioOrden.RELEVANCIA, CriterioOrden.RELEVANCIA, 1, 1
        );

        assertThat(listado.faqs().elementos()).extracting(ResultadoVisible::id)
                .containsExactly("FAQ-ALTA", "FAQ-BAJA");
    }

    @Test
    @DisplayName("en semántica la mayor similitud queda primero")
    void enSemanticaLaMayorSimilitudQuedaPrimero() {
        List<ResultadoFuente> faqs = List.of(
                fuente(1, 0.11d, "FAQ-LEJOS", ColeccionConocimiento.FAQ, null),
                fuente(2, 0.88d, "FAQ-CERCA", ColeccionConocimiento.FAQ, null)
        );

        PresentadorFuentes.ListadoFuentes listado = PresentadorFuentes.presentar(
                faqs, List.of(), TipoBusqueda.SEMANTICA,
                CriterioOrden.RELEVANCIA, CriterioOrden.RELEVANCIA, 1, 1
        );

        assertThat(listado.faqs().elementos()).extracting(ResultadoVisible::id)
                .containsExactly("FAQ-CERCA", "FAQ-LEJOS");
    }

    @Test
    @DisplayName("en híbrida la menor posición de la fusión queda primero")
    void enHibridaLaMenorPosicionDeLaFusionQuedaPrimero() {
        List<ResultadoFuente> faqs = List.of(
                fuente(3, 0.99d, "FAQ-TERCERA", ColeccionConocimiento.FAQ, new OrigenHibrido(3, 1)),
                fuente(1, 0.01d, "FAQ-PRIMERA", ColeccionConocimiento.FAQ, new OrigenHibrido(1, 2))
        );

        PresentadorFuentes.ListadoFuentes listado = PresentadorFuentes.presentar(
                faqs, List.of(), TipoBusqueda.HIBRIDA,
                CriterioOrden.RELEVANCIA, CriterioOrden.RELEVANCIA, 1, 1
        );

        assertThat(listado.faqs().elementos()).extracting(ResultadoVisible::id)
                .containsExactly("FAQ-PRIMERA", "FAQ-TERCERA");
        assertThat(listado.faqs().elementos().getFirst().origen()).isEqualTo("Texto y semántica");
    }

    @Test
    @DisplayName("el identificador se ordena de menor a mayor y de mayor a menor")
    void elIdentificadorSeOrdenaEnAmbasDirecciones() {
        List<ResultadoFuente> faqs = List.of(
                fuente(1, 1d, "FAQ-M", ColeccionConocimiento.FAQ, null),
                fuente(2, 1d, "FAQ-A", ColeccionConocimiento.FAQ, null),
                fuente(3, 1d, "FAQ-Z", ColeccionConocimiento.FAQ, null)
        );

        PresentadorFuentes.ListadoFuentes ascendente = PresentadorFuentes.presentar(
                faqs, List.of(), TipoBusqueda.TEXTO,
                CriterioOrden.IDENTIFICADOR_ASC, CriterioOrden.RELEVANCIA, 1, 1
        );
        PresentadorFuentes.ListadoFuentes descendente = PresentadorFuentes.presentar(
                faqs, List.of(), TipoBusqueda.TEXTO,
                CriterioOrden.IDENTIFICADOR_DESC, CriterioOrden.RELEVANCIA, 1, 1
        );

        assertThat(ascendente.faqs().elementos()).extracting(ResultadoVisible::id)
                .containsExactly("FAQ-A", "FAQ-M", "FAQ-Z");
        assertThat(descendente.faqs().elementos()).extracting(ResultadoVisible::id)
                .containsExactly("FAQ-Z", "FAQ-M", "FAQ-A");
    }

    @Test
    @DisplayName("un código de orden desconocido no se acepta")
    void unCodigoDeOrdenDesconocidoNoSeAcepta() {
        assertThat(CriterioOrden.desdeCodigo(null)).isEqualTo(CriterioOrden.RELEVANCIA);
        assertThat(CriterioOrden.desdeCodigo(" identificador-asc ")).isEqualTo(CriterioOrden.IDENTIFICADOR_ASC);
        assertThatThrownBy(() -> CriterioOrden.desdeCodigo("azar"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("azar");
    }

    private static List<ResultadoFuente> lista(int cantidad, String prefijo, ColeccionConocimiento coleccion) {
        List<ResultadoFuente> lista = new ArrayList<>();
        for (int i = 1; i <= cantidad; i++) {
            lista.add(fuente(i, cantidad - i, prefijo + String.format("%03d", i), coleccion, null));
        }
        return lista;
    }

    private static ResultadoFuente fuente(
            int posicion,
            double puntaje,
            String id,
            ColeccionConocimiento coleccion,
            OrigenHibrido origen
    ) {
        return new ResultadoFuente(
                posicion, puntaje, id, coleccion, id, null,
                "Título " + id, null, "Fragmento " + id, null, "Completo " + id,
                coleccion.nombreColeccion(), "cat", 1, "MX", "es",
                "2026-12-10", null, null, coleccion.estadoVigente(), 1, false, origen
        );
    }
}

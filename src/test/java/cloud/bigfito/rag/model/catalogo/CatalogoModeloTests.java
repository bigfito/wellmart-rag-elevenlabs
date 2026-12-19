package cloud.bigfito.rag.model.catalogo;

import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogoModeloTests {

    @Test
    void losParametrosInvalidosVuelvenALaOmision() {
        CriteriosCatalogo criterios = CriteriosCatalogo.interpretar("  ", "foo", "lado", "arriba", "treinta", "abc");

        assertThat(criterios.consultaVacia()).isTrue();
        assertThat(criterios.buscando()).isFalse();
        for (String blanco : new String[] {" ", "\u00A0", "\u2003", "\t", "\n", "\u3000", " \t\u00A0"}) {
            CriteriosCatalogo espacios = CriteriosCatalogo.interpretar(blanco, "texto", null, null, null, null);
            assertThat(espacios.consultaVacia()).isTrue();
            assertThat(espacios.buscando()).isFalse();
            assertThat(espacios.consulta()).isEmpty();
        }
        assertThat(criterios.tipo()).isEqualTo(TipoBusqueda.HIBRIDA);
        assertThat(criterios.orden()).isEqualTo(OrdenCatalogo.ID);
        assertThat(criterios.direccion()).isEqualTo(DireccionCatalogo.ASC);
        assertThat(criterios.tamano()).isEqualTo(25);
        assertThat(criterios.pagina()).isEqualTo(1);
    }

    @Test
    void abrirLaListaNoEsUnaConsultaVacia() {
        CriteriosCatalogo criterios = CriteriosCatalogo.interpretar(null, null, null, null, null, null);

        assertThat(criterios.consultaVacia()).isFalse();
        assertThat(criterios.buscando()).isFalse();
        assertThat(criterios.orden()).isEqualTo(OrdenCatalogo.ID);
    }

    @Test
    void unaBusquedaParteDeRelevanciaYConservaElOrdenPedido() {
        assertThat(CriteriosCatalogo.interpretar("devolver", "hibrida", null, "desc", "100", "2").orden())
                .isEqualTo(OrdenCatalogo.RELEVANCIA);
        CriteriosCatalogo criterios = CriteriosCatalogo.interpretar("devolver", "semantica", "tamano", "desc", "100", "0");

        assertThat(criterios.buscando()).isTrue();
        assertThat(CriteriosCatalogo.interpretar(" \u00A0A + B\u2003 ", "texto", null, null, null, null).consulta())
                .isEqualTo("A + B");
        assertThat(CriteriosCatalogo.interpretar("¿A+B?", "texto", null, null, null, null).consulta())
                .isEqualTo("¿A+B?");
        assertThat(CriteriosCatalogo.interpretar("A\u3000B", "texto", null, null, null, null).consulta())
                .isEqualTo("A\u3000B");
        assertThat(criterios.tipo()).isEqualTo(TipoBusqueda.SEMANTICA);
        assertThat(criterios.orden()).isEqualTo(OrdenCatalogo.TAMANO);
        assertThat(criterios.direccion()).isEqualTo(DireccionCatalogo.DESC);
        assertThat(criterios.tamano()).isEqualTo(100);
        assertThat(criterios.pagina()).isEqualTo(1);
    }

    @Test
    void laHibridaNoInventaLaPataQueFalta() {
        assertThat(TextosFaq.origenHibrido(new OrigenHibrido(2, 4))).isEqualTo("Texto: 2.º · Semántica: 4.º");
        assertThat(TextosFaq.origenHibrido(new OrigenHibrido(0, 4))).isEqualTo("Semántica: 4.º");
        assertThat(TextosFaq.origenHibrido(new OrigenHibrido(3, 0))).isEqualTo("Texto: 3.º");
        assertThat(TextosFaq.origenHibrido(new OrigenHibrido(0, 0))).isNull();
        assertThat(TextosFaq.origenHibrido(null)).isNull();
    }

    @Test
    void elSkuNoSeEnlazaYLaSeccionApuntaALaPolitica() {
        var fuentes = ReferenciasFaq.interpretar(
                java.util.List.of("POL-DEVO-002#5", "WM-CC-2401", "  "), "Cedro Nocturno"
        );

        assertThat(fuentes).hasSize(2);
        assertThat(ReferenciasFaq.href(fuentes.get(0))).isEqualTo("/politicas/POL-DEVO-002#seccion-5");
        assertThat(fuentes.get(1).enlazada()).isFalse();
        assertThat(ReferenciasFaq.href(fuentes.get(1))).isNull();
        assertThat(fuentes.get(1).principal()).isEqualTo("WM-CC-2401");
    }

    @Test
    void unDocumentoNoVigenteExplicaPorQueNoSirveParaResponder() {
        assertThat(TextosFaq.motivoNoVigente("activo")).isNull();
        assertThat(TextosFaq.motivoNoVigente("obsoleto")).contains("está obsoleto").contains("No sirve para responder");
        assertThat(TextosFaq.motivoNoVigente("revisión")).contains("está en revisión");
        assertThat(TextosFaq.fecha("2026-12-10")).isEqualTo("10 dic 2026");
        assertThat(IdentificadorFaq.esValido("FAQ-DEVO-999")).isTrue();
        assertThat(IdentificadorFaq.esValido("FAQ-DESC-016")).isTrue();
        assertThat(IdentificadorFaq.esValido("FAQ-XXXX-001")).isFalse();
    }
}

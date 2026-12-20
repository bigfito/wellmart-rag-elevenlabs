package cloud.bigfito.rag.repository.jdbc;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class ColumnasIdiomaTests {

    @AfterEach
    void restaurarEspanol() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));
    }

    @Test
    void espanolConservaColumnasOriginales() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("es"));

        assertThat(ColumnasIdioma.nombre()).isEqualTo("nombre");
        assertThat(ColumnasIdioma.linea()).isEqualTo("linea");
        assertThat(ColumnasIdioma.tamano()).isEqualTo("tamano");
        assertThat(ColumnasIdioma.categoria()).isEqualTo("categoria");
        assertThat(ColumnasIdioma.pais()).isEqualTo("pais");
        assertThat(ColumnasIdioma.envioPais()).isEqualTo("envio_pais");
        assertThat(ColumnasIdioma.producto()).isEqualTo("producto");
    }

    @Test
    void inglesSeleccionaColumnasEnConFallbackEspanol() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);

        assertThat(ColumnasIdioma.nombre())
                .isEqualTo("COALESCE(NULLIF(nombre_en, ''), nombre) AS nombre");
        assertThat(ColumnasIdioma.linea())
                .isEqualTo("COALESCE(NULLIF(linea_en, ''), linea) AS linea");
        assertThat(ColumnasIdioma.tamano())
                .isEqualTo("COALESCE(NULLIF(tamano_en, ''), tamano) AS tamano");
        assertThat(ColumnasIdioma.categoria())
                .isEqualTo("COALESCE(NULLIF(categoria_en, ''), categoria) AS categoria");
        assertThat(ColumnasIdioma.pais())
                .isEqualTo("COALESCE(NULLIF(pais_en, ''), pais) AS pais");
        assertThat(ColumnasIdioma.envioPais())
                .isEqualTo("COALESCE(NULLIF(envio_pais_en, ''), envio_pais) AS envio_pais");
        assertThat(ColumnasIdioma.producto())
                .isEqualTo("COALESCE(NULLIF(producto_en, ''), producto) AS producto");
    }

    @Test
    void cualquierOtroIdiomaUsaEspanol() {
        LocaleContextHolder.setLocale(Locale.FRENCH);

        assertThat(ColumnasIdioma.nombre()).isEqualTo("nombre");
        assertThat(ColumnasIdioma.pais()).isEqualTo("pais");
    }
}

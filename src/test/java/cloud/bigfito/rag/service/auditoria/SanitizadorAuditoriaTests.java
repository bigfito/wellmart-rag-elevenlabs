package cloud.bigfito.rag.service.auditoria;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria.hashSesion;
import static cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria.limpiarValor;
import static cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria.ofuscarIp;
import static cloud.bigfito.rag.service.auditoria.SanitizadorAuditoria.validarClave;
import static org.assertj.core.api.Assertions.assertThat;

class SanitizadorAuditoriaTests {

    @ParameterizedTest
    @ValueSource(strings = {
            "WM-0017", "maria.lopez", "POL-DEVO-001#2", "FAQ-DEVO-001", "conv-123", "2", "hibrida", "2026-12-21",
            "12345678-1234-4123-8123-123456789012", "mem-10293847-1111-4222-8333-123456789012",
            "65a1234567890123456789ab", "correo", "telefono", "nombre", "192.168.100.200", "tarea-task-1"
    })
    void conservaIdentificadoresYCodigos(String valor) {
        assertThat(limpiarValor(valor)).isEqualTo(valor);
    }

    @Test
    void convierteOtrosTipos() {
        assertThat(limpiarValor(42L)).isEqualTo("42");
        assertThat(limpiarValor(true)).isEqualTo("true");
        assertThat(limpiarValor(ResultadoAuditoria.OK)).isEqualTo("OK");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\r\n\t", "\u200B"})
    void unValorVacioQuedaComoGuion(String valor) {
        assertThat(limpiarValor(valor)).isEqualTo("-");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ana.solis@correo.demo", "ana.solis\uFF20correo.demo", "ana.solis%40correo.demo", "ana\u200B@correo.demo",
            "+525500010001", "55 0001 0001 22", "(55) 0001-0001-2", "55\r\n0001\r\n00012",
            "4111 1111 1111 1111", "4111-1111-1111-1111", "4111111111111111", "tel5512345678",
            "Bearer abc.def", "bearer\tabc", "sk-ant-api03-abc", "sk_0123abc", "xi-api-key: abc", "XI-API-KEY",
            "mongodb+srv://u:p@host", "mongodb://localhost", "JSESSIONID=ABC123", "sk\n-ant-abc",
            "eyJhbGciOiJIUzI1NiJ9.e30.x",
            "password=abc", "access_token=abc", "\"correo\": \"x\"", "nombre: Ana", "telefono=1", "teléfono: 1",
            "wss://api.example/convai?token=abc", "signedUrl=x", "apiKey:abc", "cookie = x", "respuesta: hola",
            "consulta=devolver", "apellido=Solis", "prompt=x", "content:x", "audio=x", "secret=x", "email=x"
    })
    void redactaDatosPersonalesYSecretos(String valor) {
        assertThat(limpiarValor(valor)).isEqualTo("[REDACTADO]");
    }

    @Test
    void detectaElDatoAunqueQuedeFueraDelTruncado() {
        assertThat(limpiarValor("x".repeat(80) + " ana@correo.demo")).isEqualTo("[REDACTADO]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "WM-1\r\nevento=LOGIN_OK resultado=OK", "WM-1\nevento=X", "WM-1\u2028evento=X", "WM-1\u0085evento=X",
            "a\tb", "a\u0000b", "a\u001B[31mb", "a b", "a\"b", "a'b", "a=b", "a\\nb"
    })
    void unValorNuncaPareceOtraLineaNiOtraPareja(String valor) {
        assertThat(limpiarValor(valor)).doesNotContainPattern("[\\p{C}\\p{Z}\\s\"'=\\\\]").isNotBlank();
    }

    @Test
    void sustituyeLosSeparadoresPorGuionBajo() {
        assertThat(limpiarValor("sin \"cliente\"\r\nactivo")).isEqualTo("sin_cliente_activo");
    }

    @Test
    void truncaASesentaYCuatroCaracteres() {
        assertThat(limpiarValor("a".repeat(64))).hasSize(64);
        assertThat(limpiarValor("a".repeat(65))).isEqualTo("a".repeat(64));
        assertThat(limpiarValor("a".repeat(63) + "\uD83D\uDE00")).isEqualTo("a".repeat(63));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a b=c", "ana@correo.demo", "", "WM-0017", "x y\r\nz"})
    void limpiarDosVecesNoCambiaElResultado(String valor) {
        String unaVez = limpiarValor(valor);
        assertThat(limpiarValor(unaVez)).isEqualTo(unaVez);
    }

    @ParameterizedTest
    @ValueSource(strings = {"folio", "campo", "clienteId", "memoriaId", "clave", "tipo_busqueda", "duracionMs", "a"})
    void admiteClavesDeLaBitacora(String clave) {
        assertThat(validarClave(clave)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "email", "correo", "telefono", "nombre", "apellido", "password", "consulta", "respuesta", "token",
            "secret", "apiKey", "signedUrl", "audio", "cookie", "prompt", "content",
            "nombreCliente", "accessToken", "api_key", "signed_url", "correoElectronico",
            "Folio", "1folio", "con espacio", "a=b", "a\nb", "folio\n", "año", "a.b"
    })
    void rechazaClavesProhibidasOMalFormadas(String clave) {
        assertThat(validarClave(clave)).isFalse();
    }

    @Test
    void limitaLaClaveATreintaYDosCaracteres() {
        assertThat(validarClave("a".repeat(32))).isTrue();
        assertThat(validarClave("a".repeat(33))).isFalse();
    }

    @Test
    void laHuellaDeSesionEsEstableYNoRevelaElIdentificador() {
        // SHA-256("abc") = ba7816bf8f01cfea...
        assertThat(hashSesion("abc")).isEqualTo("ba7816bf8f01");
        assertThat(hashSesion("ABC")).isNotEqualTo(hashSesion("abc"));
        assertThat(hashSesion(null)).isEqualTo("-");
        assertThat(hashSesion("  ")).isEqualTo("-");
    }

    @ParameterizedTest
    @CsvSource({"127.0.0.1,127.0.0.1", "192.168.100.200,192.168.100.200", "::1,::1", "2001:db8::7,2001:db8::7",
            "0:0:0:0:0:0:0:1,0:0:0:0:0:0:0:1"})
    void aceptaDireccionesValidas(String ip, String esperada) {
        assertThat(ofuscarIp(ip)).isEqualTo(esperada);
        assertThat(ofuscarIp(ip + "\r\n")).isEqualTo(esperada);
        assertThat(limpiarValor(ofuscarIp(ip))).isEqualTo(esperada);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"localhost", "256.1.1.1", "1.2.3", "1.2.3.4.", "5512345678", "1.2.3.4\r\nevento=X",
            "1::2::3", ":", "ana@correo.demo"})
    void rechazaDireccionesNoValidas(String ip) {
        assertThat(ofuscarIp(ip)).isEqualTo("-");
    }
}

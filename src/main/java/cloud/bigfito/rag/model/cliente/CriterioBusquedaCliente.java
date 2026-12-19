package cloud.bigfito.rag.model.cliente;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Criterio validado y normalizado para el campo elegido, sin detección automática. */
public record CriterioBusquedaCliente(String valor, TipoCriterioCliente tipo) {

    private static final Pattern NOMBRE = Pattern.compile("^(?=.*\\p{L})[^\\p{Nd}@]+$");
    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern NUMERO_ENTERO = Pattern.compile("\\d+");
    private static final Pattern TELEFONO = Pattern.compile("\\+?[\\d\\s().-]+");
    private static final Pattern FOLIO = Pattern.compile("(?i)^WM-\\d+$");
    private static final String FORMATO_NOMBRE = "Escribe un nombre parcial, con letras y acentos, sin dígitos ni @.";
    private static final String FORMATO_CORREO = "Escribe un correo completo, por ejemplo, nombre@dominio.com.";
    private static final String FORMATO_NUMERO = "El número de cliente debe ser un entero mayor que cero.";
    private static final String FORMATO_TELEFONO =
            "Escribe un teléfono con al menos ocho dígitos y, opcionalmente, el prefijo internacional con +.";
    private static final String FORMATO_FOLIO = "Escribe un folio con el formato WM- seguido de dígitos.";

    public static CriterioBusquedaCliente crear(TipoCriterioCliente tipo, String entrada) {
        if (tipo == null) {
            throw new IllegalArgumentException("Selecciona el campo de búsqueda.");
        }
        String valor = entrada == null ? "" : entrada.trim();
        if (valor.isEmpty()) {
            throw new IllegalArgumentException("Escribe el dato que quieres buscar.");
        }
        return switch (tipo) {
            case NOMBRE -> validar(valor, tipo, NOMBRE, FORMATO_NOMBRE);
            case CORREO -> validar(valor, tipo, CORREO, FORMATO_CORREO);
            case NUMERO -> validarNumero(valor);
            case TELEFONO -> validarTelefono(valor);
            case FOLIO -> validar(valor.toUpperCase(Locale.ROOT), tipo, FOLIO, FORMATO_FOLIO);
        };
    }

    private static CriterioBusquedaCliente validar(
            String valor, TipoCriterioCliente tipo, Pattern formato, String mensaje) {
        if (!formato.matcher(valor).matches()) {
            throw new IllegalArgumentException(mensaje);
        }
        return new CriterioBusquedaCliente(valor, tipo);
    }

    private static CriterioBusquedaCliente validarNumero(String valor) {
        CriterioBusquedaCliente criterio = validar(valor, TipoCriterioCliente.NUMERO, NUMERO_ENTERO, FORMATO_NUMERO);
        criterio.numeroDeCliente();
        return criterio;
    }

    private static CriterioBusquedaCliente validarTelefono(String valor) {
        String digitos = valor.replaceAll("\\D", "");
        if (!TELEFONO.matcher(valor).matches() || digitos.length() < 8) {
            throw new IllegalArgumentException(FORMATO_TELEFONO);
        }
        return new CriterioBusquedaCliente(valor, TipoCriterioCliente.TELEFONO);
    }

    public long numeroDeCliente() {
        try {
            long numero = Long.parseLong(valor);
            if (numero <= 0) {
                throw new NumberFormatException();
            }
            return numero;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(FORMATO_NUMERO, ex);
        }
    }

    public List<String> telefonosCandidatos() {
        String digitos = valor.replaceAll("\\D", "");
        if (valor.startsWith("+")) {
            return List.of("+" + digitos);
        }
        return List.of("+52", "+57", "+51", "+56", "+54", "+34", "+351").stream()
                .map(prefijo -> prefijo + digitos)
                .toList();
    }
}

package cloud.bigfito.rag.model.cliente;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import cloud.bigfito.rag.model.Mensajes;

/** Criterio validado y normalizado para el campo elegido, sin detección automática. */
public record CriterioBusquedaCliente(String valor, TipoCriterioCliente tipo) {

    private static final Pattern NOMBRE = Pattern.compile("^(?=.*\\p{L})[^\\p{Nd}@]+$");
    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern NUMERO_ENTERO = Pattern.compile("\\d+");
    private static final Pattern TELEFONO = Pattern.compile("\\+?[\\d\\s().-]+");
    private static final Pattern FOLIO = Pattern.compile("(?i)^WM-\\d+$");

    public static CriterioBusquedaCliente crear(TipoCriterioCliente tipo, String entrada) {
        if (tipo == null) {
            throw new IllegalArgumentException(Mensajes.texto("validar.campo"));
        }
        String valor = entrada == null ? "" : entrada.trim();
        if (valor.isEmpty()) {
            throw new IllegalArgumentException(Mensajes.texto("validar.criterio"));
        }
        return switch (tipo) {
            case NOMBRE -> validar(valor, tipo, NOMBRE, Mensajes.texto("validar.nombre"));
            case CORREO -> validar(valor, tipo, CORREO, Mensajes.texto("validar.correo"));
            case NUMERO -> validarNumero(valor);
            case TELEFONO -> validarTelefono(valor);
            case FOLIO -> validar(valor.toUpperCase(Locale.ROOT), tipo, FOLIO, Mensajes.texto("validar.folio"));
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
        CriterioBusquedaCliente criterio = validar(valor, TipoCriterioCliente.NUMERO, NUMERO_ENTERO, Mensajes.texto("validar.numero"));
        criterio.numeroDeCliente();
        return criterio;
    }

    private static CriterioBusquedaCliente validarTelefono(String valor) {
        String digitos = valor.replaceAll("\\D", "");
        if (!TELEFONO.matcher(valor).matches() || digitos.length() < 8) {
            throw new IllegalArgumentException(Mensajes.texto("validar.telefono"));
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
            throw new IllegalArgumentException(Mensajes.texto("validar.numero"), ex);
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

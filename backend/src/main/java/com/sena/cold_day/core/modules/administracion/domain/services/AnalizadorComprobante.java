package com.sena.cold_day.core.modules.administracion.domain.services;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.ResultadoAnalisis;

/**
 * Compara el texto leído de un comprobante con lo que el técnico debe consignar. Sin framework: recibe
 * texto y devuelve un veredicto. Prefiere el «no» ante la duda: lo que no coincide lo revisa una persona.
 */
public class AnalizadorComprobante {

    /** Una referencia más corta se confunde con cualquier número del recibo. */
    static final int LONGITUD_MINIMA_REFERENCIA = 6;

    /** Cifras con puntos o comas (sin espacios, para no fusionar números vecinos). */
    private static final Pattern NUMERO = Pattern.compile("[0-9]+(?:[.,][0-9]+)*");

    public ResultadoAnalisis analizar(String texto, BigDecimal montoEsperado, String referencia) {
        if (texto == null || texto.isBlank()) {
            return new ResultadoAnalisis(false, false);
        }
        return new ResultadoAnalisis(contieneMonto(texto, montoEsperado), contieneReferencia(texto, referencia));
    }

    /** Forma canónica de una referencia: mayúsculas y solo letras/dígitos. También la usa el índice anti-reuso. */
    public static String normalizarReferencia(String referencia) {
        return referencia == null ? "" : referencia.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private static boolean contieneReferencia(String texto, String referencia) {
        String buscada = normalizarReferencia(referencia);
        return buscada.length() >= LONGITUD_MINIMA_REFERENCIA && normalizarReferencia(texto).contains(buscada);
    }

    private static boolean contieneMonto(String texto, BigDecimal montoEsperado) {
        if (montoEsperado == null) {
            return false;
        }
        Matcher m = NUMERO.matcher(texto);
        while (m.find()) {
            BigDecimal valor = aPesos(m.group());
            if (valor != null && valor.compareTo(montoEsperado) == 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * «125.000,00», «125,000.00» y «125000» valen lo mismo. El último separador es decimal si le siguen
     * 1 o 2 cifras y de miles si le siguen exactamente 3; los demás separadores son de miles.
     */
    private static BigDecimal aPesos(String numero) {
        int ultimo = Math.max(numero.lastIndexOf('.'), numero.lastIndexOf(','));
        String entero = numero;
        String decimales = "";
        if (ultimo >= 0) {
            String cola = numero.substring(ultimo + 1);
            if (cola.length() != 3) {
                entero = numero.substring(0, ultimo);
                decimales = cola;
            }
        }
        String limpio = entero.replace(".", "").replace(",", "");
        if (limpio.isEmpty()) {
            return null;
        }
        return new BigDecimal(decimales.isEmpty() ? limpio : limpio + "." + decimales);
    }
}

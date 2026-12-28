package br.com.cafeaurora.dominio;

import java.text.Normalizer;
import java.util.Locale;

/** Normalização de texto para busca sem diferenciar caixa e acento (1.5). */
public final class Texto {

    private Texto() {
    }

    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String decomposto = Normalizer.normalize(texto, Normalizer.Form.NFD);
        return decomposto.replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    /** Verdadeiro se {@code texto} contém {@code trecho}, ignorando caixa e acento. */
    public static boolean contem(String texto, String trecho) {
        return normalizar(texto).contains(normalizar(trecho));
    }
}

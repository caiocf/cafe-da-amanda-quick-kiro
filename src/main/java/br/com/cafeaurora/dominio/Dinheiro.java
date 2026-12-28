package br.com.cafeaurora.dominio;

import java.math.BigDecimal;

/** Valor monetário em centavos, sem arredondamento (8.6). */
public record Dinheiro(long centavos) {

    public static final Dinheiro ZERO = new Dinheiro(0);

    public Dinheiro mais(Dinheiro outro) {
        return new Dinheiro(Math.addExact(centavos, outro.centavos));
    }

    public Dinheiro vezes(int quantidade) {
        return new Dinheiro(Math.multiplyExact(centavos, (long) quantidade));
    }

    /**
     * Converte um texto como "12", "12.5" ou "12,50" em centavos exatos.
     * Lança IllegalArgumentException se o texto tiver mais de duas casas ou não for número.
     */
    public static Dinheiro deTexto(String texto) {
        if (texto == null) {
            throw new IllegalArgumentException("Valor ausente.");
        }
        String normalizado = texto.trim().replace(',', '.');
        try {
            BigDecimal valor = new BigDecimal(normalizado);
            return new Dinheiro(valor.movePointRight(2).longValueExact());
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("Valor monetário inválido: " + texto, e);
        }
    }
}

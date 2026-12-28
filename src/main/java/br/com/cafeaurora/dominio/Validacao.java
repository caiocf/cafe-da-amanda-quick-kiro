package br.com.cafeaurora.dominio;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Regras de validação do domínio. Inclui telefone, CEP e completude da entrega. */
public final class Validacao {

    // Dígitos, com ponto ou vírgula e de 1 a 2 casas decimais opcionais. Sem sinal nem notação científica.
    private static final Pattern PRECO = Pattern.compile("\\d+(?:[.,]\\d{1,2})?");

    private Validacao() {
    }

    /** Quantidade válida: inteiro maior que zero, só com dígitos e que caiba em int (4.2). */
    public static boolean quantidadeValida(String texto) {
        if (texto == null) {
            return false;
        }
        String t = texto.trim();
        if (!t.matches("\\d{1,10}")) {
            return false;
        }
        long valor = Long.parseLong(t);
        return valor > 0 && valor <= Integer.MAX_VALUE;
    }

    /** Preço válido: maior que zero e com até duas casas decimais (1.6). */
    public static boolean precoValido(String texto) {
        if (texto == null) {
            return false;
        }
        String t = texto.trim();
        if (!PRECO.matcher(t).matches()) {
            return false;
        }
        try {
            return Dinheiro.deTexto(t).centavos() > 0;
        } catch (IllegalArgumentException e) {
            return false; // estouro de long
        }
    }

    /** Telefone válido: 10 ou 11 dígitos, ignorando espaços, parênteses e hífens (5.2). */
    public static boolean telefoneValido(String texto) {
        if (texto == null) {
            return false;
        }
        String t = texto.replaceAll("[ ()\\-]", "");
        return t.matches("[0-9]{10,11}");
    }

    /** CEP válido: exatamente oito dígitos (7.1). */
    public static boolean cepValido(String texto) {
        return texto != null && texto.matches("[0-9]{8}");
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }

    /**
     * Campos faltantes para entrega, em ordem fixa: telefone, CEP, rua, número, bairro, cidade, UF.
     * Telefone e CEP faltam também quando inválidos. Complemento e referência não contam (6.2, 10.1).
     */
    public static List<String> pendenciasEntrega(Pedido p) {
        List<String> r = new ArrayList<>();
        if (!telefoneValido(p.getTelefone())) {
            r.add("telefone");
        }
        if (!cepValido(p.getCep())) {
            r.add("CEP");
        }
        if (vazio(p.getRua())) {
            r.add("rua");
        }
        if (vazio(p.getNumeroEndereco())) {
            r.add("número");
        }
        if (vazio(p.getBairro())) {
            r.add("bairro");
        }
        if (vazio(p.getCidade())) {
            r.add("cidade");
        }
        if (vazio(p.getUf())) {
            r.add("UF");
        }
        return r;
    }

    /** Entrega completa quando não há pendências (10.1). */
    public static boolean entregaCompleta(Pedido p) {
        return pendenciasEntrega(p).isEmpty();
    }
}

package br.com.cafeaurora.aplicacao;

/** Falhas da consulta de CEP, com mensagem em português. */
public abstract class CepException extends RuntimeException {
    protected CepException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }

    /** CEP sem exatamente 8 dígitos (400). */
    public static final class Invalido extends CepException {
        public Invalido() {
            super("O CEP deve ter 8 dígitos.", null);
        }
    }

    /** ViaCEP respondeu que o CEP não existe (404). */
    public static final class NaoEncontrado extends CepException {
        public NaoEncontrado() {
            super("Não foi possível buscar o CEP. Digite o endereço.", null);
        }
    }

    /** ViaCEP com erro, resposta inválida ou tempo esgotado (502). */
    public static final class Indisponivel extends CepException {
        public Indisponivel(Throwable causa) {
            super("Não foi possível buscar o CEP. Digite o endereço.", causa);
        }
    }
}

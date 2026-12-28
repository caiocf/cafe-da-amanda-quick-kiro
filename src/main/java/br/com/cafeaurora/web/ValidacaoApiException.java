package br.com.cafeaurora.web;

import java.util.List;

/** Dados inválidos na requisição, com os campos afetados (HTTP 400). */
public class ValidacaoApiException extends RuntimeException {

    private final transient List<ErroApi.Campo> campos;

    public ValidacaoApiException(List<ErroApi.Campo> campos) {
        super("Dados inválidos.");
        this.campos = List.copyOf(campos);
    }

    public List<ErroApi.Campo> getCampos() {
        return campos;
    }
}

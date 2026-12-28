package br.com.cafeaurora.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** Corpo de erro `application/problem+json` em português. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErroApi(int status, String titulo, String detalhe, List<Campo> campos, List<String> pendencias) {

    public ErroApi(int status, String titulo, String detalhe, List<Campo> campos) {
        this(status, titulo, detalhe, campos, null);
    }

    public record Campo(String campo, String mensagem) {
    }
}

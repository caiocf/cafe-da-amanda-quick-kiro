package br.com.cafeaurora.web;

import br.com.cafeaurora.aplicacao.PedidoException;
import br.com.cafeaurora.aplicacao.ProdutoNaoEncontradoException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Converte exceções em `application/problem+json` com texto em português e sem detalhes internos. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TratadorDeErros {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorDeErros.class);
    static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    @ExceptionHandler(ValidacaoApiException.class)
    ResponseEntity<ErroApi> validacao(ValidacaoApiException e) {
        String detalhe = e.getCampos().size() == 1
                ? e.getCampos().get(0).mensagem()
                : "Corrija os campos indicados.";
        return resposta(HttpStatus.BAD_REQUEST, "Dados inválidos", detalhe, e.getCampos());
    }

    @ExceptionHandler(PedidoException.class)
    ResponseEntity<ErroApi> pedido(PedidoException e) {
        HttpStatus status = switch (e.tipo()) {
            case VALIDACAO -> HttpStatus.BAD_REQUEST;
            case REGRA -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CONFLITO -> HttpStatus.CONFLICT;
            case NAO_ENCONTRADO -> HttpStatus.NOT_FOUND;
        };
        String titulo = switch (e.tipo()) {
            case VALIDACAO -> "Dados inválidos";
            case REGRA -> "Regra não atendida";
            case CONFLITO -> "Operação em conflito";
            case NAO_ENCONTRADO -> "Pedido não encontrado";
        };
        List<ErroApi.Campo> campos = null;
        if (e instanceof PedidoException.QuantidadeInvalida q) {
            campos = List.of(new ErroApi.Campo(q.campo(), e.getMessage()));
        } else if (e instanceof PedidoException.ItemIndisponivel i) {
            campos = List.of(new ErroApi.Campo("produtoCodigo", i.produtoCodigo() + ": " + e.getMessage()));
        } else if (e instanceof PedidoException.ProdutoFicouIndisponivel i) {
            campos = List.of(new ErroApi.Campo("produtoCodigo", i.produtoCodigo() + ": " + e.getMessage()));
        }
        if (e instanceof PedidoException.TelefoneInvalido) {
            campos = List.of(new ErroApi.Campo("telefone", e.getMessage()));
        }
        if (e instanceof PedidoException.DadosFaltando d) {
            return ResponseEntity.status(status).contentType(PROBLEM_JSON)
                    .body(new ErroApi(status.value(), titulo, e.getMessage(), null, d.pendencias()));
        }
        return resposta(status, titulo, e.getMessage(), campos);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ErroApi> argumentoInvalido(IllegalArgumentException e) {
        return resposta(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage(), null);
    }

    @ExceptionHandler(ProdutoNaoEncontradoException.class)
    ResponseEntity<ErroApi> produtoInexistente(ProdutoNaoEncontradoException e) {
        return resposta(HttpStatus.NOT_FOUND, "Produto não encontrado", "Produto não encontrado.", null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErroApi> corpoIlegivel(HttpMessageNotReadableException e) {
        return resposta(HttpStatus.BAD_REQUEST, "Requisição inválida",
                "Não foi possível ler os dados enviados.", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErroApi> metodoNaoPermitido(HttpRequestMethodNotSupportedException e) {
        return resposta(HttpStatus.METHOD_NOT_ALLOWED, "Operação não permitida",
                "Esta operação não está disponível para este recurso.", null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ErroApi> tipoNaoSuportado(HttpMediaTypeNotSupportedException e) {
        return resposta(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Formato não suportado",
                "Envie os dados em JSON.", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErroApi> tipoDeParametroInvalido(MethodArgumentTypeMismatchException e) {
        if (e.getParameter().hasParameterAnnotation(org.springframework.web.bind.annotation.RequestParam.class)) {
            return resposta(HttpStatus.BAD_REQUEST, "Dados inválidos",
                    "Valor inválido para " + e.getName() + ".", null);
        }
        return resposta(HttpStatus.NOT_FOUND, "Não encontrado", "Recurso não encontrado.", null);
    }
    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErroApi> recursoInexistente(NoResourceFoundException e) {
        return resposta(HttpStatus.NOT_FOUND, "Não encontrado", "Recurso não encontrado.", null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErroApi> inesperado(Exception e) {
        LOG.error("Erro inesperado", e);
        return resposta(HttpStatus.INTERNAL_SERVER_ERROR, "Erro inesperado",
                "Ocorreu um erro inesperado. Tente novamente em instantes.", null);
    }

    private static ResponseEntity<ErroApi> resposta(HttpStatus status, String titulo, String detalhe,
            List<ErroApi.Campo> campos) {
        return ResponseEntity.status(status).contentType(PROBLEM_JSON)
                .body(new ErroApi(status.value(), titulo, detalhe, campos));
    }
}

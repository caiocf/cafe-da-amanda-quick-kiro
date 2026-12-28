package br.com.cafeaurora.web;

import br.com.cafeaurora.aplicacao.CepException;
import br.com.cafeaurora.aplicacao.CepServico;
import br.com.cafeaurora.aplicacao.EnderecoCep;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Consulta de CEP via ViaCEP (7.1 a 7.4). */
@RestController
@RequestMapping("/api/cep")
public class CepController {
    private final CepServico servico;

    public CepController(CepServico servico) {
        this.servico = servico;
    }

    @GetMapping("/{cep}")
    public EnderecoCep buscar(@PathVariable String cep) {
        return servico.buscar(cep);
    }

    @ExceptionHandler(CepException.class)
    ResponseEntity<ErroApi> falha(CepException e) {
        HttpStatus status;
        String titulo;
        if (e instanceof CepException.Invalido) {
            status = HttpStatus.BAD_REQUEST;
            titulo = "CEP inválido";
        } else if (e instanceof CepException.NaoEncontrado) {
            status = HttpStatus.NOT_FOUND;
            titulo = "CEP não encontrado";
        } else {
            status = HttpStatus.BAD_GATEWAY;
            titulo = "Serviço de CEP indisponível";
        }
        return ResponseEntity.status(status).contentType(TratadorDeErros.PROBLEM_JSON)
                .body(new ErroApi(status.value(), titulo, e.getMessage(), null));
    }
}

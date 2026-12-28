package br.com.cafeaurora.web;

import br.com.cafeaurora.aplicacao.CatalogoServico;
import br.com.cafeaurora.dominio.Validacao;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints do catálogo. Não há DELETE (1.4). */
@RestController
@RequestMapping("/api/produtos")
public class ProdutoController {

    static final String MSG_PRECO = "Informe um preço maior que zero, com até duas casas decimais.";

    /** Corpo de cadastro e edição. {@code preco} em reais, como número ou texto (ex.: 12.5 ou "12,50"). */
    public record ProdutoRequisicao(String nome, String categoria, String preco, Boolean disponivel) {
    }

    private final CatalogoServico catalogo;

    public ProdutoController(CatalogoServico catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    public List<ProdutoDto> listar(@RequestParam(name = "busca", required = false) String busca) {
        return catalogo.buscar(busca).stream().map(ProdutoDto::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProdutoDto cadastrar(@RequestBody ProdutoRequisicao corpo) {
        validar(corpo);
        return ProdutoDto.de(catalogo.cadastrar(corpo.nome(), corpo.categoria(), corpo.preco()));
    }

    @PutMapping("/{codigo}")
    public ProdutoDto editar(@PathVariable String codigo, @RequestBody ProdutoRequisicao corpo) {
        validar(corpo);
        // Confirma a existência antes, para que produto inexistente sempre responda 404.
        var atual = catalogo.obter(codigo);
        boolean disponivel = corpo.disponivel() == null ? atual.isDisponivel() : corpo.disponivel();
        return ProdutoDto.de(catalogo.editar(codigo, corpo.nome(), corpo.categoria(), corpo.preco(), disponivel));
    }

    @PostMapping("/{codigo}/desativar")
    public ProdutoDto desativar(@PathVariable String codigo) {
        return ProdutoDto.de(catalogo.desativar(codigo));
    }

    private static void validar(ProdutoRequisicao corpo) {
        List<ErroApi.Campo> campos = new ArrayList<>();
        if (corpo == null) {
            throw new ValidacaoApiException(List.of(
                    new ErroApi.Campo("nome", "Informe o nome do produto."),
                    new ErroApi.Campo("categoria", "Informe a categoria do produto."),
                    new ErroApi.Campo("preco", MSG_PRECO)));
        }
        if (corpo.nome() == null || corpo.nome().isBlank()) {
            campos.add(new ErroApi.Campo("nome", "Informe o nome do produto."));
        }
        if (corpo.categoria() == null || corpo.categoria().isBlank()) {
            campos.add(new ErroApi.Campo("categoria", "Informe a categoria do produto."));
        }
        if (!Validacao.precoValido(corpo.preco())) {
            campos.add(new ErroApi.Campo("preco", MSG_PRECO));
        }
        if (!campos.isEmpty()) {
            throw new ValidacaoApiException(campos);
        }
    }
}

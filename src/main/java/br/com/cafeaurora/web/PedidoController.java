package br.com.cafeaurora.web;

import br.com.cafeaurora.aplicacao.PedidoServico;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.Confirmacao;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosContato;
import br.com.cafeaurora.aplicacao.PedidoServico.EnderecoEntrada;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pagamento;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Situacao;
import java.util.List;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de pedido. O corpo aceita só modalidade, pagamento, nome, observações e itens
 * (produtoCodigo, quantidade). Preço, subtotal, taxa e total enviados são descartados porque a
 * requisição não tem esses campos e campos desconhecidos são ignorados (4.4). Não há endpoint de taxa.
 * A transação do controller mantém os itens carregados até a montagem da resposta.
 */
@RestController
@RequestMapping("/api/pedidos")
@Transactional
public class PedidoController {

    public record ItemRequisicao(String produtoCodigo, String quantidade) {
    }

    /** Endereço de entrega no corpo. Campo ausente não altera o valor atual. */
    public record EnderecoRequisicao(String cep, String rua, String numeroEndereco, String complemento,
            String bairro, String cidade, String uf, String referencia) {
        EnderecoEntrada paraEntrada() {
            return new EnderecoEntrada(cep, rua, numeroEndereco, complemento, bairro, cidade, uf, referencia);
        }
    }

    public record ContatoRequisicao(String clienteNome, String telefone, EnderecoRequisicao endereco) {
    }

    public record PedidoRequisicao(Modalidade modalidade, Pagamento pagamento, String clienteNome,
            String observacoes, List<ItemRequisicao> itens, String telefone, EnderecoRequisicao endereco) {
        DadosRascunho paraDados() {
            List<ItemEntrada> entradas = itens == null ? null
                    : itens.stream().map(i -> i == null ? null : new ItemEntrada(i.produtoCodigo(), i.quantidade()))
                            .toList();
            return new DadosRascunho(modalidade, pagamento, clienteNome, observacoes, entradas, telefone,
                    endereco == null ? null : endereco.paraEntrada());
        }
    }

    private final PedidoServico servico;

    public PedidoController(PedidoServico servico) {
        this.servico = servico;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoDto criar(@RequestBody(required = false) PedidoRequisicao corpo) {
        return dto(servico.criarRascunho(corpo == null ? null : corpo.paraDados()));
    }

    @PutMapping("/{numero}")
    public PedidoDto editar(@PathVariable long numero, @RequestBody PedidoRequisicao corpo) {
        return dto(servico.editarRascunho(numero, corpo.paraDados()));
    }

    @PostMapping("/{numero}/confirmar")
    public PedidoDto confirmar(@PathVariable long numero) {
        Confirmacao c = servico.confirmarComAvisos(numero);
        return PedidoDto.de(c.pedido(), servico.calcular(numero), c.avisos());
    }

    @PatchMapping("/{numero}/contato")
    public PedidoDto contato(@PathVariable long numero, @RequestBody ContatoRequisicao corpo) {
        return dto(servico.atualizarContato(numero, new DadosContato(corpo.clienteNome(), corpo.telefone(),
                corpo.endereco() == null ? null : corpo.endereco().paraEntrada())));
    }

    @GetMapping("/{numero}")
    public PedidoDto obter(@PathVariable long numero) {
        Pedido pedido = servico.obter(numero);
        return PedidoDto.comHistorico(pedido, servico.calcular(numero), servico.detalhe(numero));
    }

    public record SituacaoRequisicao(Situacao para) {
    }

    public record CancelamentoRequisicao(String motivo) {
    }

    @PostMapping("/{numero}/situacao")
    public PedidoDto avancar(@PathVariable long numero, @RequestBody(required = false) SituacaoRequisicao corpo) {
        return dto(servico.avancar(numero, corpo == null ? null : corpo.para()));
    }

    @PostMapping("/{numero}/cancelar")
    public PedidoDto cancelar(@PathVariable long numero,
            @RequestBody(required = false) CancelamentoRequisicao corpo) {
        return dto(servico.cancelar(numero, corpo == null ? null : corpo.motivo()));
    }

    /** Lista por número, com filtros opcionais. Não conflita com {@code /{numero}}: este exige número. */
    @GetMapping
    public List<PedidoDto> listar(@RequestParam(required = false) Situacao situacao,
            @RequestParam(required = false) Modalidade modalidade) {
        return servico.listar(situacao, modalidade).stream().map(this::dto).toList();
    }

    private PedidoDto dto(Pedido pedido) {
        return PedidoDto.de(pedido, servico.calcular(pedido.getNumero()));
    }
}

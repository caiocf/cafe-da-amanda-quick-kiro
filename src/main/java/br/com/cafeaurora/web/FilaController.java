package br.com.cafeaurora.web;

import br.com.cafeaurora.aplicacao.PedidoServico;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Situacao;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Filas de trabalho: cozinha (13.4) e entregas (14.5), só com os campos de exibição. */
@RestController
@RequestMapping("/api/filas")
@Transactional(readOnly = true)
public class FilaController {

    public record ItemCozinha(String produtoNome, int quantidade) {
    }

    public record PedidoCozinha(long numero, List<ItemCozinha> itens, Modalidade modalidade, String observacoes) {
    }

    public record PedidoEntrega(long numero, String clienteNome, String telefone, String endereco,
            String referencia, String observacoes, Situacao situacao) {
    }

    private final PedidoServico servico;

    public FilaController(PedidoServico servico) {
        this.servico = servico;
    }

    @GetMapping("/cozinha")
    public List<PedidoCozinha> cozinha() {
        return servico.filaCozinha().stream().map(FilaController::cozinha).toList();
    }

    @GetMapping("/entregas")
    public List<PedidoEntrega> entregas() {
        return servico.filaEntregas().stream().map(FilaController::entrega).toList();
    }

    private static PedidoCozinha cozinha(Pedido p) {
        List<ItemCozinha> itens = p.getItens().stream()
                .map(i -> new ItemCozinha(i.getProduto().getNome(), i.getQuantidade())).toList();
        return new PedidoCozinha(p.getNumero(), itens, p.getModalidade(), p.getObservacoes());
    }

    private static PedidoEntrega entrega(Pedido p) {
        return new PedidoEntrega(p.getNumero(), p.getClienteNome(), p.getTelefone(), endereco(p),
                p.getReferencia(), p.getObservacoes(), p.getSituacao());
    }

    private static String endereco(Pedido p) {
        StringBuilder sb = new StringBuilder();
        anexar(sb, p.getRua());
        anexar(sb, p.getNumeroEndereco());
        anexar(sb, p.getComplemento());
        anexar(sb, p.getBairro());
        String cidade = p.getCidade() == null ? "" : p.getCidade();
        String uf = p.getUf() == null ? "" : p.getUf();
        anexar(sb, cidade.isBlank() ? uf : uf.isBlank() ? cidade : cidade + "/" + uf);
        anexar(sb, p.getCep() == null || p.getCep().isBlank() ? null : "CEP " + p.getCep());
        return sb.toString();
    }

    private static void anexar(StringBuilder sb, String parte) {
        if (parte != null && !parte.isBlank()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(parte.trim());
        }
    }
}

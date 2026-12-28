package br.com.cafeaurora.web;

import br.com.cafeaurora.dominio.ItemPedido;
import br.com.cafeaurora.dominio.Validacao;
import com.fasterxml.jackson.annotation.JsonInclude;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pagamento;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.dominio.Totais;
import java.util.List;

/**
 * Representação de pedido na API. Valores em centavos, todos calculados pelo servidor.
 * Não há prazo estimado nem campo para alterar a taxa.
 */
public record PedidoDto(long numero, Situacao situacao, Modalidade modalidade, Pagamento pagamento,
        String clienteNome, String observacoes, List<ItemDto> itens, long subtotalCentavos,
        long taxaEntregaCentavos, long totalCentavos, String telefone, String cep, String rua,
        String numeroEndereco, String complemento, String bairro, String cidade, String uf,
        String referencia, List<String> pendencias,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<String> avisos,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<HistoricoDto> historico,
        @JsonInclude(JsonInclude.Include.NON_NULL) String motivoCancelamento) {

    /** Situação e instante (UTC, ISO-8601) de cada mudança (15.6). */
    public record HistoricoDto(Situacao situacao, java.time.Instant registradoEm) {
    }

    static PedidoDto comHistorico(Pedido p, Totais t, br.com.cafeaurora.aplicacao.PedidoServico.Detalhe d) {
        PedidoDto base = de(p, t, null);
        return new PedidoDto(base.numero(), base.situacao(), base.modalidade(), base.pagamento(),
                base.clienteNome(), base.observacoes(), base.itens(), base.subtotalCentavos(),
                base.taxaEntregaCentavos(), base.totalCentavos(), base.telefone(), base.cep(), base.rua(),
                base.numeroEndereco(), base.complemento(), base.bairro(), base.cidade(), base.uf(),
                base.referencia(), base.pendencias(), null,
                d.historico().stream().map(h -> new HistoricoDto(h.getSituacao(), h.getRegistradoEm())).toList(),
                d.motivoCancelamento());
    }

    public record ItemDto(String produtoCodigo, String produtoNome, int quantidade,
            long precoUnitarioCentavos, long subtotalCentavos) {
    }

    /** Em rascunho o preço do item é o do catálogo vigente. Depois de confirmado, é o preço gravado. */
    static PedidoDto de(Pedido p, Totais t) {
        return de(p, t, null);
    }

    /** Pendências só existem em entrega (10.2). {@code avisos} é nulo fora da confirmação. */
    static PedidoDto de(Pedido p, Totais t, List<String> avisos) {
        List<String> pendencias = p.getModalidade() == Modalidade.ENTREGA
                ? Validacao.pendenciasEntrega(p) : List.of();
        List<ItemDto> itens = p.getItens().stream().map(PedidoDto::item).toList();
        return new PedidoDto(p.getNumero(), p.getSituacao(), p.getModalidade(), p.getPagamento(),
                p.getClienteNome(), p.getObservacoes(), itens, t.subtotal().centavos(),
                t.taxa().centavos(), t.total().centavos(), p.getTelefone(), p.getCep(), p.getRua(),
                p.getNumeroEndereco(), p.getComplemento(), p.getBairro(), p.getCidade(), p.getUf(),
                p.getReferencia(), pendencias, avisos, null, null);
    }

    private static ItemDto item(ItemPedido i) {
        long preco = i.getPrecoUnitario().orElse(i.getProduto().getPreco()).centavos();
        return new ItemDto(i.getProduto().getCodigo(), i.getProduto().getNome(), i.getQuantidade(), preco,
                Math.multiplyExact(preco, (long) i.getQuantidade()));
    }
}

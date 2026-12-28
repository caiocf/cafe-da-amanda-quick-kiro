package br.com.cafeaurora.aplicacao;

/**
 * Erro de regra de negócio de pedido, com mensagem em português. A camada web mapeia {@link #tipo()}
 * para 400 (VALIDACAO), 404 (NAO_ENCONTRADO), 409 (CONFLITO) ou 422 (REGRA).
 */
public abstract class PedidoException extends RuntimeException {

    public enum Tipo { VALIDACAO, NAO_ENCONTRADO, CONFLITO, REGRA }

    private final Tipo tipo;

    protected PedidoException(Tipo tipo, String mensagem) {
        super(mensagem);
        this.tipo = tipo;
    }

    public Tipo tipo() {
        return tipo;
    }

    /** Quantidade que não é inteiro maior que zero (400, campo quantidade). */
    public static class QuantidadeInvalida extends PedidoException {
        public QuantidadeInvalida() {
            super(Tipo.VALIDACAO, "A quantidade deve ser um número inteiro maior que zero.");
        }

        public String campo() {
            return "quantidade";
        }
    }

    /** Item de produto indisponível ao incluir ou editar (422). */
    public static class ItemIndisponivel extends PedidoException {
        private final String produtoCodigo;

        public ItemIndisponivel(String produtoCodigo, String nomeProduto) {
            super(Tipo.REGRA, nomeProduto + " está indisponível.");
            this.produtoCodigo = produtoCodigo;
        }

        public String produtoCodigo() {
            return produtoCodigo;
        }
    }

    /** Confirmação de pedido sem itens (422). */
    public static class SemItens extends PedidoException {
        public SemItens() {
            super(Tipo.REGRA, "Inclua ao menos um item.");
        }
    }

    /** Produto ficou indisponível entre a inclusão e a confirmação (422, indica o item afetado). */
    public static class ProdutoFicouIndisponivel extends PedidoException {
        private final String produtoCodigo;

        public ProdutoFicouIndisponivel(String produtoCodigo, String nomeProduto) {
            super(Tipo.REGRA, nomeProduto + " ficou indisponível. Remova o item.");
            this.produtoCodigo = produtoCodigo;
        }

        public String produtoCodigo() {
            return produtoCodigo;
        }
    }

    /** Alteração de itens (ou dados do rascunho) em pedido que já foi confirmado (409). */
    public static class ForaDeRascunho extends PedidoException {
        public ForaDeRascunho(String mensagem) {
            super(Tipo.CONFLITO, mensagem);
        }
    }

    /** Telefone informado que não tem 10 ou 11 dígitos (400, campo telefone). */
    public static class TelefoneInvalido extends PedidoException {
        public TelefoneInvalido() {
            super(Tipo.VALIDACAO, "Informe o telefone com DDD.");
        }
    }

    /** Confirmação recusada por nome, telefone ou endereço faltando (422, com a lista de pendências). */
    public static class DadosFaltando extends PedidoException {
        private final java.util.List<String> pendencias;

        public DadosFaltando(java.util.List<String> pendencias) {
            this("Faltam: " + String.join(", ", pendencias) + ".", pendencias);
        }

        public DadosFaltando(String mensagem, java.util.List<String> pendencias) {
            super(Tipo.REGRA, mensagem);
            this.pendencias = java.util.List.copyOf(pendencias);
        }

        public java.util.List<String> pendencias() {
            return pendencias;
        }
    }

    /** Pedido inexistente (404). */
    public static class NaoEncontrado extends PedidoException {
        public NaoEncontrado() {
            super(Tipo.NAO_ENCONTRADO, "Pedido não encontrado.");
        }
    }

    /** Mudança de situação fora da sequência: pular, repetir ou retroceder (409). */
    public static class TransicaoInvalida extends PedidoException {
        public TransicaoInvalida(String de, String para) {
            super(Tipo.CONFLITO, "Não é possível ir de " + de + " para " + para + ".");
        }
    }

    /** Cancelamento sem motivo ou só com espaços (400, campo motivo). */
    public static class MotivoObrigatorio extends PedidoException {
        public MotivoObrigatorio() {
            super(Tipo.VALIDACAO, "Informe o motivo do cancelamento.");
        }

        public String campo() {
            return "motivo";
        }
    }

    /** Cancelamento de pedido que já saiu para entrega, foi entregue, retirado ou cancelado (409). */
    public static class CancelamentoNaoPermitido extends PedidoException {
        public CancelamentoNaoPermitido() {
            super(Tipo.CONFLITO, "Este pedido não pode mais ser cancelado.");
        }
    }
}

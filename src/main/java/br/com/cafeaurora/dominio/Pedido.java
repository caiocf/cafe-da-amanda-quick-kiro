package br.com.cafeaurora.dominio;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Pedido. Em rascunho guarda só produto e quantidade. A confirmação grava preço unitário, taxa,
 * subtotal e total, e depois disso o pedido só lê os valores gravados (9.1, 9.5).
 */
@Entity
@Table(name = "pedido")
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "pedido_numero_seq")
    @SequenceGenerator(name = "pedido_numero_seq", sequenceName = "pedido_numero_seq",
            initialValue = 1, allocationSize = 1)
    @Column(name = "numero", nullable = false, updatable = false)
    private Long numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false)
    private Situacao situacao = Situacao.RASCUNHO;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false)
    private Modalidade modalidade = Modalidade.RETIRADA;

    @Column(name = "cliente_nome")
    private String clienteNome;

    @Column(name = "telefone")
    private String telefone;

    @Enumerated(EnumType.STRING)
    @Column(name = "pagamento")
    private Pagamento pagamento;

    @Column(name = "observacoes")
    private String observacoes;

    @Column(name = "cep")
    private String cep;
    @Column(name = "rua")
    private String rua;
    @Column(name = "numero_endereco")
    private String numeroEndereco;
    @Column(name = "complemento")
    private String complemento;
    @Column(name = "bairro")
    private String bairro;
    @Column(name = "cidade")
    private String cidade;
    @Column(name = "uf")
    private String uf;
    @Column(name = "referencia")
    private String referencia;

    @Column(name = "taxa_entrega_centavos")
    private Long taxaEntregaCentavos;
    @Column(name = "subtotal_centavos")
    private Long subtotalCentavos;
    @Column(name = "total_centavos")
    private Long totalCentavos;

    @Column(name = "motivo_cancelamento")
    private String motivoCancelamento;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @OneToMany(mappedBy = "pedido", cascade = {CascadeType.PERSIST, CascadeType.MERGE}, orphanRemoval = true)
    private List<ItemPedido> itens = new ArrayList<>();

    protected Pedido() {
        // exigido pelo JPA
    }

    /** Cria um rascunho. O número vem da sequência {@code pedido_numero_seq} ao persistir (3.2). */
    public Pedido(Instant criadoEm) {
        this.criadoEm = criadoEm;
    }

    /** Só para testes de domínio sem banco: o número fixo não pode ser persistido com este construtor. */
    Pedido(long numero, Instant criadoEm) {
        this.numero = numero;
        this.criadoEm = criadoEm;
    }

    // ---- itens e dados que só mudam em rascunho (3.6) ----

    private void exigirRascunho() {
        if (situacao != Situacao.RASCUNHO) {
            throw new IllegalStateException("Itens só podem ser alterados antes da confirmação.");
        }
    }

    public ItemPedido adicionarItem(Produto produto, int quantidade) {
        exigirRascunho();
        ItemPedido item = new ItemPedido(this, produto, quantidade);
        itens.add(item);
        return item;
    }

    public void removerItem(ItemPedido item) {
        exigirRascunho();
        itens.remove(item);
    }

    public void alterarQuantidade(ItemPedido item, int quantidade) {
        exigirRascunho();
        if (!itens.contains(item)) {
            throw new IllegalArgumentException("Item não pertence ao pedido.");
        }
        item.definirQuantidade(quantidade);
    }

    public void definirModalidade(Modalidade modalidade) {
        exigirRascunho();
        if (modalidade == null) {
            throw new IllegalArgumentException("Informe a modalidade.");
        }
        this.modalidade = modalidade;
    }

    public void definirPagamento(Pagamento pagamento) {
        exigirRascunho();
        this.pagamento = pagamento;
    }

    public void definirObservacoes(String observacoes) {
        exigirRascunho();
        this.observacoes = observacoes;
    }

    // ---- dados de contato: podem ser completados depois da confirmação (10.4) ----

    public void definirCliente(String nome, String telefone) {
        this.clienteNome = nome;
        this.telefone = telefone;
    }

    public void definirEndereco(String cep, String rua, String numero, String complemento,
            String bairro, String cidade, String uf, String referencia) {
        this.cep = cep;
        this.rua = rua;
        this.numeroEndereco = numero;
        this.complemento = complemento;
        this.bairro = bairro;
        this.cidade = cidade;
        this.uf = uf;
        this.referencia = referencia;
    }

    // ---- confirmação ----

    /**
     * Grava preço unitário de cada item, taxa, subtotal e total, e passa a situação para CONFIRMADO.
     *
     * @param catalogo     preços vigentes neste instante
     * @param taxaEntrega  valor da taxa de entrega em vigor (normalmente {@link Calculo#TAXA_ENTREGA});
     *                     aplicada só se a modalidade é entrega, em retirada a taxa gravada é zero
     */
    public void confirmar(Catalogo catalogo, Dinheiro taxaEntrega) {
        if (situacao != Situacao.RASCUNHO) {
            throw new IllegalStateException("O pedido já foi confirmado.");
        }
        if (itens.isEmpty()) {
            throw new IllegalStateException("Inclua ao menos um item.");
        }
        Dinheiro subtotal = Dinheiro.ZERO;
        List<Dinheiro> precos = new ArrayList<>();
        for (ItemPedido item : itens) {
            Dinheiro preco = catalogo.precoDe(item.getProduto().getCodigo())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto fora do catálogo: " + item.getProduto().getCodigo()));
            precos.add(preco);
            subtotal = subtotal.mais(preco.vezes(item.getQuantidade()));
        }
        Dinheiro taxa = Calculo.taxaPara(modalidade, taxaEntrega);
        for (int i = 0; i < itens.size(); i++) {
            itens.get(i).fixarPreco(precos.get(i));
        }
        this.taxaEntregaCentavos = taxa.centavos();
        this.subtotalCentavos = subtotal.centavos();
        this.totalCentavos = subtotal.mais(taxa).centavos();
        this.situacao = Situacao.CONFIRMADO;
    }

    // ---- andamento e cancelamento (a validação do fluxo fica no serviço) ----

    /** Passa para a próxima situação do fluxo. Não serve para confirmar nem cancelar. */
    public void mudarSituacao(Situacao nova) {
        if (nova == null || nova == Situacao.RASCUNHO || nova == Situacao.CONFIRMADO
                || nova == Situacao.CANCELADO) {
            throw new IllegalArgumentException("Situação não permitida: " + nova);
        }
        this.situacao = nova;
    }

    /** Cancela o pedido gravando o motivo (já aparado). Os demais dados ficam como estão. */
    public void cancelar(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Informe o motivo do cancelamento.");
        }
        this.motivoCancelamento = motivo;
        this.situacao = Situacao.CANCELADO;
    }

    /** Falso em rascunho e em rascunho cancelado, que nunca foram confirmados. */
    boolean temValoresGravados() {
        return taxaEntregaCentavos != null && subtotalCentavos != null && totalCentavos != null;
    }

    /** Valores gravados na confirmação. Falha em rascunho. */
    Totais totaisGravados() {
        if (taxaEntregaCentavos == null || subtotalCentavos == null || totalCentavos == null) {
            throw new IllegalStateException("O pedido não tem valores gravados.");
        }
        return new Totais(new Dinheiro(subtotalCentavos), new Dinheiro(taxaEntregaCentavos),
                new Dinheiro(totalCentavos));
    }

    /** Totais do pedido: rascunho usa o catálogo vigente, os demais usam só os valores gravados. */
    public Totais totais(Catalogo catalogoVigente) {
        return Calculo.calcular(this, catalogoVigente);
    }

    /** Taxa gravada na confirmação; vazio em rascunho. */
    public Optional<Dinheiro> getTaxaEntrega() {
        return Optional.ofNullable(taxaEntregaCentavos).map(Dinheiro::new);
    }

    // ---- leitura ----

    public Long getNumero() {
        return numero;
    }

    public Situacao getSituacao() {
        return situacao;
    }

    public Modalidade getModalidade() {
        return modalidade;
    }

    public String getClienteNome() {
        return clienteNome;
    }

    public String getTelefone() {
        return telefone;
    }

    public Pagamento getPagamento() {
        return pagamento;
    }

    public String getObservacoes() {
        return observacoes;
    }

    public String getCep() {
        return cep;
    }

    public String getRua() {
        return rua;
    }

    public String getNumeroEndereco() {
        return numeroEndereco;
    }

    public String getComplemento() {
        return complemento;
    }

    public String getBairro() {
        return bairro;
    }

    public String getCidade() {
        return cidade;
    }

    public String getUf() {
        return uf;
    }

    public String getReferencia() {
        return referencia;
    }

    public String getMotivoCancelamento() {
        return motivoCancelamento;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public List<ItemPedido> getItens() {
        return Collections.unmodifiableList(itens);
    }
}

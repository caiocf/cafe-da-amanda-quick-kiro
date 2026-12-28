package br.com.cafeaurora.aplicacao;

import br.com.cafeaurora.dominio.Calculo;
import br.com.cafeaurora.dominio.Catalogo;
import br.com.cafeaurora.dominio.Filas;
import br.com.cafeaurora.dominio.FluxoSituacao;
import br.com.cafeaurora.dominio.HistoricoSituacao;
import br.com.cafeaurora.dominio.HorarioAtendimento;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pagamento;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.dominio.Totais;
import br.com.cafeaurora.dominio.Validacao;
import br.com.cafeaurora.infra.HistoricoSituacaoRepositorio;
import br.com.cafeaurora.infra.PedidoRepositorio;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Criação e edição de rascunho, recálculo e confirmação. O servidor é a autoridade dos valores:
 * as entradas aceitam só produto e quantidade, então preço, subtotal, taxa e total enviados pelo
 * cliente nunca chegam aqui (4.4).
 */
@Service
public class PedidoServico {

    /** Item pedido pelo cliente. A quantidade vem como texto para recusar "1,5", "abc" ou "0" (4.2). */
    public record ItemEntrada(String produtoCodigo, String quantidade) {
    }

    /** Dados editáveis do rascunho. Campo nulo em modalidade, pagamento ou itens significa não alterar. */
    public record DadosRascunho(Modalidade modalidade, Pagamento pagamento, String clienteNome,
            String observacoes, List<ItemEntrada> itens, String telefone, EnderecoEntrada endereco) {

        /** Sem telefone e sem endereço: esses dados ficam como estão. */
        public DadosRascunho(Modalidade modalidade, Pagamento pagamento, String clienteNome,
                String observacoes, List<ItemEntrada> itens) {
            this(modalidade, pagamento, clienteNome, observacoes, itens, null, null);
        }
    }

    /** Campos de endereço. Campo nulo significa não alterar; texto em branco limpa o campo. */
    public record EnderecoEntrada(String cep, String rua, String numero, String complemento, String bairro,
            String cidade, String uf, String referencia) {
    }

    /** Dados de contato que podem ser completados mesmo depois de confirmar (10.4). Nulo significa não alterar. */
    public record DadosContato(String clienteNome, String telefone, EnderecoEntrada endereco) {
    }

    /** Resultado da confirmação: o pedido e os avisos que não bloqueiam (11.1, 11.2). */
    public record Confirmacao(Pedido pedido, List<String> avisos) {
    }

    /** Pedido com o histórico de situações em ordem cronológica e o motivo de cancelamento (15.6, 12.7). */
    public record Detalhe(Pedido pedido, List<HistoricoSituacao> historico) {
        public String motivoCancelamento() {
            return pedido.getMotivoCancelamento();
        }
    }

    static final String AVISO_FORA_DO_HORARIO = "Fora do horário de atendimento (8h às 18h).";

    private final PedidoRepositorio pedidos;
    private final ProdutoRepositorio produtos;
    private final HistoricoSituacaoRepositorio historico;
    private final Clock relogio;

    public PedidoServico(PedidoRepositorio pedidos, ProdutoRepositorio produtos,
            HistoricoSituacaoRepositorio historico, Clock relogio) {
        this.pedidos = pedidos;
        this.produtos = produtos;
        this.historico = historico;
        this.relogio = relogio;
    }

    /** Cria um rascunho com número único e crescente (3.1, 3.2). */
    @Transactional
    public Pedido criarRascunho(DadosRascunho dados) {
        Pedido pedido = new Pedido(relogio.instant());
        if (dados != null) {
            aplicar(pedido, dados);
        }
        return pedidos.save(pedido);
    }

    /**
     * Altera o rascunho. Se a lista de itens é informada, ela substitui os itens atuais. Qualquer item
     * inválido recusa a operação inteira e o pedido fica como estava (4.1, 4.2, 3.6).
     */
    @Transactional
    public Pedido editarRascunho(long numero, DadosRascunho dados) {
        Pedido pedido = buscar(numero);
        exigirRascunho(pedido, "Itens só podem ser alterados antes da confirmação.");
        aplicar(pedido, dados);
        return pedidos.save(pedido);
    }

    /** Totais do pedido: rascunho usa o catálogo vigente, os demais usam só os valores gravados (3.4, 9.5). */
    @Transactional(readOnly = true)
    public Totais calcular(long numero) {
        return buscar(numero).totais(Catalogo.de(produtos.findAll()));
    }

    /**
     * Confirma o rascunho: grava preços, taxa ({@link Calculo#TAXA_ENTREGA} em entrega), subtotal e total,
     * e registra a situação "confirmado" no histórico na mesma transação (9.1, 3.5).
     */
    @Transactional
    public Pedido confirmar(long numero) {
        return confirmarComAvisos(numero).pedido();
    }

    /** Igual a {@link #confirmar(long)}, e devolve também o aviso de horário, que nunca bloqueia (11.1, 11.2). */
    @Transactional
    public Confirmacao confirmarComAvisos(long numero) {
        Pedido pedido = buscar(numero);
        exigirRascunho(pedido, "O pedido já foi confirmado.");
        if (pedido.getItens().isEmpty()) {
            throw new PedidoException.SemItens();
        }
        exigirContato(pedido);
        pedido.getItens().forEach(item -> {
            Produto produto = produtos.findById(item.getProduto().getCodigo())
                    .orElseThrow(() -> new ProdutoNaoEncontradoException(item.getProduto().getCodigo()));
            if (!produto.isDisponivel()) {
                throw new PedidoException.ProdutoFicouIndisponivel(produto.getCodigo(), produto.getNome());
            }
        });
        pedido.confirmar(Catalogo.de(produtos.findAll()), Calculo.TAXA_ENTREGA);
        Instant agora = relogio.instant();
        historico.save(new HistoricoSituacao(pedido, Situacao.CONFIRMADO, agora));
        List<String> avisos = HorarioAtendimento.dentro(agora) ? List.of() : List.of(AVISO_FORA_DO_HORARIO);
        return new Confirmacao(pedidos.save(pedido), avisos);
    }

    /**
     * Completa nome, telefone e endereço em qualquer situação exceto cancelado (10.4). Em retirada o
     * endereço é descartado (6.3, 6.4). Telefone informado e inválido é recusado (5.2).
     */
    @Transactional
    public Pedido atualizarContato(long numero, DadosContato dados) {
        Pedido pedido = buscar(numero);
        if (pedido.getSituacao() == Situacao.CANCELADO) {
            throw new PedidoException.ForaDeRascunho("Pedido cancelado não pode ser alterado.");
        }
        if (dados.telefone() != null && !dados.telefone().isBlank()
                && !Validacao.telefoneValido(dados.telefone())) {
            throw new PedidoException.TelefoneInvalido();
        }
        aplicarContato(pedido, dados.clienteNome(), dados.telefone(), dados.endereco());
        return pedidos.save(pedido);
    }

    @Transactional(readOnly = true)
    public Pedido obter(long numero) {
        return buscar(numero);
    }

    @Transactional(readOnly = true)
    public List<HistoricoSituacao> historico(long numero) {
        buscar(numero);
        return historico.findByPedidoNumeroOrderByIdAsc(numero);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long numero) {
        Pedido pedido = buscar(numero);
        return new Detalhe(pedido, historico.findByPedidoNumeroOrderByIdAsc(numero));
    }

    /**
     * Avança para a situação seguinte da modalidade. Recusa pular, repetir e retroceder (409). Entrega
     * incompleta não sai para entrega (422, com as pendências). Cada mudança aceita grava o histórico
     * na mesma transação; recusas não gravam nada (12.1, 12.2, 12.3, 12.7, 12.8).
     */
    @Transactional
    public Pedido avancar(long numero, Situacao para) {
        Pedido pedido = buscar(numero);
        Situacao de = pedido.getSituacao();
        if (para == null || para == Situacao.CANCELADO
                || !FluxoSituacao.transicaoValida(pedido.getModalidade(), de, para)) {
            throw new PedidoException.TransicaoInvalida(rotulo(de), para == null ? "nada" : rotulo(para));
        }
        if (para == Situacao.SAIU_PARA_ENTREGA) {
            List<String> pendencias = Validacao.pendenciasEntrega(pedido);
            if (!pendencias.isEmpty()) {
                throw new PedidoException.DadosFaltando(
                        "Complete os dados de entrega antes de sair: " + String.join(", ", pendencias) + ".",
                        pendencias);
            }
        }
        pedido.mudarSituacao(para);
        historico.save(new HistoricoSituacao(pedido, para, relogio.instant()));
        return pedidos.save(pedido);
    }

    /** Cancela com motivo obrigatório, enquanto o fluxo permitir. O pedido continua consultável (15.1 a 15.7). */
    @Transactional
    public Pedido cancelar(long numero, String motivo) {
        Pedido pedido = buscar(numero);
        if (motivo == null || motivo.isBlank()) {
            throw new PedidoException.MotivoObrigatorio();
        }
        if (!FluxoSituacao.podeCancelar(pedido.getModalidade(), pedido.getSituacao())) {
            throw new PedidoException.CancelamentoNaoPermitido();
        }
        pedido.cancelar(motivo.trim());
        historico.save(new HistoricoSituacao(pedido, Situacao.CANCELADO, relogio.instant()));
        return pedidos.save(pedido);
    }

    /** Lista pedidos, inclusive cancelados, por número. Filtros nulos são ignorados e combinam entre si. */
    @Transactional(readOnly = true)
    public List<Pedido> listar(Situacao situacao, Modalidade modalidade) {
        return pedidos.findAll().stream()
                .filter(p -> situacao == null || p.getSituacao() == situacao)
                .filter(p -> modalidade == null || p.getModalidade() == modalidade)
                .sorted(java.util.Comparator.comparing(Pedido::getNumero))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Pedido> filaCozinha() {
        return Filas.cozinha(pedidos.findAll());
    }

    @Transactional(readOnly = true)
    public List<Pedido> filaEntregas() {
        return Filas.entregas(pedidos.findAll());
    }

    // ---- internos ----

    private static String rotulo(Situacao s) {
        return switch (s) {
            case RASCUNHO -> "Rascunho";
            case CONFIRMADO -> "Confirmado";
            case EM_PREPARO -> "Em preparo";
            case PRONTO -> "Pronto";
            case SAIU_PARA_ENTREGA -> "Saiu para entrega";
            case ENTREGUE -> "Entregue";
            case RETIRADO -> "Retirado";
            case CANCELADO -> "Cancelado";
        };
    }


    private Pedido buscar(long numero) {
        return pedidos.findById(numero).orElseThrow(PedidoException.NaoEncontrado::new);
    }

    /** Nome, telefone válido e, na entrega, endereço completo (5.1, 10.1). */
    private static void exigirContato(Pedido pedido) {
        boolean semNome = pedido.getClienteNome() == null || pedido.getClienteNome().isBlank();
        if (pedido.getModalidade() == Modalidade.ENTREGA) {
            List<String> faltas = new ArrayList<>();
            if (semNome) {
                faltas.add("nome");
            }
            faltas.addAll(Validacao.pendenciasEntrega(pedido));
            if (!faltas.isEmpty()) {
                throw new PedidoException.DadosFaltando(faltas);
            }
        } else if (semNome) {
            throw new PedidoException.DadosFaltando("Informe o nome do cliente.", List.of("nome"));
        } else if (!Validacao.telefoneValido(pedido.getTelefone())) {
            throw new PedidoException.DadosFaltando("Informe o telefone com DDD.", List.of("telefone"));
        }
    }

    private static String mesclar(String atual, String novo) {
        return novo == null ? atual : novo.trim();
    }

    /** Aplica nome, telefone e endereço; em retirada o endereço é sempre limpo. */
    private static void aplicarContato(Pedido pedido, String nome, String telefone, EnderecoEntrada e) {
        if (nome != null || telefone != null) {
            pedido.definirCliente(mesclar(pedido.getClienteNome(), nome), mesclar(pedido.getTelefone(), telefone));
        }
        if (pedido.getModalidade() == Modalidade.RETIRADA) {
            pedido.definirEndereco(null, null, null, null, null, null, null, null);
        } else if (e != null) {
            pedido.definirEndereco(mesclar(pedido.getCep(), e.cep()), mesclar(pedido.getRua(), e.rua()),
                    mesclar(pedido.getNumeroEndereco(), e.numero()),
                    mesclar(pedido.getComplemento(), e.complemento()), mesclar(pedido.getBairro(), e.bairro()),
                    mesclar(pedido.getCidade(), e.cidade()), mesclar(pedido.getUf(), e.uf()),
                    mesclar(pedido.getReferencia(), e.referencia()));
        }
    }

    private static void exigirRascunho(Pedido pedido, String mensagem) {
        if (pedido.getSituacao() != Situacao.RASCUNHO) {
            throw new PedidoException.ForaDeRascunho(mensagem);
        }
    }

    /** Valida todos os itens antes de alterar qualquer coisa. */
    private void aplicar(Pedido pedido, DadosRascunho dados) {
        List<Produto> novosProdutos = new ArrayList<>();
        List<Integer> quantidades = new ArrayList<>();
        if (dados.itens() != null) {
            for (ItemEntrada entrada : dados.itens()) {
                if (entrada == null || !Validacao.quantidadeValida(entrada.quantidade())) {
                    throw new PedidoException.QuantidadeInvalida();
                }
                Produto produto = produtos.findById(entrada.produtoCodigo() == null ? "" : entrada.produtoCodigo())
                        .orElseThrow(() -> new ProdutoNaoEncontradoException(entrada.produtoCodigo()));
                if (!produto.isDisponivel()) {
                    throw new PedidoException.ItemIndisponivel(produto.getCodigo(), produto.getNome());
                }
                novosProdutos.add(produto);
                quantidades.add(Integer.parseInt(entrada.quantidade().trim()));
            }
        }
        if (dados.modalidade() != null) {
            pedido.definirModalidade(dados.modalidade());
        }
        if (dados.pagamento() != null) {
            pedido.definirPagamento(dados.pagamento());
        }
        if (dados.observacoes() != null) {
            pedido.definirObservacoes(dados.observacoes());
        }
        aplicarContato(pedido, dados.clienteNome(), dados.telefone(), dados.endereco());
        if (dados.itens() != null) {
            new ArrayList<>(pedido.getItens()).forEach(pedido::removerItem);
            for (int i = 0; i < novosProdutos.size(); i++) {
                pedido.adicionarItem(novosProdutos.get(i), quantidades.get(i));
            }
        }
    }
}

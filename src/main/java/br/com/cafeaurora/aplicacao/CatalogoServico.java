package br.com.cafeaurora.aplicacao;

import br.com.cafeaurora.dominio.Dinheiro;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Validacao;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro, edição, desativação e busca de produtos. Não existe exclusão (1.4). */
@Service
public class CatalogoServico {

    private static final Pattern CODIGO = Pattern.compile("P(\\d+)");
    static final String MSG_PRECO = "Informe um preço maior que zero, com até duas casas decimais.";

    private final ProdutoRepositorio produtos;

    public CatalogoServico(ProdutoRepositorio produtos) {
        this.produtos = produtos;
    }

    /** Cadastra com código único (P06, P07...). Lança IllegalArgumentException se os dados forem inválidos (1.1, 1.6). */
    @Transactional
    public synchronized Produto cadastrar(String nome, String categoria, String preco) {
        Dinheiro valor = converterPreco(preco);
        Produto produto = new Produto(proximoCodigo(), nome, categoria, valor, true);
        return produtos.save(produto);
    }

    /** Edita nome, categoria, preço e disponibilidade (1.2). */
    @Transactional
    public Produto editar(String codigo, String nome, String categoria, String preco, boolean disponivel) {
        Produto produto = obter(codigo);
        produto.editar(nome, categoria, converterPreco(preco), disponivel);
        return produtos.save(produto);
    }

    /** Marca como indisponível e mantém o registro (1.3). */
    @Transactional
    public Produto desativar(String codigo) {
        Produto produto = obter(codigo);
        produto.desativar();
        return produtos.save(produto);
    }

    @Transactional(readOnly = true)
    public Produto obter(String codigo) {
        return produtos.findById(codigo).orElseThrow(() -> new ProdutoNaoEncontradoException(codigo));
    }

    /** Lista todos se o trecho for vazio. Senão filtra pelo trecho do nome, sem caixa e acento (1.5). */
    @Transactional(readOnly = true)
    public List<Produto> buscar(String trecho) {
        String t = trecho == null ? "" : trecho.trim();
        return produtos.findAll().stream()
                .filter(p -> t.isEmpty() || p.nomeContem(t))
                .sorted(Comparator.comparingLong(CatalogoServico::numero).thenComparing(Produto::getCodigo))
                .toList();
    }

    private String proximoCodigo() {
        long maior = produtos.findAll().stream().mapToLong(CatalogoServico::numero).max().orElse(0);
        return String.format("P%02d", maior + 1);
    }

    private static long numero(Produto p) {
        Matcher m = CODIGO.matcher(p.getCodigo());
        return m.matches() ? Long.parseLong(m.group(1)) : Long.MAX_VALUE;
    }

    private static Dinheiro converterPreco(String preco) {
        if (!Validacao.precoValido(preco)) {
            throw new IllegalArgumentException(MSG_PRECO);
        }
        return Dinheiro.deTexto(preco);
    }
}

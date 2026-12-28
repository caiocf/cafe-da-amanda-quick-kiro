package br.com.cafeaurora.aplicacao;
import static org.assertj.core.api.Assertions.assertThat;
import br.com.cafeaurora.AuroraApplication;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
/**
 * Feature: sistema-pedidos-cafe-aurora, Property 16: Identificadores únicos
 *
 * <p><b>Validates: Requirements 1.1, 3.1, 3.2</b>
 *
 * <p>A propriedade completa fala em sequências intercaladas com cancelamentos. O cancelamento ainda não
 * existe no serviço (entrega 4), então a sequência aqui mistura apenas as operações disponíveis: cadastrar
 * produto e criar pedido. Quando o cancelamento existir, basta incluir uma terceira operação; a verificação
 * de "nunca reutilizado" já compara cada identificador com todos os emitidos antes, em qualquer iteração.
 *
 * <p>Usa o contexto Spring real (sequência do banco H2 em memória), sem mocks. O contexto é iniciado
 * manualmente porque o jqwik não injeta beans do Spring.
 */
class IdentificadoresUnicosPropertyTest {
    private enum Operacao { CADASTRAR_PRODUTO, CRIAR_PEDIDO }
    private static ConfigurableApplicationContext contexto;
    private static CatalogoServico catalogo;
    private static PedidoServico pedidos;
    /** Tudo o que já foi emitido durante a execução: base para checar que nada se repete nem é reutilizado. */
    private static final Set<String> CODIGOS_EMITIDOS = new HashSet<>();
    private static final Set<Long> NUMEROS_EMITIDOS = new HashSet<>();
    private static synchronized void iniciar() {
        if (contexto != null) {
            return;
        }
        contexto = new SpringApplicationBuilder(AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:identificadores-unicos;DB_CLOSE_DELAY=-1");
        catalogo = contexto.getBean(CatalogoServico.class);
        pedidos = contexto.getBean(PedidoServico.class);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> contexto.close()));
        // Códigos do catálogo inicial contam como já emitidos.
        catalogo.buscar("").forEach(p -> CODIGOS_EMITIDOS.add(p.getCodigo()));
    }
    @Provide
    Arbitrary<List<Operacao>> sequencias() {
        return Arbitraries.of(Operacao.values()).list().ofMinSize(1).ofMaxSize(20);
    }
    @Property(tries = 100)
    void codigosENumerosSaoDistintosENuncaReutilizados(@ForAll("sequencias") List<Operacao> sequencia) {
        iniciar();
        List<String> codigos = new ArrayList<>();
        List<Long> numeros = new ArrayList<>();
        for (Operacao op : sequencia) {
            if (op == Operacao.CADASTRAR_PRODUTO) {
                Produto p = catalogo.cadastrar("Produto " + codigos.size(), "Categoria", "5,00");
                codigos.add(p.getCodigo());
            } else {
                Pedido pedido = pedidos.criarRascunho(null);
                numeros.add(pedido.getNumero());
            }
        }
        assertThat(codigos).doesNotHaveDuplicates();
        assertThat(numeros).doesNotHaveDuplicates();
        synchronized (IdentificadoresUnicosPropertyTest.class) {
            // Nenhum identificador desta sequência pode ter sido emitido antes (nunca reutilizado).
            assertThat(Collections.disjoint(codigos, CODIGOS_EMITIDOS)).isTrue();
            assertThat(Collections.disjoint(numeros, NUMEROS_EMITIDOS)).isTrue();
            CODIGOS_EMITIDOS.addAll(codigos);
            NUMEROS_EMITIDOS.addAll(numeros);
        }
    }
}

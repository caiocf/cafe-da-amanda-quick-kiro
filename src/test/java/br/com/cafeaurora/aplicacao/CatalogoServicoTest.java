package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.infra.CargaInicial;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:catalogo")
@Transactional
class CatalogoServicoTest {

    @Autowired CatalogoServico servico;
    @Autowired CargaInicial carga;
    @Autowired ProdutoRepositorio repo;

    @Test
    void cargaInicialTemCincoProdutosECroissantIndisponivel() {
        assertThat(servico.buscar("")).extracting(Produto::getCodigo)
                .containsExactly("P01", "P02", "P03", "P04", "P05");
        assertThat(servico.obter("P05").isDisponivel()).isFalse();
        assertThat(servico.obter("P02").getPreco().centavos()).isEqualTo(1200);
    }

    @Test
    void cargaNaoRecarregaComBaseNaoVazia() {
        servico.desativar("P01");
        assertThat(carga.carregarSeVazio()).isFalse();
        assertThat(repo.count()).isEqualTo(5);
        assertThat(servico.obter("P01").isDisponivel()).isFalse();
    }

    @Test
    void cadastraComCodigoUnicoEdita() {
        Produto a = servico.cadastrar("Suco", "Bebidas", "8,50");
        Produto b = servico.cadastrar("Torta", "Doces", "10");
        assertThat(a.getCodigo()).isEqualTo("P06");
        assertThat(b.getCodigo()).isEqualTo("P07");
        Produto e = servico.editar("P06", "Suco de laranja", "Bebidas", "9.00", false);
        assertThat(e.getPreco().centavos()).isEqualTo(900);
        assertThat(e.isDisponivel()).isFalse();
    }

    @Test
    void rejeitaPrecoInvalido() {
        assertThatThrownBy(() -> servico.cadastrar("X", "Y", "0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servico.editar("P01", "Espresso", "Bebidas", "1,234", true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void desativaMantendoRegistroEBuscaSemCaixaEAcento() {
        servico.desativar("P02");
        assertThat(servico.obter("P02").isDisponivel()).isFalse();
        assertThat(servico.buscar("CAP")).extracting(Produto::getCodigo).containsExactly("P02");
        assertThat(servico.buscar("pao de")).extracting(Produto::getCodigo).containsExactly("P03");
        assertThatThrownBy(() -> servico.desativar("P99")).isInstanceOf(ProdutoNaoEncontradoException.class);
    }
}

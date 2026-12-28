package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.dominio.Validacao;
import br.com.cafeaurora.infra.ViaCepClient;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/** Feature: sistema-pedidos-cafe-aurora, Property 7: Validação de telefone e CEP. */
class TelefoneCepPropertyTest {

    /** Textos livres com dígitos, separadores aceitos, e caracteres que não são separadores. */
    @Provide
    Arbitrary<String> textos() {
        Arbitrary<String> aleatorio = Arbitraries.strings().withChars("0123456789 ()-+.ab\t").ofMaxLength(16);
        // Garante boa cobertura das fronteiras de 9 a 12 dígitos com separadores permitidos.
        Arbitrary<String> comSeparadores = Arbitraries.integers().between(0, 14).flatMap(n ->
                Arbitraries.strings().withChars("0123456789").ofLength(n).flatMap(d ->
                        Arbitraries.strings().withChars(" ()-").ofMaxLength(5).map(s -> intercalar(d, s))));
        return Arbitraries.oneOf(aleatorio, comSeparadores, Arbitraries.strings().ofMaxLength(12));
    }

    private static String intercalar(String digitos, String separadores) {
        StringBuilder sb = new StringBuilder(separadores);
        for (int i = 0; i < digitos.length(); i++) {
            sb.insert(Math.min(sb.length(), (i * 2) % (sb.length() + 1)), digitos.charAt(i));
        }
        return sb.toString();
    }

    private static boolean soDigitosAscii(String s) {
        return !s.isEmpty() && s.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** Contador de consultas: substitui o cliente HTTP, sem rede. */
    private static final class ClienteContador extends ViaCepClient {
        final AtomicInteger consultas = new AtomicInteger();

        ClienteContador() {
            super("http://127.0.0.1:1/{cep}", 100);
        }

        @Override
        public Optional<EnderecoCep> consultar(String cep) {
            consultas.incrementAndGet();
            return Optional.empty();
        }
    }

    /** **Validates: Requirements 5.2** */
    @Property(tries = 200)
    void telefoneValidoSseDezOuOnzeDigitosIgnorandoSeparadores(@ForAll("textos") String texto) {
        String limpo = texto.replace(" ", "").replace("(", "").replace(")", "").replace("-", "");
        boolean esperado = soDigitosAscii(limpo) && (limpo.length() == 10 || limpo.length() == 11);
        assertThat(Validacao.telefoneValido(texto)).isEqualTo(esperado);
    }

    /** **Validates: Requirements 7.1** */
    @Property(tries = 200)
    void cepValidoSseExatamenteOitoDigitos(@ForAll("textos") String texto) {
        boolean esperado = texto.length() == 8 && soDigitosAscii(texto);
        assertThat(Validacao.cepValido(texto)).isEqualTo(esperado);
    }

    /** **Validates: Requirements 7.1** */
    @Property(tries = 200)
    void cepInvalidoNuncaConsultaServicoDeCep(@ForAll("textos") String texto) {
        ClienteContador cliente = new ClienteContador();
        CepServico servico = new CepServico(cliente);
        if (Validacao.cepValido(texto)) {
            assertThatThrownBy(() -> servico.buscar(texto)).isInstanceOf(CepException.NaoEncontrado.class);
            assertThat(cliente.consultas.get()).isEqualTo(1);
        } else {
            assertThatThrownBy(() -> servico.buscar(texto)).isInstanceOf(CepException.Invalido.class);
            assertThat(cliente.consultas.get()).isZero();
        }
    }

    /** **Validates: Requirements 7.1** */
    @Property(tries = 100)
    void cepNuloNuncaConsultaServicoDeCep() {
        ClienteContador cliente = new ClienteContador();
        assertThatThrownBy(() -> new CepServico(cliente).buscar(null)).isInstanceOf(CepException.Invalido.class);
        assertThat(cliente.consultas.get()).isZero();
    }
}

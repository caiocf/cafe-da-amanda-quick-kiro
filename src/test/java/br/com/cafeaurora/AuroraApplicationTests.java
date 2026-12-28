package br.com.cafeaurora;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:smoke")
class AuroraApplicationTests {

    @Value("${server.port}")
    int porta;

    @Value("${server.address}")
    String endereco;

    @Test
    void contextoSobeComPortaEEnderecoLocais() {
        assertThat(porta).isEqualTo(8082);
        assertThat(endereco).isEqualTo("127.0.0.1");
    }
}

package br.com.cafeaurora.infra;

import br.com.cafeaurora.aplicacao.CepException;
import br.com.cafeaurora.aplicacao.EnderecoCep;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Cliente do ViaCEP com limite de tempo (3 s por padrão). A URL base é configurável. */
@Component
public class ViaCepClient {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String urlBase;
    private final Duration limite;
    private final HttpClient http;

    public ViaCepClient(
            @Value("${aurora.viacep.url-base:https://viacep.com.br/ws/{cep}/json/}") String urlBase,
            @Value("${aurora.viacep.timeout-ms:3000}") long timeoutMs) {
        this.urlBase = urlBase;
        this.limite = Duration.ofMillis(timeoutMs);
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(limite).build();
    }

    /** @return endereço, ou vazio quando o ViaCEP responde {"erro":true}. */
    public Optional<EnderecoCep> consultar(String cep) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(urlBase.replace("{cep}", cep)))
                    .timeout(limite).header("Accept", "application/json").GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new CepException.Indisponivel(
                        new IOException("ViaCEP respondeu HTTP " + resp.statusCode()));
            }
            JsonNode no = JSON.readTree(resp.body());
            if (no == null || !no.isObject()) {
                throw new CepException.Indisponivel(new IOException("Resposta inesperada do ViaCEP"));
            }
            if (no.path("erro").asText("false").equals("true")) {
                return Optional.empty();
            }
            return Optional.of(new EnderecoCep(cep, texto(no, "logradouro"), texto(no, "bairro"),
                    texto(no, "localidade"), texto(no, "uf")));
        } catch (CepException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CepException.Indisponivel(e);
        } catch (IOException | RuntimeException e) {
            throw new CepException.Indisponivel(e);
        }
    }

    private static String texto(JsonNode no, String campo) {
        return no.path(campo).asText("");
    }
}

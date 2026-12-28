package br.com.cafeaurora.aplicacao;

/** Endereço devolvido pela consulta de CEP. */
public record EnderecoCep(String cep, String rua, String bairro, String cidade, String uf) {
}

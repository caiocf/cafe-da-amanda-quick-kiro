package br.com.cafeaurora.aplicacao;

import br.com.cafeaurora.infra.ViaCepClient;
import org.springframework.stereotype.Service;

/** Consulta de CEP (7.1 a 7.4). CEP inválido nunca chega ao ViaCEP. */
@Service
public class CepServico {
    private final ViaCepClient cliente;

    public CepServico(ViaCepClient cliente) {
        this.cliente = cliente;
    }

    public EnderecoCep buscar(String cep) {
        if (cep == null || !cep.matches("[0-9]{8}")) {
            throw new CepException.Invalido();
        }
        return cliente.consultar(cep).orElseThrow(CepException.NaoEncontrado::new);
    }
}

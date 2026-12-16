package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.EnderecoDTO;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class CepService {

    private static final String VIACEP_URL =
            "https://viacep.com.br/ws/{cep}/json/";

    private final RestTemplate restTemplate;

    public CepService() {
        // Sem limite, uma queda do ViaCEP prenderia a tela de quem está comprando.
        var conexao = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        conexao.setConnectTimeout(3000);
        conexao.setReadTimeout(3000);
        this.restTemplate = new RestTemplate(conexao);
    }

    public EnderecoDTO buscarCep(String cep) {
        String cepLimpo = cep.replaceAll("[^0-9]", "");

        if (cepLimpo.length() != 8) {
            EnderecoDTO erro = new EnderecoDTO();
            erro.setErro(true);
            return erro;
        }

        try {
            EnderecoDTO endereco = restTemplate.getForObject(
                    VIACEP_URL, EnderecoDTO.class, cepLimpo);
            return endereco != null ? endereco : new EnderecoDTO();
        } catch (Exception e) {
            EnderecoDTO erro = new EnderecoDTO();
            erro.setErro(true);
            return erro;
        }
    }
}
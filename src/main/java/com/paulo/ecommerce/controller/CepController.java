package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.EnderecoDTO;
import com.paulo.ecommerce.service.CepService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cep")
public class CepController {

    private final CepService cepService;

    public CepController(CepService cepService) {
        this.cepService = cepService;
    }

    /** Consultas por IP por minuto: a loja não vira um repasse aberto para o ViaCEP. */
    static final int CONSULTAS_POR_MINUTO = 60;
    private final com.google.common.cache.Cache<String, Integer> consultas = com.google.common.cache.CacheBuilder.newBuilder()
        .maximumSize(10_000).expireAfterWrite(java.time.Duration.ofMinutes(1)).build();

    @GetMapping("/{cep}")
    public ResponseEntity<EnderecoDTO> buscar(@PathVariable String cep, jakarta.servlet.http.HttpServletRequest http) {
        if (consultas.asMap().merge(http.getRemoteAddr(), 1, Integer::sum) > CONSULTAS_POR_MINUTO)
            return ResponseEntity.status(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS).build();
        EnderecoDTO endereco = cepService.buscarCep(cep);
        if (endereco.isErro()) {
            return ResponseEntity.badRequest().body(endereco);
        }
        return ResponseEntity.ok(endereco);
    }
}
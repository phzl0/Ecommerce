package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ComunicacoesService;
import com.paulo.ecommerce.service.MinhasOpinioesService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** Opiniões, perguntas e comunicações (etapa D3) e reclamações (etapa D5) da conta. Tudo preso à conta da sessão. */
@RestController
@RequestMapping("/api/account")
public class ContaOpinioesApiController {
  private final MinhasOpinioesService opinioes;
  private final ComunicacoesService comunicacoes;
  private final com.paulo.ecommerce.service.MinhasReclamacoesService reclamacoes;

  public ContaOpinioesApiController(MinhasOpinioesService opinioes, ComunicacoesService comunicacoes,
      com.paulo.ecommerce.service.MinhasReclamacoesService reclamacoes) {
    this.opinioes = opinioes;
    this.comunicacoes = comunicacoes;
    this.reclamacoes = reclamacoes;
  }

  /** Reclamações, trocas e devoluções de todos os pedidos da conta (etapa D5). */
  @GetMapping("/claims")
  public com.paulo.ecommerce.service.MinhasReclamacoesService.Painel reclamacoes(@AuthenticationPrincipal UserDetails conta) {
    return reclamacoes.painel(conta.getUsername());
  }

  @GetMapping("/reviews")
  public MinhasOpinioesService.Opinioes avaliacoes(@AuthenticationPrincipal UserDetails conta) {
    return opinioes.opinioes(conta.getUsername());
  }

  @DeleteMapping("/reviews/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void excluirAvaliacao(@PathVariable Long id, @AuthenticationPrincipal UserDetails conta) {
    opinioes.excluirAvaliacao(conta.getUsername(), id);
  }

  @GetMapping("/questions")
  public List<MinhasOpinioesService.Pergunta> perguntas(@AuthenticationPrincipal UserDetails conta) {
    return opinioes.perguntas(conta.getUsername());
  }

  @DeleteMapping("/questions/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void excluirPergunta(@PathVariable Long id, @AuthenticationPrincipal UserDetails conta) {
    opinioes.excluirPergunta(conta.getUsername(), id);
  }

  public record Escolha(@NotBlank @Size(max = 20) String chave, @NotNull Boolean ligado) {}

  @GetMapping("/communications")
  public List<ComunicacoesService.Opcao> comunicacoes(@AuthenticationPrincipal UserDetails conta) {
    return comunicacoes.opcoes(conta.getUsername());
  }

  @PutMapping("/communications")
  public List<ComunicacoesService.Opcao> definir(@Valid @RequestBody Escolha escolha, @AuthenticationPrincipal UserDetails conta) {
    return comunicacoes.definir(conta.getUsername(), escolha.chave(), escolha.ligado());
  }
}

package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.PasseDashboardResponse;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * "Ver como cliente" (etapa 7): o passe, as missões, o Baú, o VIP e os selos de um cliente como ele os vê,
 * só para consulta. Usa os mesmos serviços das telas do cliente, sem registrar ação (check-in, missão) em nome dele.
 */
@Service
public class VisaoClienteService {

  public record Visao(Usuario cliente, PasseDashboardResponse passe, String semPasse, Map<String, Object> vip,
      List<Map<String, Object>> bau, List<EventoSemanalService.Visao> eventos) {}

  private final UsuarioRepository usuarios;
  private final PasseService passe;
  private final FidelidadeService fidelidade;
  private final BauService bau;
  private final EventoSemanalService eventos;

  public VisaoClienteService(UsuarioRepository usuarios, PasseService passe, FidelidadeService fidelidade,
      BauService bau, EventoSemanalService eventos) {
    this.usuarios = usuarios;
    this.passe = passe;
    this.fidelidade = fidelidade;
    this.bau = bau;
    this.eventos = eventos;
  }

  public Visao visao(Long id) {
    var cliente = usuarios.findById(id).orElseThrow(() -> new IllegalArgumentException("Cliente não encontrado."));
    PasseDashboardResponse painel = null;
    String semPasse = null;
    try {
      painel = passe.carregarDashboard(cliente.getEmail());
    } catch (IllegalStateException fora) {
      semPasse = fora.getMessage();
    }
    return new Visao(cliente, painel, semPasse, fidelidade.perfil(cliente.getEmail()),
        bau.listar(cliente.getEmail()), eventos.listar(cliente.getId()));
  }
}

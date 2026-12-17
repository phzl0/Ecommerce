package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestão de clientes no admin: busca, histórico e bloqueio de contas. */
@Service
public class ClienteAdminService {
  public record Resumo(long pedidos, BigDecimal valorPago, LocalDateTime ultimoPedido) {
    static final Resumo VAZIO = new Resumo(0, BigDecimal.ZERO, null);
  }

  public record Linha(Usuario cliente, String cpfMascarado, Resumo resumo) {}

  public record Detalhe(
      Usuario cliente, String cpfMascarado, Resumo resumo, List<Pedido> pedidos,
      Integer nivelPasse, Integer xpPasse, String temporada) {}

  private final UsuarioRepository usuarios;
  private final PedidoRepository pedidos;
  private final PasseTemporadaRepository temporadas;
  private final PasseProgressoUsuarioRepository progressos;
  private final SessionRegistry sessoes;
  @org.springframework.beans.factory.annotation.Autowired private Cifra cifra;

  public ClienteAdminService(
      UsuarioRepository usuarios,
      PedidoRepository pedidos,
      PasseTemporadaRepository temporadas,
      PasseProgressoUsuarioRepository progressos,
      SessionRegistry sessoes) {
    this.usuarios = usuarios;
    this.pedidos = pedidos;
    this.temporadas = temporadas;
    this.progressos = progressos;
    this.sessoes = sessoes;
  }

  @Transactional(readOnly = true)
  public Page<Linha> buscar(String busca, boolean somenteBloqueados, int pagina) {
    String termo = busca == null ? "" : busca.strip().toLowerCase(Locale.ROOT);
    if (termo.length() > 120) termo = termo.substring(0, 120);
    String digitos = termo.replaceAll("[.\\-\\s]", "");
    // O CPF está cifrado no banco: a busca compara o índice (HMAC) do número digitado.
    String cpf = digitos.matches("[0-9]{11}") ? cifra.indice(com.paulo.ecommerce.model.Cifrados.CPF, digitos) : "-";
    var resultado =
        usuarios.buscarClientes(
            termo, cpf, somenteBloqueados,
            PageRequest.of(Math.max(0, pagina), 25, Sort.by(Sort.Direction.DESC, "id")));
    Map<Long, Resumo> resumos = resumos(resultado.getContent().stream().map(Usuario::getId).toList());
    return resultado.map(
        u -> new Linha(u, Cpf.mascarar(u.getCpf()), resumos.getOrDefault(u.getId(), Resumo.VAZIO)));
  }

  /** Todos os clientes resumidos, para exportação (até 50 mil, resumos em lotes de 1.000). */
  @Transactional(readOnly = true)
  public List<Linha> exportar() {
    var todos =
        usuarios.buscarClientes("", "-", false, PageRequest.of(0, 50_000, Sort.by("id"))).getContent();
    Map<Long, Resumo> resumos = new HashMap<>();
    for (int i = 0; i < todos.size(); i += 1000) {
      resumos.putAll(resumos(todos.subList(i, Math.min(todos.size(), i + 1000)).stream().map(Usuario::getId).toList()));
    }
    return todos.stream()
        .map(u -> new Linha(u, Cpf.mascarar(u.getCpf()), resumos.getOrDefault(u.getId(), Resumo.VAZIO)))
        .toList();
  }

  @Transactional(readOnly = true)
  public Detalhe detalhe(Long id) {
    Usuario cliente = cliente(id);
    var historico = pedidos.findByUsuarioIdOrderByDataPedidoDesc(id);
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue());
    var progresso =
        temporada.flatMap(t -> progressos.findByUsuarioIdAndTemporadaId(id, t.getId()));
    return new Detalhe(
        cliente,
        Cpf.mascarar(cliente.getCpf()),
        resumos(List.of(id)).getOrDefault(id, Resumo.VAZIO),
        historico.stream().limit(50).toList(),
        progresso.map(p -> p.getNivelAtual()).orElse(null),
        progresso.map(p -> p.getXpTotal()).orElse(null),
        temporada.map(t -> t.getNome()).orElse(null));
  }

  @Transactional
  public void bloquear(Long id, String admin, String motivo) {
    String nota = motivo == null ? "" : motivo.strip();
    if (nota.length() < 5 || nota.length() > 300)
      throw new IllegalArgumentException("Informe o motivo do bloqueio (5 a 300 caracteres).");
    Usuario cliente = cliente(id);
    if (cliente.isBloqueado()) throw new IllegalArgumentException("Esta conta já está bloqueada.");
    cliente.bloquear(admin, nota);
    usuarios.save(cliente);
    sessoes.getAllPrincipals().stream()
        .filter(p -> p instanceof UserDetails d && d.getUsername().equalsIgnoreCase(cliente.getEmail()))
        .flatMap(p -> sessoes.getAllSessions(p, false).stream())
        .forEach(s -> s.expireNow());
  }

  @Transactional
  public void desbloquear(Long id) {
    Usuario cliente = cliente(id);
    if (!cliente.isBloqueado()) throw new IllegalArgumentException("Esta conta não está bloqueada.");
    if (cliente.getExcluidaEm() != null) throw new IllegalArgumentException("O titular excluiu esta conta; ela não pode ser reativada.");
    cliente.desbloquear();
    usuarios.save(cliente);
  }

  private Usuario cliente(Long id) {
    Usuario u =
        usuarios.findById(id).orElseThrow(() -> new IllegalArgumentException("Cliente não encontrado."));
    if (u.getRole() != Usuario.Role.CLIENTE)
      throw new IllegalArgumentException("Contas administrativas não são geridas por esta tela.");
    return u;
  }

  private Map<Long, Resumo> resumos(List<Long> ids) {
    Map<Long, Resumo> mapa = new HashMap<>();
    if (ids.isEmpty()) return mapa;
    for (Object[] linha : pedidos.resumoPorCliente(ids)) {
      mapa.put(
          (Long) linha[0],
          new Resumo(((Number) linha[1]).longValue(), (BigDecimal) linha[2], (LocalDateTime) linha[3]));
    }
    return mapa;
  }
}

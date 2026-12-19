package com.paulo.ecommerce.config;

import com.paulo.ecommerce.model.Usuario.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

/**
 * O que cada função da equipe abre no admin. Uma regra por linha, a primeira que bate vale; o dono
 * (ADMIN) abre tudo e o que não está aqui é só dele. A segurança (SecurityConfig) e o menu usam esta
 * mesma lista, então um link só aparece para quem pode abrir a página.
 */
@Component("acessoEquipe")
public class AcessoEquipe {

  private record Regra(String caminho, String metodo, Set<Role> funcoes) {}

  private static final Set<Role> TODOS = EnumSet.of(Role.OPERACAO, Role.ATENDIMENTO, Role.CATALOGO);
  private static final Set<Role> SO_DONO = EnumSet.noneOf(Role.class);
  private static final AntPathMatcher CAMINHOS = new AntPathMatcher();

  private static final List<Regra> REGRAS = List.of(
      new Regra("/admin", null, TODOS),
      new Regra("/admin/verificacao/**", null, TODOS),
      // Dinheiro e configurações: só o dono, mesmo dentro de pedidos.
      new Regra("/admin/pedidos/*/simular", null, SO_DONO),
      new Regra("/admin/pagamentos/**", null, SO_DONO),
      new Regra("/admin/reembolsos/**", null, EnumSet.of(Role.OPERACAO)),
      new Regra("/admin/pedidos/*/reembolso/**", null, EnumSet.of(Role.OPERACAO)),
      new Regra("/admin/pedidos/*/reembolsos/**", null, EnumSet.of(Role.OPERACAO)),
      // Pedidos: operação faz tudo; atendimento consulta e responde a mensagem do cliente.
      new Regra("/admin/pedidos/*/atendimento", "POST", EnumSet.of(Role.OPERACAO, Role.ATENDIMENTO)),
      new Regra("/admin/pedidos/**", "GET", EnumSet.of(Role.OPERACAO, Role.ATENDIMENTO)),
      new Regra("/admin/pedidos/**", null, EnumSet.of(Role.OPERACAO)),
      new Regra("/admin/atendimento/**", "GET", EnumSet.of(Role.OPERACAO, Role.ATENDIMENTO)),
      new Regra("/admin/expedicao/**", null, EnumSet.of(Role.OPERACAO)),
      new Regra("/admin/saude/**", null, EnumSet.of(Role.OPERACAO)),
      new Regra("/admin/estoque/**", null, EnumSet.of(Role.OPERACAO, Role.CATALOGO)),
      // Clientes, perguntas e avaliações. Ajuste de XP/VIP é só do dono; ver como o cliente, o atendimento também.
      new Regra("/admin/clientes/*/ajuste", null, SO_DONO),
      new Regra("/admin/clientes/**", null, EnumSet.of(Role.ATENDIMENTO)),
      new Regra("/admin/perguntas/**", null, EnumSet.of(Role.ATENDIMENTO, Role.CATALOGO)),
      new Regra("/admin/avaliacoes/**", null, EnumSet.of(Role.ATENDIMENTO)),
      // Catálogo e vitrine.
      new Regra("/admin/produtos/**", null, EnumSet.of(Role.CATALOGO)),
      new Regra("/admin/categorias/**", null, EnumSet.of(Role.CATALOGO)),
      new Regra("/admin/digitais/**", null, EnumSet.of(Role.CATALOGO)),
      new Regra("/admin/cupons/**", null, EnumSet.of(Role.CATALOGO)),
      new Regra("/admin/anuncios/**", null, EnumSet.of(Role.CATALOGO)));

  /** O que cada função faz, para a tela de equipe. */
  public static final List<String[]> DESCRICOES = List.of(
      new String[] {"Dono", "Tudo, inclusive equipe, configurações, relatórios, frete, passe e eventos."},
      new String[] {"Operação", "Pedidos, separação e envio, estoque, atendimento, trocas, devoluções e reembolsos."},
      new String[] {"Atendimento", "Consulta pedidos e responde clientes, perguntas e avaliações. Sem reembolso nem mudança de pedido."},
      new String[] {"Catálogo", "Produtos, categorias, estoque, produtos digitais, cupons, anúncios e perguntas."});

  public boolean pode(Role funcao, String metodo, String caminho) {
    if (funcao == Role.ADMIN) return true;
    if (funcao == null || !funcao.equipe()) return false;
    String limpo = caminho.length() > 1 && caminho.endsWith("/") ? caminho.substring(0, caminho.length() - 1) : caminho;
    for (Regra regra : REGRAS) {
      if ((regra.metodo() == null || regra.metodo().equalsIgnoreCase(metodo)) && CAMINHOS.match(regra.caminho(), limpo))
        return regra.funcoes().contains(funcao);
    }
    return false;
  }

  public boolean pode(Authentication auth, String metodo, String caminho) {
    return pode(funcao(auth), metodo, caminho);
  }

  /** Para o menu: a pessoa logada abre esta página? */
  public boolean ve(String caminho) {
    return pode(SecurityContextHolder.getContext().getAuthentication(), "GET", caminho);
  }

  public static Role funcao(Authentication auth) {
    if (auth == null || !auth.isAuthenticated()) return null;
    for (var a : auth.getAuthorities()) {
      String nome = a.getAuthority();
      if (!nome.startsWith("ROLE_")) continue;
      try {
        Role r = Role.valueOf(nome.substring(5));
        if (r.equipe()) return r;
      } catch (IllegalArgumentException outra) {
        // autoridade que não é função da loja
      }
    }
    return null;
  }
}

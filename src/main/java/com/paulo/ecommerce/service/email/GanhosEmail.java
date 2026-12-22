package com.paulo.ecommerce.service.email;

import com.paulo.ecommerce.model.PasseOrigemXpTipo;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import com.paulo.ecommerce.repository.VipMovimentoRepository;
import com.paulo.ecommerce.service.FidelidadeService;
import com.paulo.ecommerce.service.PasseResumoService;
import com.paulo.ecommerce.service.Pontos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * Bloco "seus ganhos" do e-mail de pagamento aprovado: o XP e os pontos VIP que o pedido rendeu, de fato
 * gravados (lido no fim da transação, depois dos créditos), com o nível do passe e o VIP atuais.
 * Falhar aqui nunca impede o e-mail: sem dados, o bloco some.
 */
@Component
public class GanhosEmail {
  private static final Logger log = LoggerFactory.getLogger(GanhosEmail.class);

  /** Valores já formatados para o modelo (programas de e-mail não rodam script). */
  public record Ganhos(String xp, String vip, int nivel, int totalNiveis, int porcento, String faltaProximo, Integer vipNumero) {
    public boolean temXp() { return xp != null; }
    public boolean temVip() { return vip != null; }
  }

  @Autowired(required = false) private PasseXpHistoricoRepository xpHistorico;
  @Autowired(required = false) private VipMovimentoRepository vipMovimentos;
  @Autowired(required = false) @Lazy private PasseResumoService resumo;
  @Autowired(required = false) @Lazy private FidelidadeService fidelidade;

  public Ganhos doPedido(Pedido pedido) {
    if (pedido == null || pedido.getUsuario() == null || pedido.getId() == null || xpHistorico == null || vipMovimentos == null) return null;
    try {
      var usuario = pedido.getUsuario();
      int xp = xpHistorico.findByUsuarioIdAndOrigemTipoAndReferencia(usuario.getId(), PasseOrigemXpTipo.PURCHASE, "PURCHASE-" + pedido.getId())
          .stream().mapToInt(r -> r.xpLiquido()).sum();
      long vip = vipMovimentos.findByPedidoId(pedido.getId()).stream()
          .filter(m -> usuario.getId().equals(m.usuarioId)).mapToLong(m -> m.liquido()).sum();
      if (xp <= 0 && vip <= 0) return null;
      int nivel = 0, total = 0, porcento = 0;
      String falta = null;
      var r = resumo == null ? null : resumo.resumo(usuario.getEmail());
      if (r != null && r.ativo()) {
        nivel = r.nivel();
        total = r.totalNiveis();
        boolean topo = nivel >= total;
        porcento = topo || r.xpPorNivel() <= 0 ? 100 : Math.max(2, Math.min(100, r.xpNoNivel() * 100 / r.xpPorNivel()));
        falta = topo ? null : Pontos.formatar(Math.max(0, r.xpPorNivel() - r.xpNoNivel()));
      }
      Integer vipNumero = fidelidade == null ? null : fidelidade.vipAtual(usuario.getEmail()).numero();
      return new Ganhos(xp > 0 ? Pontos.formatar(xp) : null, vip > 0 ? Pontos.formatar(vip) : null, nivel, total, porcento, falta, vipNumero);
    } catch (RuntimeException falha) {
      log.warn("Não foi possível montar os ganhos do e-mail do pedido {}", pedido.getId(), falha);
      return null;
    }
  }
}

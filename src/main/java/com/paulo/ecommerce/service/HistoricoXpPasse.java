package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.PasseHistoricoXpResponse;
import com.paulo.ecommerce.repository.GamificacaoAjusteRepository;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Component;

/** Últimos ganhos de XP da temporada para o cliente: XP ganho e ajustes da loja, do mais novo ao mais antigo. */
@Component
public class HistoricoXpPasse {
  private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM HH:mm");
  private final PasseXpHistoricoRepository registros;
  private final GamificacaoAjusteRepository ajustes;

  public HistoricoXpPasse(PasseXpHistoricoRepository registros, GamificacaoAjusteRepository ajustes) {
    this.registros = registros;
    this.ajustes = ajustes;
  }

  public List<PasseHistoricoXpResponse> ultimos(Long usuarioId, Long temporadaId) {
      var historicoComData =
          registros
              .findTop10ByUsuarioIdAndTemporadaIdOrderByCriadoEmDesc(
                  usuarioId, temporadaId)
              .stream()
              .map(
                  item ->
                      java.util.Map.entry(
                          item.getCriadoEm() == null ? LocalDateTime.MIN : item.getCriadoEm(),
                          new PasseHistoricoXpResponse(
                          item.isEstornado()
                              ? "Estornado: " + item.getDescricao()
                              : (item.getXpEstornado()>0 ? "Ajustado (-"+item.getXpEstornado()+" XP): " : "") + item.getDescricao(),
                          item.xpLiquido(),
                          item.getCriadoEm() == null
                              ? ""
                              : item.getCriadoEm().format(DATE_TIME_FORMATTER))))
              .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
      // Ajustes da loja aparecem para o cliente (sem o motivo interno), também quando tiram XP.
      ajustes.findTop10ByUsuarioIdAndTemporadaIdAndTipoOrderByCriadoEmDesc(
              usuarioId, temporadaId, com.paulo.ecommerce.model.GamificacaoAjuste.Tipo.XP)
          .forEach(a -> historicoComData.add(java.util.Map.entry(a.criadoEm,
              new PasseHistoricoXpResponse("Ajuste da loja", a.quantidade, a.criadoEm.format(DATE_TIME_FORMATTER)))));
      return historicoComData.stream()
          .sorted(java.util.Map.Entry.<LocalDateTime, PasseHistoricoXpResponse>comparingByKey().reversed())
          .limit(10).map(java.util.Map.Entry::getValue).toList();
  }
}

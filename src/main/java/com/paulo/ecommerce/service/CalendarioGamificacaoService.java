package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.model.PasseMissaoTemplate;
import com.paulo.ecommerce.model.PasseTemporada;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.PasseMissaoTemplateRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Calendário da gamificação no admin (etapa 7): temporadas, eventos e missões especiais de um mês. */
@Service
public class CalendarioGamificacaoService {

  /** Algo que acontece num dia: tipo (temporada, evento, missao), texto e se começa ou termina ali. */
  public record Marca(String tipo, String texto, String detalhe) {}

  public record Dia(LocalDate data, boolean doMes, boolean hoje, List<Marca> marcas) {}

  /** {@code naGrade}: falso para o que vale a temporada inteira sem data própria (só aparece na lista). */
  public record Item(String tipo, String titulo, LocalDate inicio, LocalDate fim, String detalhe, boolean naGrade) {}

  public record Mes(YearMonth mes, List<List<Dia>> semanas, List<Item> itens) {}

  private final PasseTemporadaRepository temporadas;
  private final EventoSemanalRepository eventos;
  private final PasseMissaoTemplateRepository missoes;

  public CalendarioGamificacaoService(PasseTemporadaRepository temporadas, EventoSemanalRepository eventos,
      PasseMissaoTemplateRepository missoes) {
    this.temporadas = temporadas;
    this.eventos = eventos;
    this.missoes = missoes;
  }

  @Transactional(readOnly = true)
  public Mes mes(YearMonth mes) {
    LocalDate primeiro = mes.atDay(1), ultimo = mes.atEndOfMonth();
    var itens = new ArrayList<Item>();
    for (PasseTemporada t : temporadas.findAllByOrderByInicioEmDesc()) {
      if (t.getInicioEm().isAfter(ultimo) || t.getFimEm().isBefore(primeiro)) continue;
      itens.add(new Item("temporada", t.getNome(), t.getInicioEm(), t.getFimEm(), rotuloEstado(t.getEstado()), true));
      for (PasseMissaoTemplate m : missoes.findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(t.getId())) {
        if (!m.isEspecial() && m.getInicioEm() == null && m.getFimEm() == null) continue;
        LocalDate inicio = m.getInicioEm() != null ? m.getInicioEm() : t.getInicioEm();
        LocalDate fim = m.getFimEm() != null ? m.getFimEm() : t.getFimEm();
        if (inicio.isAfter(ultimo) || fim.isBefore(primeiro)) continue;
        itens.add(new Item("missao", m.getTitulo(), inicio, fim, "+" + Pontos.formatar(m.getXpRecompensa()) + " XP",
            m.getInicioEm() != null || m.getFimEm() != null));
      }
    }
    for (EventoSemanal e : eventos.findByInicioLessThanAndFimGreaterThanOrderByInicioAsc(
        ultimo.plusDays(1).atStartOfDay(), primeiro.atStartOfDay())) {
      // O evento acaba num instante; o último dia é o do fim (ou o anterior, se acabar à meia-noite).
      LocalDate fim = e.fim.toLocalTime().equals(java.time.LocalTime.MIDNIGHT) ? e.fim.toLocalDate().minusDays(1) : e.fim.toLocalDate();
      itens.add(new Item("evento", e.titulo, e.inicio.toLocalDate(), fim, e.multiplicador + "× XP · selo " + e.selo, true));
    }
    itens.sort((a, b) -> a.inicio().compareTo(b.inicio()));

    LocalDate hoje = LocalDate.now();
    LocalDate dia = primeiro.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    LocalDate fimGrade = ultimo.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    var semanas = new ArrayList<List<Dia>>();
    while (!dia.isAfter(fimGrade)) {
      var semana = new ArrayList<Dia>();
      for (int i = 0; i < 7; i++, dia = dia.plusDays(1)) {
        LocalDate d = dia;
        var marcas = new ArrayList<Marca>();
        for (Item item : itens) {
          if (!item.naGrade() || d.isBefore(item.inicio()) || d.isAfter(item.fim())) continue;
          // Temporada só marca o começo e o fim (ela cobre o mês inteiro).
          if ("temporada".equals(item.tipo()) && !d.equals(item.inicio()) && !d.equals(item.fim())) continue;
          String detalhe = d.equals(item.inicio()) ? "começa" : d.equals(item.fim()) ? "termina" : "";
          marcas.add(new Marca(item.tipo(), item.titulo(), detalhe));
        }
        semana.add(new Dia(d, YearMonth.from(d).equals(mes), d.equals(hoje), marcas));
      }
      semanas.add(semana);
    }
    return new Mes(mes, semanas, itens);
  }

  private static String rotuloEstado(String estado) {
    if (estado == null) return "Rascunho";
    return switch (estado) {
      case "PUBLICADO" -> "Publicada";
      case "ENCERRADO" -> "Encerrada";
      default -> "Rascunho";
    };
  }
}

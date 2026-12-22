package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.store.StoreProductCardResponse;
import com.paulo.ecommerce.model.EventoProduto;
import com.paulo.ecommerce.repository.EventoProdutoRepository;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Vitrine de cada evento: até 12 produtos escolhidos no admin, mostrados com o multiplicador ("3x XP"). É só
 *  destaque: o XP do evento vale para qualquer compra do período. */
@Service
public class EventoProdutosService {
  public static final int MAXIMO = 12;
  private final EventoProdutoRepository itens;
  private final ProdutoRepository produtos;
  private final EventoSemanalRepository eventos;
  private final StorefrontService vitrine;

  public EventoProdutosService(EventoProdutoRepository itens, ProdutoRepository produtos, EventoSemanalRepository eventos,
      StorefrontService vitrine) {
    this.itens = itens;
    this.produtos = produtos;
    this.eventos = eventos;
    this.vitrine = vitrine;
  }

  public record Vitrine(Long eventoId, List<StoreProductCardResponse> produtos) {}

  /** SKUs dos produtos do evento, na ordem, para o formulário do admin. */
  @Transactional(readOnly = true)
  public List<String> skus(Long eventoId) {
    return ids(eventoId).stream().map(id -> produtos.findById(id).map(p -> p.getSku()).orElse(null))
        .filter(sku -> sku != null).toList();
  }

  /** Troca a lista do evento pelos SKUs informados (um por linha ou separados por vírgula). */
  @Transactional
  public void definir(Long eventoId, String texto) {
    eventos.findById(eventoId).orElseThrow(() -> new IllegalArgumentException("Evento indisponível."));
    var skus = new LinkedHashSet<String>();
    for (var parte : (texto == null ? "" : texto).split("[,;\\s]+")) if (!parte.isBlank()) skus.add(parte.trim());
    if (skus.size() > MAXIMO) throw new IllegalArgumentException("Escolha no máximo " + MAXIMO + " produtos.");
    var ids = new ArrayList<Long>();
    var faltando = new ArrayList<String>();
    for (var sku : skus) {
      var produto = produtos.findBySkuIgnoreCase(sku);
      if (produto.isEmpty()) { faltando.add(sku); continue; }
      // Variação vira o produto principal: a vitrine mostra o cartão da família.
      Long id = produto.get().getProdutoPrincipalId() == null ? produto.get().getId() : produto.get().getProdutoPrincipalId();
      if (!ids.contains(id)) ids.add(id);
    }
    if (!faltando.isEmpty()) throw new IllegalArgumentException("SKU não encontrado: " + String.join(", ", faltando));
    itens.apagarDoEvento(eventoId);
    itens.flush();
    for (int i = 0; i < ids.size(); i++) {
      var item = new EventoProduto();
      item.eventoId = eventoId;
      item.produtoId = ids.get(i);
      item.ordem = i;
      itens.save(item);
    }
  }

  /** Vitrines dos eventos ao vivo e dos próximos (só produtos à venda na loja). */
  @Transactional(readOnly = true)
  public List<Vitrine> abertas() {
    var agora = LocalDateTime.now();
    return eventos.findAll().stream().filter(e -> e.fim.isAfter(agora))
        .map(e -> new Vitrine(e.id, vitrine.porIds(ids(e.id)))).filter(v -> !v.produtos().isEmpty()).toList();
  }

  private List<Long> ids(Long eventoId) {
    return itens.findByEventoIdOrderByOrdemAscProdutoIdAsc(eventoId).stream().map(i -> i.produtoId).toList();
  }
}

package com.paulo.ecommerce.service;

import org.springframework.stereotype.Component;

/**
 * Venda do Passe Premium (reativada em 21/12/2026): aberta quando os pagamentos reais estão ligados ou, no
 * ambiente local de demonstração, com o pagamento simulado. A loja e a API usam a mesma regra.
 */
@Component
public class VendaPremium {
  private final PagamentoService pagamentos;

  public VendaPremium(PagamentoService pagamentos) {
    this.pagamentos = pagamentos;
  }

  public boolean aberta() {
    return pagamentos.pagamentosAtivos() || pagamentos.simulacaoDisponivel();
  }
}

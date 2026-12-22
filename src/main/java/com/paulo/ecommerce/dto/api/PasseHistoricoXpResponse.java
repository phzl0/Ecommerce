package com.paulo.ecommerce.dto.api;

/**
 * Um ganho de XP: descrição, XP líquido, "dd/MM HH:mm" para mostrar, o dia em ISO (aaaa-mm-dd) e se é de hoje
 * no fuso da loja (o navegador pode estar em outro fuso).
 */
public record PasseHistoricoXpResponse(
        String descricao,
        int xpGanho,
        String criadoEm,
        String dia,
        boolean hoje
) {
}

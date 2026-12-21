package com.paulo.ecommerce.dto.api;

/** Um ganho de XP: descrição, XP líquido, "dd/MM HH:mm" para mostrar e o dia em ISO (aaaa-mm-dd) para filtrar. */
public record PasseHistoricoXpResponse(
        String descricao,
        int xpGanho,
        String criadoEm,
        String dia
) {
}

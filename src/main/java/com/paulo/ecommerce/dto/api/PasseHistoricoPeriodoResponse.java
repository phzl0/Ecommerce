package com.paulo.ecommerce.dto.api;

import java.util.List;

/** Histórico completo de XP de um período, com as datas usadas e o dia de hoje no fuso da loja. */
public record PasseHistoricoPeriodoResponse(String de, String ate, String hoje, List<PasseHistoricoXpResponse> itens) {}

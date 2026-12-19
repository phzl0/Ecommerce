package com.paulo.ecommerce.model;

public enum PasseAcaoTipo {
    CHECKIN,
    VIEW_PRODUCT,
    ADD_TO_CART,
    PURCHASE_APPROVED,
    SPEND_APPROVED_CENTS,
    REVIEW_SUBMITTED,
    /** Guardar um produto nos favoritos (conta uma vez por produto em cada período). */
    FAVORITE_ADDED,
    /** Cadastro de titular completo e um endereço salvo. Uma vez por conta. */
    PROFILE_COMPLETED,
    /** E-mail confirmado. Uma vez por conta. */
    EMAIL_CONFIRMED,
    /** Dias seguidos de check-in; o progresso é a sequência atual, não uma soma. */
    STREAK_DAYS
}

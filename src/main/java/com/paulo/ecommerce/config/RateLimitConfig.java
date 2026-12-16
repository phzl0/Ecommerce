package com.paulo.ecommerce.config;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import org.springframework.stereotype.Component;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@Component
public class RateLimitConfig {

    private static final int MAX_TENTATIVAS = 5;
    private static final int BLOQUEIO_MINUTOS = 15;

    private final LoadingCache<String, Integer> tentativasCache =
            CacheBuilder.newBuilder()
                    .expireAfterWrite(BLOQUEIO_MINUTOS, TimeUnit.MINUTES)
                    .build(new CacheLoader<>() {
                        @Override
                        public Integer load(String key) {
                            return 0;
                        }
                    });

    public boolean isBlockeado(String ip) {
        try {
            return tentativasCache.get(ip) >= MAX_TENTATIVAS;
        } catch (ExecutionException e) {
            return false;
        }
    }

    public void registrarTentativaFalha(String ip) {
        try {
            int tentativas = tentativasCache.get(ip);
            tentativasCache.put(ip, tentativas + 1);
        } catch (ExecutionException e) {
            tentativasCache.put(ip, 1);
        }
    }

    public void resetar(String ip) {
        tentativasCache.invalidate(ip);
    }

    // ── Limite por conta (P1.5) ─────────────────────────────
    // Soma-se ao limite por IP: trocar de IP (ou forjar X-Forwarded-For) não dá mais tentativas
    // contra o mesmo e-mail. Vale para e-mails existentes ou não, para não revelar quais existem.

    public static final int MAX_TENTATIVAS_CONTA = 10;

    private final com.google.common.cache.Cache<String, Integer> falhasPorConta =
            CacheBuilder.newBuilder()
                    .expireAfterWrite(BLOQUEIO_MINUTOS, TimeUnit.MINUTES)
                    .maximumSize(100_000)
                    .build();

    public static String chaveConta(String email) {
        return email == null ? "" : email.strip().toLowerCase(java.util.Locale.ROOT);
    }

    public boolean contaBloqueada(String email) {
        String chave = chaveConta(email);
        if (chave.isEmpty()) return false;
        Integer falhas = falhasPorConta.getIfPresent(chave);
        return falhas != null && falhas >= MAX_TENTATIVAS_CONTA;
    }

    public void registrarFalhaConta(String email) {
        String chave = chaveConta(email);
        if (!chave.isEmpty()) falhasPorConta.asMap().merge(chave, 1, Integer::sum);
    }

    public void resetarConta(String email) {
        falhasPorConta.invalidate(chaveConta(email));
    }
}
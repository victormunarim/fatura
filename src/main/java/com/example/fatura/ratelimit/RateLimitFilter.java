package com.example.fatura.ratelimit;

import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final int limiteLeitura;
    private final int limitePesado;
    private final Bucket baldeGlobal;
    private final Map<String, Bucket> baldesPorIp = new ConcurrentHashMap<>();

    public RateLimitFilter(
            @Value("${ratelimit.global-por-minuto}") int limiteGlobal,
           @Value("${ratelimit.leitura-por-minuto}") int limiteLeitura,
           @Value("${ratelimit.pesado-por-minuto}") int limitePesado
    ) {
        this.limiteLeitura = limiteLeitura;
        this.limitePesado = limitePesado;
        this.baldeGlobal = criarBalde(limiteGlobal);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String caminho = request.getServletPath();
        boolean ehWebSocket = caminho.equals("/ws");
        boolean ehApi = caminho.startsWith("/compras") || caminho.startsWith("/faturas") || ehWebSocket;

        if (!ehApi) {
            chain.doFilter(request, response);
            return;
        }

        boolean ehPesado = !request.getMethod().equals("GET") || ehWebSocket;

        String chave = request.getRemoteAddr() + (ehPesado ? " pesado" : " leitura");
        baldesPorIp.putIfAbsent(chave, criarBalde(ehPesado ? limitePesado : limiteLeitura));
        Bucket baldeDoIp = baldesPorIp.get(chave);

        if (!baldeDoIp.tryConsume(1) || !baldeGlobal.tryConsume(1)) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("Limite de requisições excedido. Tente novamente mais tarde.");
            return;
        }

        chain.doFilter(request, response);
    }

    private Bucket criarBalde(int porMinuto) {
        return Bucket.builder()
                .addLimit(limite -> limite.capacity(porMinuto).refillGreedy(porMinuto, Duration.ofMinutes(1)))
                .build();
    }
}

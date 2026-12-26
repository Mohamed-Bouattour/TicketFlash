package com.ticketflash.payment.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Seule classe qui connait le prestataire : en changer ne touche que ce fichier.
 * bookingId sert de cle d'idempotence. Une exception = resultat INCONNU, jamais un refus.
 */
@Component
public class ProviderClient {

    private record Answer(ProviderStatus status) {
    }

    private final RestClient http;

    public ProviderClient(@Value("${ticketflash.provider.url}") String url,
                          @Value("${ticketflash.provider.timeout}") Duration timeout) {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(2));
        requests.setReadTimeout(timeout);
        this.http = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    @CircuitBreaker(name = "provider")
    public ProviderStatus charge(Long bookingId, BigDecimal amount) {
        return http.put().uri("/charges/{key}?amount={amount}", bookingId, amount)
                .retrieve().body(Answer.class).status();
    }

    /** Vide si le prestataire n'a jamais recu cette demande. */
    @CircuitBreaker(name = "provider")
    public Optional<ProviderStatus> find(Long bookingId) {
        try {
            return Optional.of(http.get().uri("/charges/{key}", bookingId).retrieve().body(Answer.class).status());
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /** Rembourse, ou annule la cle si rien n'a ete encaisse. */
    @CircuitBreaker(name = "provider")
    public ProviderStatus refund(Long bookingId) {
        return http.put().uri("/refunds/{key}", bookingId).retrieve().body(Answer.class).status();
    }
}

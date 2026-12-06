package com.example.junit.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/** Target of @RestClientTest: an outbound HTTP client with no real network call. */
@Component
public class QuoteClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public QuoteClient(RestTemplateBuilder builder,
                       @Value("${quote.base-url}") String baseUrl) {
        this.restTemplate = builder.build();
        this.baseUrl = baseUrl;
    }

    public String fetchQuote(String symbol) {
        return restTemplate.getForObject(baseUrl + "/quote/{symbol}", String.class, symbol);
    }
}

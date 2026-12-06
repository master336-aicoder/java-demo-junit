package com.example.junit.springboot;

import com.example.junit.client.QuoteClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** @RestClientTest: real RestTemplate, mocked remote server, zero network access. */
@RestClientTest(QuoteClient.class)
class RestClientSliceTest {

    @Autowired
    QuoteClient quoteClient;

    @Autowired
    MockRestServiceServer server;

    @Test
    void fetchesQuoteFromMockServer() {
        server.expect(requestTo("https://api.example.com/quote/JAVA"))
                .andRespond(withSuccess("42.5", MediaType.TEXT_PLAIN));

        assertThat(quoteClient.fetchQuote("JAVA")).isEqualTo("42.5");
        server.verify();
    }
}

package com.newton.sundayschool.service;

import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.exception.MpesaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DarajaTokenServiceTest {

    @Mock private MpesaConfig mpesaConfig;
    @Mock private WebClient.Builder webClientBuilder;

    @InjectMocks
    private DarajaTokenService darajaTokenService;

    @BeforeEach
    void setUp() {
        when(mpesaConfig.getConsumerKey()).thenReturn("test_key");
        when(mpesaConfig.getConsumerSecret()).thenReturn("test_secret");
        when(mpesaConfig.getBaseUrl()).thenReturn("https://sandbox.safaricom.co.ke");
    }

    @SuppressWarnings("unchecked")
    @Test
    void refreshToken_withSuccessfulResponse_cachesAndReturnsToken() {
        Map<String, Object> tokenResponse = Map.of("access_token", "my-token", "expires_in", "3600");

        WebClient webClient = mock(WebClient.class);
        WebClient.RequestHeadersUriSpec uriSpec = mock(WebClient.RequestHeadersUriSpec.class);
        WebClient.RequestHeadersSpec headersSpec = mock(WebClient.RequestHeadersSpec.class);
        WebClient.ResponseSpec responseSpec = mock(WebClient.ResponseSpec.class);

        when(webClientBuilder.build()).thenReturn(webClient);
        when(webClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString())).thenReturn(headersSpec);
        when(headersSpec.header(anyString(), anyString())).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.just(tokenResponse));

        String token = darajaTokenService.refreshToken();

        assertThat(token).isEqualTo("my-token");
    }

    @SuppressWarnings("unchecked")
    @Test
    void getAccessToken_whenCacheValid_returnsCachedTokenWithoutFetch() {
        Map<String, Object> tokenResponse = Map.of("access_token", "cached-token", "expires_in", "3600");

        WebClient webClient = mock(WebClient.class);
        WebClient.RequestHeadersUriSpec uriSpec = mock(WebClient.RequestHeadersUriSpec.class);
        WebClient.RequestHeadersSpec headersSpec = mock(WebClient.RequestHeadersSpec.class);
        WebClient.ResponseSpec responseSpec = mock(WebClient.ResponseSpec.class);

        when(webClientBuilder.build()).thenReturn(webClient);
        when(webClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString())).thenReturn(headersSpec);
        when(headersSpec.header(anyString(), anyString())).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.just(tokenResponse));

        // Prime the cache
        darajaTokenService.refreshToken();

        // Second call should use cache — web client is already set up but won't be called a second time
        String token = darajaTokenService.getAccessToken();
        assertThat(token).isEqualTo("cached-token");
    }

    @SuppressWarnings("unchecked")
    @Test
    void refreshToken_whenNetworkFails_throwsMpesaException() {
        WebClient webClient = mock(WebClient.class);
        WebClient.RequestHeadersUriSpec uriSpec = mock(WebClient.RequestHeadersUriSpec.class);
        WebClient.RequestHeadersSpec headersSpec = mock(WebClient.RequestHeadersSpec.class);
        WebClient.ResponseSpec responseSpec = mock(WebClient.ResponseSpec.class);

        when(webClientBuilder.build()).thenReturn(webClient);
        when(webClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString())).thenReturn(headersSpec);
        when(headersSpec.header(anyString(), anyString())).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.error(new RuntimeException("Connection refused")));

        assertThatThrownBy(() -> darajaTokenService.refreshToken())
                .isInstanceOf(MpesaException.class)
                .hasMessageContaining("Could not obtain Daraja OAuth token");
    }
}

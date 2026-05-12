package com.newton.sundayschool.service;

import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.dto.request.StkPushRequest;
import com.newton.sundayschool.dto.response.StkPushInitiateResponse;
import com.newton.sundayschool.exception.MpesaException;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StkPushServiceTest {

    @Mock private MpesaConfig mpesaConfig;
    @Mock private DarajaTokenService darajaTokenService;
    @Mock private ParentRepository parentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private WebClient.Builder webClientBuilder;

    @InjectMocks
    private StkPushService stkPushService;

    private Parent parent;

    @BeforeEach
    void setUp() {
        parent = Parent.builder()
                .id(UUID.randomUUID())
                .phoneNumber("254712345678")
                .name("Jane Doe")
                .build();

        when(mpesaConfig.getShortcode()).thenReturn("174379");
        when(mpesaConfig.getPasskey()).thenReturn("testpasskey");
        when(mpesaConfig.getBaseUrl()).thenReturn("https://sandbox.safaricom.co.ke");
        when(mpesaConfig.getCallbackBaseUrl()).thenReturn("https://test.example.com");
        when(darajaTokenService.getAccessToken()).thenReturn("test-token");
    }

    @SuppressWarnings("unchecked")
    @Test
    void initiate_happyPath_savesPendingPaymentAndReturnsCheckoutId() {
        Map<String, Object> darajaResponse = Map.of(
                "CheckoutRequestID", "ws_CO_123",
                "ResponseCode", "0",
                "ResponseDescription", "Success"
        );

        stubWebClient(darajaResponse);

        when(parentRepository.findById(parent.getId())).thenReturn(Optional.of(parent));
        when(paymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        StkPushInitiateResponse result = stkPushService.initiate(request(parent.getId()));

        assertThat(result.getCheckoutRequestId()).isEqualTo("ws_CO_123");
        assertThat(result.getMessage()).contains("Awaiting parent confirmation");

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        Payment saved = captor.getValue();
        assertThat(saved.getCheckoutRequestId()).isEqualTo("ws_CO_123");
        assertThat(saved.getSource()).isEqualTo(Payment.Source.STK_PUSH);
        assertThat(saved.getStatus()).isEqualTo(Payment.Status.PROCESSING);
    }

    @SuppressWarnings("unchecked")
    @Test
    void initiate_whenDarajaRejectsWithNonZeroCode_throwsMpesaException() {
        Map<String, Object> darajaResponse = Map.of(
                "CheckoutRequestID", "ws_CO_123",
                "ResponseCode", "1",
                "ResponseDescription", "Invalid credentials"
        );

        stubWebClient(darajaResponse);
        when(parentRepository.findById(parent.getId())).thenReturn(Optional.of(parent));

        assertThatThrownBy(() -> stkPushService.initiate(request(parent.getId())))
                .isInstanceOf(MpesaException.class)
                .hasMessageContaining("rejected by Daraja");
    }

    @Test
    void initiate_whenParentNotFound_throwsResourceNotFoundException() {
        UUID unknownId = UUID.randomUUID();
        when(parentRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stkPushService.initiate(request(unknownId)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Parent not found");
    }

    @SuppressWarnings("unchecked")
    private void stubWebClient(Map<String, Object> response) {
        WebClient webClient = mock(WebClient.class);
        WebClient.RequestBodyUriSpec uriSpec = mock(WebClient.RequestBodyUriSpec.class);
        WebClient.RequestBodySpec bodySpec = mock(WebClient.RequestBodySpec.class);
        WebClient.RequestHeadersSpec headersSpec = mock(WebClient.RequestHeadersSpec.class);
        WebClient.ResponseSpec responseSpec = mock(WebClient.ResponseSpec.class);

        when(webClientBuilder.build()).thenReturn(webClient);
        when(webClient.post()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString())).thenReturn(bodySpec);
        when(bodySpec.header(anyString(), anyString())).thenReturn(bodySpec);
        when(bodySpec.contentType(any(MediaType.class))).thenReturn(bodySpec);
        when(bodySpec.bodyValue(any())).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.just(response));
    }

    private StkPushRequest request(UUID parentId) {
        StkPushRequest req = new StkPushRequest();
        req.setParentId(parentId);
        req.setAmount(new BigDecimal("500"));
        req.setAccountReference("TEST");
        req.setDescription("Test STK");
        return req;
    }
}

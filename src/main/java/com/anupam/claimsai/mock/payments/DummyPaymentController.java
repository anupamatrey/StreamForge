package com.anupam.claimsai.mock.payments;

import java.util.Map;

import com.anupam.claimsai.exception.BadRequestException;
import com.anupam.claimsai.mock.config.DemoMockProperties;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mock/payments")
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class DummyPaymentController {

    private final DummyPaymentService service;
    private final DemoMockProperties props;

    public DummyPaymentController(DummyPaymentService service, DemoMockProperties props) {
        this.service = service;
        this.props = props;
    }

    @PostMapping
    public PaymentResponse initiate(@Valid @RequestBody PaymentInitiationRequest request) {
        return service.initiate(request);
    }

    @GetMapping("/{paymentReference}")
    public PaymentResponse get(@PathVariable String paymentReference) {
        return service.get(paymentReference);
    }

    @PostMapping("/{paymentReference}/simulate-success")
    public PaymentResponse succeed(@PathVariable String paymentReference,
                                   @RequestHeader("X-Demo-Callback-Secret") String secret) {
        requireSecret(secret);
        return service.complete(paymentReference);
    }

    @PostMapping("/{paymentReference}/simulate-failure")
    public PaymentResponse fail(@PathVariable String paymentReference,
                                @RequestHeader("X-Demo-Callback-Secret") String secret,
                                @RequestBody(required = false) Map<String, String> body) {
        requireSecret(secret);
        return service.fail(paymentReference, body == null ? null : body.get("reason"));
    }

    private void requireSecret(String secret) {
        if (!props.callbackSecret().equals(secret)) {
            throw new BadRequestException("Invalid demo callback secret");
        }
    }
}

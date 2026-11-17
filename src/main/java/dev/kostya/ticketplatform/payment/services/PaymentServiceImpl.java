package dev.kostya.ticketplatform.payment.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.payment.dto.request.PaymentCreateRequest;
import dev.kostya.ticketplatform.payment.dto.response.PaymentResponse;
import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.payment.enums.PaymentStatus;
import dev.kostya.ticketplatform.payment.gateway.PaymentGateway;
import dev.kostya.ticketplatform.payment.gateway.PaymentGatewayResult;
import dev.kostya.ticketplatform.payment.mapper.PaymentMapper;
import dev.kostya.ticketplatform.payment.repositories.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private final PaymentRepository repository;
    private final PaymentGateway gateway;
    private final PaymentMapper mapper;

    @Transactional
    @Override
    public PaymentResponse processPayment(PaymentCreateRequest request) {
        Payment payment = mapper.toEntity( request );

        payment = repository.save( payment );

        boolean shouldFail = Boolean.TRUE.equals( request.simulateFailure() );
        PaymentGatewayResult result = gateway.charge(
                request.orderId(),
                request.amount(),
                request.paymentMethod(),
                shouldFail
        );

        if (result.success()) {
            payment.setPaymentStatus( PaymentStatus.SUCCEEDED );
            payment.setExternalTransactionId( result.externalTransactionId() );
        } else {
            payment.setPaymentStatus( PaymentStatus.FAILED );
            payment.setFailureReason( result.failureReason() );
        }

        return mapper.toResponse( payment );
    }

    @Transactional
    @Override
    public PaymentResponse refundOrderPayment(Long orderId) {
        Payment payment = repository
                .findFirstByOrderIdAndPaymentStatus( orderId, PaymentStatus.SUCCEEDED )
                .orElseThrow( () -> new EntityNotFoundException("Succeeded payment for order", orderId) );

        PaymentGatewayResult result = gateway.refund(
                payment.getExternalTransactionId(),
                payment.getAmount()
        );

        if (!result.success()) {
            throw new BadRequestException("Refund failed: " + result.failureReason());
        }

        payment.setPaymentStatus( PaymentStatus.REFUNDED );
        return mapper.toResponse( payment );
    }

    @Transactional(readOnly = true)
    @Override
    public List<PaymentResponse> getPaymentsByOrderId(Long orderId) {
        return mapper.toResponseList(
                repository.findAllByOrderIdOrderByCreatedAtDesc( orderId )
        );
    }
}

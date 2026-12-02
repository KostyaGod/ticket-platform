package dev.kostya.ticketplatform.payment.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.payment.dto.request.PaymentCreateRequest;
import dev.kostya.ticketplatform.payment.dto.response.PaymentResponse;
import dev.kostya.ticketplatform.payment.entity.Payment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface PaymentMapper {
    @Mapping(target = "paymentStatus", constant = "PENDING")
    Payment toEntity(PaymentCreateRequest request);

    @Mapping(target = "auditMetadata", source = "entity")
    PaymentResponse toResponse(Payment entity);

    List<PaymentResponse> toResponseList(List<Payment> entityList);
}

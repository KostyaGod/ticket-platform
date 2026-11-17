package dev.kostya.ticketplatform.payment.gateway;

public record PaymentGatewayResult(
        boolean success,
        String externalTransactionId,
        String failureReason
) {
    public static PaymentGatewayResult success(String externalTransactionId) {
        return new PaymentGatewayResult(
                true,
                externalTransactionId,
                null
        );
    }

    public static PaymentGatewayResult failure(String reason) {
        return new PaymentGatewayResult(
                false,
                null,
                reason
        );
    }
}

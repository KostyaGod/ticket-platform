package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.LoginRequest;
import dev.kostya.ticketplatform.auth.dto.request.RegisterRequest;
import dev.kostya.ticketplatform.auth.security.AuthResult;
import dev.kostya.ticketplatform.auth.security.Tokens;

public interface AuthService {
    AuthResult login(LoginRequest request);
    AuthResult register(RegisterRequest register);
    AuthResult refresh(String refreshToken);
    void logout(String refreshToken);
}

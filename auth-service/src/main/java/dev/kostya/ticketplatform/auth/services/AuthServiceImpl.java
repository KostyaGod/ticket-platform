package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.LoginRequest;
import dev.kostya.ticketplatform.auth.dto.request.RegisterRequest;
import dev.kostya.ticketplatform.auth.dto.response.UserAccessResponse;
import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.enums.UserStatus;
import dev.kostya.ticketplatform.auth.exception.EmailAlreadyExistsException;
import dev.kostya.ticketplatform.auth.exception.InvalidCredentialsException;
import dev.kostya.ticketplatform.auth.exception.UserBlockedException;
import dev.kostya.ticketplatform.auth.exception.UsernameAlreadyExistsException;
import dev.kostya.ticketplatform.auth.mapper.UserMapper;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.auth.security.AuthResult;
import dev.kostya.ticketplatform.auth.security.Session;
import dev.kostya.ticketplatform.auth.security.Tokens;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.StaffAccessSnapshot;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Реализация сервиса аутентификации и авторизации пользователей.
 * <p>
 * Отвечает за:
 * <ul>
 *   <li>Вход пользователя по логину/email с проверкой хеша пароля и статуса учетной записи.</li>
 *   <li>Регистрацию новых пользователей с проверкой уникальности username/email и хешированием пароля BCrypt.</li>
 *   <li>Безопасную ротацию токенов (Refresh Flow) с защитой от Replay-атак через сверку JTI в Redis.</li>
 *   <li>Завершение сеанса (Logout) с удалением сессии из хранилища.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final JwtService jwtService;
    private final SessionService sessionService;
    private final StaffAccessService staffAccessService;
    private final UserRepository repository;
    private final UserMapper mapper;
    private final PasswordEncoder passwordEncoder;

    /**
     * Выполняет аутентификацию пользователя.
     * <p>
     * 1. Определяет тип логина (email или username) по наличию символа '@'.<br>
     * 2. Ищет активного (неудаленного) пользователя в БД.<br>
     * 3. Сверяет пароль через {@link PasswordEncoder#matches}.<br>
     * 4. Проверяет статус пользователя на предмет блокировки ({@link UserStatus#BLOCKED}).<br>
     * 5. Создает новую сессию в Redis и возвращает пару Access/Refresh токенов.
     *
     * @param request запрос на вход (логин/email и пароль)
     * @return {@link AuthResult}
     * @throws InvalidCredentialsException если логин или пароль не совпадают
     * @throws UserBlockedException        если учетная запись пользователя заблокирована
     */
    @Override
    public AuthResult login(LoginRequest request) {
        String login = request.login();

        Optional<User> foundOpt =
                login.contains("@")
                        ? repository.findByEmailAndDeletedAtIsNull(login)
                        : repository.findByUsernameAndDeletedAtIsNull(login);

        User user = foundOpt.orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(
                request.password(),
                user.getPasswordHash()
        )) {
            throw new InvalidCredentialsException();
        }

        if (user.getUserStatus() == UserStatus.BLOCKED) {
            throw new UserBlockedException();
        }

        return createSessionWithTokens(user);
    }

    /**
     * Регистрирует нового пользователя в системе.
     * Проверяет уникальность email и username среди неудаленных пользователей,
     * шифрует пароль алгоритмом BCrypt, сохраняет пользователя в БД и инициирует новую сессию.
     *
     * @param request данные для регистрации нового пользователя
     * @return {@link AuthResult}
     * @throws EmailAlreadyExistsException    если email уже занят
     * @throws UsernameAlreadyExistsException если username уже занят
     */
    @Transactional
    @Override
    public AuthResult register(RegisterRequest request) {
        if (repository.existsByEmailAndDeletedAtIsNull(request.email())) {
            throw new EmailAlreadyExistsException();
        }

        if (repository.existsByUsernameAndDeletedAtIsNull(request.username())) {
            throw new UsernameAlreadyExistsException();
        }

        User user = mapper.toEntity(request);
        user.setPasswordHash(
                passwordEncoder.encode(request.password())
        );

        User saved = repository.save(user);

        return createSessionWithTokens(saved);
    }

    /**
     * Выполняет безопасное обновление токенов доступа по Refresh токену.
     * <p>
     * Алгоритм ротации:
     * <ol>
     *   <li>Валидирует подпись и срок действия переданного токена.</li>
     *   <li>Извлекает из токена {@code oldJti} и {@code sessionId}.</li>
     *   <li>Проверяет в Redis, совпадает ли {@code oldJti} с текущим сохраненным JTI сессии.
     *       Если JTI не совпадает (попытка повторного использования токена) — запрос отклоняется.</li>
     *   <li>Извлекает пользователя и генерирует новый случайный {@code newJti}.</li>
     *   <li>Атомарно перезаписывает JTI сессии в Redis и выпускает новую пару токенов.</li>
     * </ol>
     *
     * @param refreshToken строка JWT Refresh токена
     * @return {@link AuthResult}
     * @throws InvalidCredentialsException если токен невалиден или сессия отозвана
     */
    @Override
    public AuthResult refresh(String refreshToken) {
        if (!jwtService.validateRefresh(refreshToken)) {
            throw new InvalidCredentialsException();
        }

        UUID oldJti = jwtService.extractJTI(refreshToken);
        UUID sessionId = jwtService.extractSessionIdRefresh(refreshToken);

        if (!sessionService.validate(sessionId, oldJti)) {
            throw new InvalidCredentialsException();
        }

        Long userId = jwtService.extractUserIdRefresh(refreshToken);
        User user = repository.findById(userId)
                .orElseThrow(InvalidCredentialsException::new);
        if (user.isDeleted() || user.getUserStatus() == UserStatus.BLOCKED) {
            throw new UserBlockedException();
        }
        UUID newJti = sessionService.rotateJTI(sessionId, oldJti)
                .orElseThrow(InvalidCredentialsException::new);
        List<AccessScope> scopes = loadAndCacheScopesIfNeeded(user);
        UserPrincipal principal = authenticate(user, sessionId, scopes);
        Tokens tokens = jwtService.generateTokenPair(
                principal,
                sessionId,
                newJti
        );

        return new AuthResult(tokens, UserAccessResponse.from(principal));
    }

    @Override
    public void logout(String refreshToken) {
        if (!jwtService.validateRefresh(refreshToken)) {
            throw new InvalidCredentialsException();
        }

        UUID jti = jwtService.extractJTI(refreshToken);
        UUID sessionId = jwtService.extractSessionIdRefresh(refreshToken);
        if (!sessionService.validate(sessionId, jti)) {
            throw new InvalidCredentialsException();
        }

        Long userId = jwtService.extractUserIdRefresh(refreshToken);
        sessionService.deleteSession(sessionId, userId);
    }

    private AuthResult createSessionWithTokens(User saved) {
        List<AccessScope> scopes = loadAndCacheScopesIfNeeded(saved);
        UserPrincipal basePrincipal = new UserPrincipal(saved.getId(), saved.getRole(), null, scopes);
        Session session = sessionService.createSession(basePrincipal);
        UserPrincipal principal = authenticate(saved, session.getSessionId(), scopes);
        Tokens tokens = jwtService.generateTokenPair(
                principal,
                session.getSessionId(),
                session.getJti()
        );

        return new AuthResult(tokens, UserAccessResponse.from(principal));
    }

    private List<AccessScope> loadAndCacheScopesIfNeeded(User user) {
        if (user.getRole() == Role.ROLE_CLIENT) {
            return List.of();
        }
        StaffAccessSnapshot snapshot = staffAccessService.loadAndCache(user.getId());
        return snapshot.scopes();
    }

    private UserPrincipal authenticate(User user, UUID sessionId, List<AccessScope> scopes) {
        UserPrincipal principal = new UserPrincipal(
                user.getId(),
                user.getRole(),
                sessionId,
                scopes
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        principal.getAuthorities()
                )
        );
        return principal;
    }
}

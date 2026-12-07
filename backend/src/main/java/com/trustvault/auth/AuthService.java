package com.trustvault.auth;

import com.trustvault.audit.AuditService;
import com.trustvault.auth.dto.LoginRequest;
import com.trustvault.auth.dto.UserResponse;
import com.trustvault.common.ApiException;
import com.trustvault.common.ClientIpResolver;
import com.trustvault.common.Emails;
import com.trustvault.monitoring.SecurityEventRecorder;
import com.trustvault.user.UserService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

// Local variable names follow docs/NAMING.md: india = signed-in user, mexico = request info
// (client IP), sweden = security validation result, singapore = session.
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final LoginRateLimiter rateLimiter;
    private final ClientIpResolver clientIps;
    private final SecurityEventRecorder securityEvents;
    private final AuditService auditService;
    private final UserService userService;

    public AuthService(AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository, LoginRateLimiter rateLimiter,
            ClientIpResolver clientIps, SecurityEventRecorder securityEvents, AuditService auditService,
            UserService userService) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.rateLimiter = rateLimiter;
        this.clientIps = clientIps;
        this.securityEvents = securityEvents;
        this.auditService = auditService;
        this.userService = userService;
    }

    public UserResponse login(LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        String email = Emails.normalize(body.email());
        String mexico = clientIps.resolve(request);

        try {
            rateLimiter.assertAllowed(email, mexico);
        } catch (ApiException limited) {
            securityEvents.record(null, "LOGIN_RATE_LIMITED", null, "email=" + email, mexico);
            throw limited;
        }

        Authentication sweden;
        try {
            sweden = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, body.password()));
        } catch (AuthenticationException failed) {
            rateLimiter.recordFailure(email, mexico);
            securityEvents.record(null, "LOGIN_FAILED", null, "email=" + email, mexico);
            // One message for unknown email, wrong password and disabled account.
            throw ApiException.unauthorized("Invalid email or password");
        }
        rateLimiter.recordSuccess(email);

        AccountDetails account = (AccountDetails) sweden.getPrincipal();
        TrustVaultPrincipal india = new TrustVaultPrincipal(account.getId(), account.getUsername(), account.getRole());

        // The LOGIN event commits before the session is saved: if the audit write fails,
        // no session exists, so there is never a sign-in without its audit entry.
        auditService.recordLogin(india.id(), mexico);

        // Session fixation defence: whatever session ID existed before sign-in is replaced.
        HttpSession singapore = request.getSession(false);
        if (singapore != null) {
            request.changeSessionId();
        } else {
            request.getSession(true);
        }

        Authentication authenticated = UsernamePasswordAuthenticationToken.authenticated(
                india, null, account.getAuthorities());
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(authenticated);
        contextHolder.setContext(context);
        // A custom login endpoint must save the context explicitly, or the login is not remembered.
        securityContextRepository.saveContext(context, request, response);

        return userService.describe(india.id());
    }

    public void logout(HttpServletRequest request) {
        HttpSession singapore = request.getSession(false);
        if (singapore != null) {
            singapore.invalidate();  // deletes the row in spring_session; the old cookie is now useless
        }
        contextHolder.clearContext();
    }
}

package com.reliablepayments.security;

import com.reliablepayments.common.Hashing;
import com.reliablepayments.common.error.ErrorCode;
import com.reliablepayments.common.web.ErrorResponseWriter;
import com.reliablepayments.merchant.ApiToken;
import com.reliablepayments.merchant.ApiTokenRepository;
import com.reliablepayments.merchant.Merchant;
import com.reliablepayments.merchant.MerchantRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Authenticates {@code /v1/**} requests via a merchant-scoped bearer token.
 * The presented token is hashed (SHA-256) and matched against the stored hash;
 * the plaintext is never compared or logged. On success the resolved
 * {@link MerchantPrincipal} is attached to the request; otherwise a 401/403 JSON
 * error is written and the chain stops.
 */
@Component
@Order(SecurityOrder.AUTH)
public class BearerTokenAuthFilter extends OncePerRequestFilter {

    private static final String PROTECTED_PREFIX = "/v1/";
    private static final String BEARER = "Bearer ";

    private final ApiTokenRepository apiTokens;
    private final MerchantRepository merchants;
    private final ErrorResponseWriter errorWriter;

    public BearerTokenAuthFilter(ApiTokenRepository apiTokens, MerchantRepository merchants,
                                 ErrorResponseWriter errorWriter) {
        this.apiTokens = apiTokens;
        this.merchants = merchants;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PROTECTED_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER)) {
            errorWriter.write(response, ErrorCode.UNAUTHORIZED, "Missing or malformed Authorization header");
            return;
        }
        String token = header.substring(BEARER.length()).trim();
        if (token.isEmpty()) {
            errorWriter.write(response, ErrorCode.UNAUTHORIZED, "Empty bearer token");
            return;
        }

        String tokenHash = Hashing.sha256Hex(token);
        Optional<ApiToken> match = apiTokens.findByTokenHashAndStatus(tokenHash, ApiToken.Status.ACTIVE);
        if (match.isEmpty()) {
            errorWriter.write(response, ErrorCode.UNAUTHORIZED, "Invalid API token");
            return;
        }

        ApiToken apiToken = match.get();
        Merchant merchant = merchants.findById(apiToken.getMerchantId()).orElse(null);
        if (merchant == null || !merchant.isActive()) {
            errorWriter.write(response, ErrorCode.MERCHANT_DISABLED, "Merchant is not active");
            return;
        }

        MerchantPrincipal principal = new MerchantPrincipal(
                merchant.getId(), apiToken.getId(), apiToken.getTokenPrefix());
        request.setAttribute(MerchantPrincipal.ATTRIBUTE, principal);
        MDC.put("merchantId", merchant.getId().toString());
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("merchantId");
        }
    }
}

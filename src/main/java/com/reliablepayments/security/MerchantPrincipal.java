package com.reliablepayments.security;

import java.util.UUID;

/**
 * The authenticated caller, resolved from a bearer token and made available to
 * controllers via {@link AuthenticatedMerchant}.
 */
public record MerchantPrincipal(UUID merchantId, UUID tokenId, String tokenPrefix) {

    /** Request attribute key under which the filter stores the principal. */
    public static final String ATTRIBUTE = MerchantPrincipal.class.getName();
}

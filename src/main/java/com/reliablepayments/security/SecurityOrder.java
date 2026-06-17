package com.reliablepayments.security;

/**
 * Filter ordering constants. Auth runs before rate limiting so that limits are
 * applied per authenticated merchant.
 */
public final class SecurityOrder {

    public static final int AUTH = 10;
    public static final int RATE_LIMIT = 20;

    private SecurityOrder() {
    }
}

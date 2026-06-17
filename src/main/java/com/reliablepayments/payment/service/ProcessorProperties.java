package com.reliablepayments.payment.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the simulated processor.
 *
 * @param declineAmountMinor a sentinel amount that the simulated processor will
 *        decline (producing a FAILED payment). Defaults to -1, meaning "never
 *        decline". Documented in the README so the FAILED path can be exercised.
 */
@ConfigurationProperties(prefix = "app.processor")
public record ProcessorProperties(long declineAmountMinor) {

    public ProcessorProperties {
        // no normalization needed
    }

    public static ProcessorProperties defaults() {
        return new ProcessorProperties(-1L);
    }
}

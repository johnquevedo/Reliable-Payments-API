package com.reliablepayments.security;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Supplies the {@link MerchantPrincipal} stored on the request by
 * {@link BearerTokenAuthFilter} to any parameter annotated
 * {@link AuthenticatedMerchant}.
 */
public class MerchantArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(AuthenticatedMerchant.class)
                && MerchantPrincipal.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Object principal = webRequest.getAttribute(MerchantPrincipal.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (principal == null) {
            // The auth filter guards /v1/** so this should never happen there.
            throw new IllegalStateException("No authenticated merchant on request");
        }
        return principal;
    }
}

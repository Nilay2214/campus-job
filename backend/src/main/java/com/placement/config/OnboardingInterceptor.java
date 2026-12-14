package com.placement.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/**
 * Prevents accounts with incomplete mobile onboarding from accessing API workflows.
 * Authentication endpoints are excluded in {@link WebMvcConfig}; onboarding endpoints
 * validate their restricted token in the controller.
 */
@Component
public class OnboardingInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserDetails userDetails
                && userDetails.isPhoneOnboardingRequired()) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\":\"Please provide your mobile number to complete account onboarding.\","
                            + "\"code\":\"PHONE_ONBOARDING_REQUIRED\","
                            + "\"requiresPhoneOnboarding\":true}"
            );
            return false;
        }
        return true;
    }
}

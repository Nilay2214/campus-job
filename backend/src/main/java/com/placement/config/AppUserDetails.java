package com.placement.config;

import com.placement.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Collection;
import java.util.List;

/**
 * Spring Security {@code UserDetails} implementation carrying the database
 * {@code tokenVersion} so JWT validation can enforce token revocation alongside
 * account enabled status.
 */
public class AppUserDetails extends org.springframework.security.core.userdetails.User {

    private final int tokenVersion;
    private final boolean phoneOnboardingRequired;
    private final boolean demoData;

    public AppUserDetails(
            String username,
            String password,
            boolean enabled,
            int tokenVersion,
            Collection<? extends GrantedAuthority> authorities) {
        this(username, password, enabled, tokenVersion, false, false, authorities);
    }

    public AppUserDetails(
            String username,
            String password,
            boolean enabled,
            int tokenVersion,
            boolean phoneOnboardingRequired,
            Collection<? extends GrantedAuthority> authorities) {
        this(username, password, enabled, tokenVersion, phoneOnboardingRequired, false, authorities);
    }

    public AppUserDetails(
            String username,
            String password,
            boolean enabled,
            int tokenVersion,
            boolean phoneOnboardingRequired,
            boolean demoData,
            Collection<? extends GrantedAuthority> authorities) {
        super(username, password, enabled && !demoData, true, true, !demoData, authorities);
        this.tokenVersion = Math.max(0, tokenVersion);
        this.phoneOnboardingRequired = phoneOnboardingRequired;
        this.demoData = demoData;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public boolean isPhoneOnboardingRequired() {
        return phoneOnboardingRequired;
    }

    public boolean isDemoData() {
        return demoData;
    }

    public static AppUserDetails from(User user) {
        String safePassword = (user.getPassword() != null && !user.getPassword().isBlank())
                ? user.getPassword()
                : "N/A";
        int version = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        return new AppUserDetails(
                user.getEmail(),
                safePassword,
                user.isEnabled(),
                version,
                user.isPhoneOnboardingRequired(),
                user.isDemoData(),
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }
}

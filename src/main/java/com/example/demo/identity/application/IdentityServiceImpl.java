package com.example.demo.identity.application;

import com.example.demo.common.security.PicusUserDetails;
import com.example.demo.identity.api.CurrentUser;
import com.example.demo.identity.api.IdentityApi;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class IdentityServiceImpl implements IdentityApi {

    @Override
    public CurrentUser getCurrentUser() {
        return findCurrentUser()
                .orElseThrow(() -> new IllegalStateException("Nessun utente autenticato trovato nel contesto di sicurezza."));
    }

    @Override
    public Optional<CurrentUser> findCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof PicusUserDetails userDetails) {
            return Optional.of(new CurrentUser(
                    userDetails.getUsername(),
                    userDetails.getRole(),
                    userDetails.getOrganizationId()
            ));
        }
        return Optional.empty();
    }
}

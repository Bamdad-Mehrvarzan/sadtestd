package com.example.demo.identity.api;

import java.util.Optional;

public interface IdentityApi {
    CurrentUser getCurrentUser();
    Optional<CurrentUser> findCurrentUser();
}

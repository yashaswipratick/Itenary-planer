package com.roamplan.auth;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin endpoints. Only reachable with a valid Google ID token of an allow-listed account (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    /** Who is signed in. Echoes only the caller's own profile from their token. */
    public record Me(String email, String name, String picture) {
    }

    @GetMapping("/me")
    public Me me(@AuthenticationPrincipal Jwt jwt) {
        return new Me(jwt.getClaimAsString("email"), jwt.getClaimAsString("name"), jwt.getClaimAsString("picture"));
    }
}

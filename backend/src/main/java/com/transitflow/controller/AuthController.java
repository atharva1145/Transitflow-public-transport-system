package com.transitflow.controller;

import com.transitflow.security.JwtTokenService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;

    public AuthController(AuthenticationManager authenticationManager, JwtTokenService jwtTokenService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenService = jwtTokenService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest req) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.username(), req.password()));
        String token = jwtTokenService.generateToken(auth.getName(), "OPERATOR");
        return Map.of(
                "token", token,
                "username", auth.getName(),
                "role", "OPERATOR",
                "expiresInSeconds", jwtTokenService.getTtlSeconds()
        );
    }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Map.of("authenticated", false, "role", "PASSENGER");
        }
        return Map.of(
                "authenticated", true,
                "username", authentication.getName(),
                "role", "OPERATOR"
        );
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }
}

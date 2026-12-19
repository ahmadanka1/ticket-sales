package com.ahmadanka.ticket_sales.controller;

import com.ahmadanka.ticket_sales.dto.RegisterRequest;
import com.ahmadanka.ticket_sales.error.UsernameTakenException;
import com.ahmadanka.ticket_sales.model.AppUser;
import com.ahmadanka.ticket_sales.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;


    public AuthController(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @PostMapping("/auth/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody RegisterRequest req) {
        String username = req.username().trim();
        if (users.existsByUsername(username)) {
            throw new UsernameTakenException();
        }
        try {
            AppUser saved = users.save(new AppUser(username, encoder.encode(req.password())));
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of("id", saved.getId(), "username", saved.getUsername()));
        } catch (DataIntegrityViolationException e) {
            throw new UsernameTakenException();
        }
    }
}

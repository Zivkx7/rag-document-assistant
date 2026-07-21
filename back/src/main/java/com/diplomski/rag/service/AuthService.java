package com.diplomski.rag.service;

import com.diplomski.rag.domain.Role;
import com.diplomski.rag.domain.User;
import com.diplomski.rag.dto.auth.AuthResponse;
import com.diplomski.rag.dto.auth.ChangePasswordRequest;
import com.diplomski.rag.dto.auth.LoginRequest;
import com.diplomski.rag.dto.auth.RegisterRequest;
import com.diplomski.rag.dto.auth.UserProfileResponse;
import com.diplomski.rag.dto.auth.UserSummaryResponse;
import com.diplomski.rag.exception.ApiException;
import com.diplomski.rag.repository.UserRepository;
import com.diplomski.rag.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            UserDetailsService userDetailsService,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw ApiException.conflict("Korisnicko ime je vec zauzeto");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw ApiException.conflict("Email je vec registrovan");
        }

        // Prvi registrovani korisnik postaje ADMIN, ostali su USER po difoltu.
        Role role = userRepository.count() == 0 ? Role.ADMIN : Role.USER;

        User user = new User();
        user.setUsername(request.username());
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(role);

        userRepository.save(user);

        return new AuthResponse(jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername())),
                user.getUsername(), user.getRole().name());
    }

    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> ApiException.notFound("Korisnik nije pronadjen"));

        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()));

        return new AuthResponse(token, user.getUsername(), user.getRole().name());
    }

    public UserProfileResponse getProfile(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> ApiException.notFound("Korisnik nije pronadjen"));
        return UserProfileResponse.from(user);
    }

    @Transactional
    public void changePassword(String username, ChangePasswordRequest request) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> ApiException.notFound("Korisnik nije pronadjen"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw ApiException.badRequest("Trenutna lozinka nije tacna");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    public List<UserSummaryResponse> listUsers() {
        return userRepository.findAll().stream()
                .map(UserSummaryResponse::from)
                .toList();
    }
}

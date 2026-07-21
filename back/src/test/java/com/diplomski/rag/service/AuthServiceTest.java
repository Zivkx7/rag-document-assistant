package com.diplomski.rag.service;

import com.diplomski.rag.domain.Role;
import com.diplomski.rag.domain.User;
import com.diplomski.rag.dto.auth.AuthResponse;
import com.diplomski.rag.dto.auth.ChangePasswordRequest;
import com.diplomski.rag.dto.auth.RegisterRequest;
import com.diplomski.rag.exception.ApiException;
import com.diplomski.rag.repository.UserRepository;
import com.diplomski.rag.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserDetailsService userDetailsService;
    @Mock
    private JwtService jwtService;

    private AuthService authService;

    private AuthService newService() {
        return new AuthService(userRepository, passwordEncoder, authenticationManager, userDetailsService, jwtService);
    }

    private void stubTokenGeneration() {
        UserDetails userDetails = mock(UserDetails.class);
        when(userDetailsService.loadUserByUsername(anyString())).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("test-token");
    }

    @Test
    void register_firstUser_becomesAdmin() {
        authService = newService();
        when(userRepository.existsByUsername("admin1")).thenReturn(false);
        when(userRepository.existsByEmail("admin1@example.com")).thenReturn(false);
        when(userRepository.count()).thenReturn(0L);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        stubTokenGeneration();

        AuthResponse response = authService.register(
                new RegisterRequest("admin1", "admin1@example.com", "password123"));

        assertThat(response.role()).isEqualTo(Role.ADMIN.name());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(captor.getValue().getPassword()).isEqualTo("hashed");
    }

    @Test
    void register_secondUser_becomesUser() {
        authService = newService();
        when(userRepository.existsByUsername("user1")).thenReturn(false);
        when(userRepository.existsByEmail("user1@example.com")).thenReturn(false);
        when(userRepository.count()).thenReturn(1L);
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        stubTokenGeneration();

        AuthResponse response = authService.register(
                new RegisterRequest("user1", "user1@example.com", "password123"));

        assertThat(response.role()).isEqualTo(Role.USER.name());
    }

    @Test
    void register_duplicateUsername_throwsConflict() {
        authService = newService();
        when(userRepository.existsByUsername("admin1")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("admin1", "new@example.com", "password123")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Korisnicko ime");
    }

    @Test
    void register_duplicateEmail_throwsConflict() {
        authService = newService();
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("admin1@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("newuser", "admin1@example.com", "password123")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Email");
    }

    @Test
    void changePassword_wrongCurrentPassword_throwsBadRequest() {
        authService = newService();
        User user = new User();
        user.setUsername("admin1");
        user.setPassword("hashed-old");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed-old")).thenReturn(false);

        assertThatThrownBy(() -> authService.changePassword(
                "admin1", new ChangePasswordRequest("wrong", "newpassword123")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Trenutna lozinka");
    }

    @Test
    void changePassword_correctCurrentPassword_updatesPassword() {
        authService = newService();
        User user = new User();
        user.setUsername("admin1");
        user.setPassword("hashed-old");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("oldpass", "hashed-old")).thenReturn(true);
        when(passwordEncoder.encode("newpass123")).thenReturn("hashed-new");

        authService.changePassword("admin1", new ChangePasswordRequest("oldpass", "newpass123"));

        assertThat(user.getPassword()).isEqualTo("hashed-new");
        verify(userRepository).save(user);
    }

    @Test
    void changePassword_userNotFound_throwsNotFound() {
        authService = newService();
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.changePassword(
                "ghost", new ChangePasswordRequest("a", "newpassword123")))
                .isInstanceOf(ApiException.class);
    }
}

package com.training.userregistration.service;

import com.training.userregistration.dto.RegisterRequest;
import com.training.userregistration.dto.UpdateUserRequest;
import com.training.userregistration.dto.UserResponse;
import com.training.userregistration.exception.DuplicateEmailException;
import com.training.userregistration.exception.ResourceNotFoundException;
import com.training.userregistration.model.Status;
import com.training.userregistration.model.User;
import com.training.userregistration.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    @Test
    void registerCreatesActiveUserAndExcludesPasswordFromResponse() {
        RegisterRequest request = new RegisterRequest();
        request.setFirstName(" Arun ");
        request.setLastName(" Kumar ");
        request.setEmail(" Arun@Example.com ");
        request.setPassword("StrongPass123");
        request.setMobileNumber("9876543210");

        when(userRepository.existsByEmailIgnoreCase("arun@example.com")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass123")).thenReturn("$2a$10$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId("675a1f2b9c8e7d6a5b4c3d2e");
            return saved;
        });

        UserResponse response = userService.register(request);

        assertThat(response.id()).isEqualTo("675a1f2b9c8e7d6a5b4c3d2e");
        assertThat(response.firstName()).isEqualTo("Arun");
        assertThat(response.lastName()).isEqualTo("Kumar");
        assertThat(response.email()).isEqualTo("arun@example.com");
        assertThat(response.mobileNumber()).isEqualTo("9876543210");
        assertThat(response.status()).isEqualTo(Status.ACTIVE);
    }

    @Test
    void registerThrowsWhenEmailExists() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("arun@example.com");
        when(userRepository.existsByEmailIgnoreCase("arun@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(request))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void updateUserAllowsSameEmailAndUpdatesStatus() {
        User existing = new User("Arun", "Kumar", "arun@example.com", "hash", "9876543210", Status.ACTIVE);
        existing.setId("user-1");

        UpdateUserRequest request = new UpdateUserRequest();
        request.setFirstName("Arun Raj");
        request.setLastName("Kumar");
        request.setEmail("arun@example.com");
        request.setMobileNumber("9876543210");
        request.setStatus(Status.INACTIVE);

        when(userRepository.findById("user-1")).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("arun@example.com", "user-1")).thenReturn(false);
        when(userRepository.save(existing)).thenReturn(existing);

        UserResponse response = userService.updateUser("user-1", request);

        assertThat(response.firstName()).isEqualTo("Arun Raj");
        assertThat(response.status()).isEqualTo(Status.INACTIVE);
    }

    @Test
    void getAllAndDeleteUserDelegateToRepository() {
        User existing = new User("Arun", "Kumar", "arun@example.com", "hash", "9876543210", Status.ACTIVE);
        existing.setId("user-1");
        when(userRepository.findAll()).thenReturn(List.of(existing));
        when(userRepository.findById("user-1")).thenReturn(Optional.of(existing));
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        assertThat(userService.getAllUsers()).hasSize(1);
        userService.deleteUser("user-1");
        verify(userRepository).delete(existing);

        assertThatThrownBy(() -> userService.getUserById("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

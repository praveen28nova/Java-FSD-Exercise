package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserRequest;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ForbiddenException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<UserResponseDto> findAll() {
        return userRepository.findAll().stream().map(this::toDto).toList();
    }

    public UserResponseDto findById(String id) {
        return toDto(findUser(id));
    }

    public User findUser(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    public User findActiveUser(String id) {
        User user = findUser(id);
        if (!user.isActive()) {
            throw new ForbiddenException("User account is inactive");
        }
        return user;
    }

    public UserResponseDto createUser(CreateUserRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BadRequestException("Email already registered");
        }

        Instant now = Instant.now();

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole() != null ? request.getRole() : Role.USER);
        user.setActive(true);
        user.setActiveRequestCount(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.setVersion(0);

        User savedUser = userRepository.save(user);
        return toDto(savedUser);
    }

    public UserResponseDto setActive(String id, boolean active) {
        User user = findUser(id);
        user.setActive(active);
        user.setUpdatedAt(Instant.now());
        user.setVersion(user.getVersion() + 1);
        return toDto(userRepository.save(user));
    }

    public UserResponseDto updateRole(String id, Role role) {
        User user = findUser(id);
        user.setRole(role);
        user.setUpdatedAt(Instant.now());
        user.setVersion(user.getVersion() + 1);
        return toDto(userRepository.save(user));
    }

    public void adjustActiveRequestCount(String userId, int delta) {
        if (userId == null) {
            return;
        }
        userRepository.findById(userId).ifPresent(user -> {
            int updated = Math.max(0, user.getActiveRequestCount() + delta);
            user.setActiveRequestCount(updated);
            user.setUpdatedAt(Instant.now());
            userRepository.save(user);
        });
    }

    public UserResponseDto toDto(User user) {
        return new UserResponseDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getActiveRequestCount()
        );
    }
}

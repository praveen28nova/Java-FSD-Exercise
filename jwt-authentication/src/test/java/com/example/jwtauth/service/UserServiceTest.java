package com.example.jwtauth.service;

import com.example.jwtauth.dto.admin.AdminDashboardResponse;
import com.example.jwtauth.dto.admin.CreateUserRequest;
import com.example.jwtauth.dto.user.UserSummaryResponse;
import com.example.jwtauth.mapper.UserMapper;
import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserService userService;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userService = new UserService(userRepository, new UserMapper(), passwordEncoder);
    }

    @Test
    void adminCannotRemoveOwnAdminRole() {
        User admin = new User("Admin", "admin@example.com", "hash", Set.of(Role.ADMIN));
        admin.setId("u1");
        when(userRepository.findById("u1")).thenReturn(Optional.of(admin));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> userService.updateRoles("u1", Set.of(Role.USER), "admin@example.com"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void updateRolesForUnknownUserReturns404() {
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> userService.updateRoles("missing", Set.of(Role.ADMIN), "admin@example.com"));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void createUserWithDuplicateEmailThrows409() {
        when(userRepository.existsByEmail("priya@example.com")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> userService.createUser(new CreateUserRequest("Priya", "priya@example.com", "Priya@12345", Set.of(Role.ADMIN))));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void adminDashboardReturnsCountsAndRecentUsers() {
        User u = new User("John", "john@example.com", "hash", Set.of(Role.USER));
        u.setId("u2");
        when(userRepository.count()).thenReturn(2L);
        when(userRepository.countByRolesContaining(Role.ADMIN)).thenReturn(1L);
        when(userRepository.countByRolesContaining(Role.USER)).thenReturn(1L);
        when(userRepository.findTop5ByOrderByCreatedAtDesc()).thenReturn(List.of(u));

        AdminDashboardResponse dashboard = userService.adminDashboard();
        assertEquals(2L, dashboard.totalUsers());
        assertEquals(1L, dashboard.adminCount());
        assertEquals(1L, dashboard.userCount());
        assertEquals(1, dashboard.recentUsers().size());
        UserSummaryResponse summary = dashboard.recentUsers().get(0);
        assertEquals("john@example.com", summary.email());
    }
}

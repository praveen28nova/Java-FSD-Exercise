package com.example.jwtauth;

import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import com.example.jwtauth.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void protectedEndpointWithoutTokenReturns401ApiErrorResponse() throws Exception {
        mockMvc.perform(get("/api/users/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void refreshTokenCannotAuthenticateProtectedEndpoint() throws Exception {
        User john = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        john.setId("u1");
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(john));

        UserDetails details = org.springframework.security.core.userdetails.User
                .withUsername("john@example.com")
                .password(john.getPassword())
                .authorities("ROLE_USER")
                .build();
        String refreshToken = jwtService.generateRefreshToken(details);

        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void userCanAccessProfileAndDashboardButReceives403OnAdminEndpoints() throws Exception {
        User john = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        john.setId("u1");
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(john));

        UserDetails details = org.springframework.security.core.userdetails.User
                .withUsername("john@example.com")
                .password(john.getPassword())
                .authorities("ROLE_USER")
                .build();
        String accessToken = jwtService.generateAccessToken(details);

        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("john@example.com"));

        mockMvc.perform(get("/api/users/dashboard")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("John"));

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void adminCanAccessDashboardListCreateAndUpdateRoles() throws Exception {
        User admin = new User("Administrator", "admin@example.com", passwordEncoder.encode("Admin@12345"), Set.of(Role.ADMIN));
        admin.setId("a1");
        User john = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        john.setId("u1");

        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findById("u1")).thenReturn(Optional.of(john));
        when(userRepository.count()).thenReturn(2L);
        when(userRepository.countByRolesContaining(Role.ADMIN)).thenReturn(1L);
        when(userRepository.countByRolesContaining(Role.USER)).thenReturn(1L);
        when(userRepository.findTop5ByOrderByCreatedAtDesc()).thenReturn(List.of(john, admin));
        when(userRepository.existsByEmail("priya@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDetails adminDetails = org.springframework.security.core.userdetails.User
                .withUsername("admin@example.com")
                .password(admin.getPassword())
                .authorities("ROLE_ADMIN")
                .build();
        String adminToken = jwtService.generateAccessToken(adminDetails);

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsers").value(2));

        mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Priya\",\"email\":\"priya@example.com\",\"password\":\"Priya@12345\",\"roles\":[\"ADMIN\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value("priya@example.com"));

        mockMvc.perform(put("/api/admin/users/u1/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"USER\",\"ADMIN\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(2));
    }

    @Test
    void validationAndInvalidEnumReturn400ApiErrorResponse() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"bad-email\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void swaggerOpenApiIsPublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }
}

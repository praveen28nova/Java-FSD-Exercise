package com.example.approvalflow;

import com.example.approvalflow.enums.Role;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import com.example.approvalflow.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @MockitoBean
    private RequestRepository requestRepository;

    @Test
    void rejectsUnauthenticatedAccessWith401Json() throws Exception {
        mockMvc.perform(get("/api/requests"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void rejectsInvalidJwtWith401Json() throws Exception {
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void loginAndAuthenticatedEndpointsEnforceJwtAndRoles() throws Exception {
        User regularUser = new User();
        regularUser.setId("6744b0a1f1a2b3c4d5e6f004");
        regularUser.setName("Asha Nair");
        regularUser.setEmail("asha@approvalflow.test");
        regularUser.setPasswordHash(passwordEncoder.encode("Password@123"));
        regularUser.setRole(Role.USER);
        regularUser.setActive(true);

        when(userRepository.findByEmailIgnoreCase("asha@approvalflow.test")).thenReturn(Optional.of(regularUser));
        when(userRepository.findById(regularUser.getId())).thenReturn(Optional.of(regularUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest r = inv.getArgument(0);
            r.setId("6744c0a1f1a2b3c4d5e6f701");
            return r;
        });

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"asha@approvalflow.test\",\"password\":\"Password@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("USER"));

        String userToken = jwtService.generateToken(regularUser);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("asha@approvalflow.test"));

        // USER cannot access ADMIN endpoint
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test\",\"email\":\"t@test.com\",\"password\":\"Password@123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));

        // USER can create an approval request without passing createdByUserId
        mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Cloud Access\",\"description\":\"Need staging read access\",\"category\":\"IT\",\"priority\":\"MEDIUM\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.createdBy.userId").value(regularUser.getId()));

        // Inactive user's JWT is rejected with 403
        User inactiveUser = new User();
        inactiveUser.setId("6744b0a1f1a2b3c4d5e6f007");
        inactiveUser.setName("Suresh Babu");
        inactiveUser.setEmail("suresh@approvalflow.test");
        inactiveUser.setPasswordHash(passwordEncoder.encode("Password@123"));
        inactiveUser.setRole(Role.USER);
        inactiveUser.setActive(false);

        when(userRepository.findByEmailIgnoreCase("suresh@approvalflow.test")).thenReturn(Optional.of(inactiveUser));
        String inactiveToken = jwtService.generateToken(inactiveUser);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + inactiveToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));

        // ADMIN can create a user and REVIEWER can approve
        User adminUser = new User();
        adminUser.setId("6744b0a1f1a2b3c4d5e6f001");
        adminUser.setName("Priya Sharma");
        adminUser.setEmail("admin@approvalflow.test");
        adminUser.setPasswordHash(passwordEncoder.encode("Password@123"));
        adminUser.setRole(Role.ADMIN);
        adminUser.setActive(true);

        when(userRepository.findByEmailIgnoreCase("admin@approvalflow.test")).thenReturn(Optional.of(adminUser));
        when(userRepository.existsByEmailIgnoreCase("new.reviewer@approvalflow.test")).thenReturn(false);

        String adminToken = jwtService.generateToken(adminUser);

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Reviewer\",\"email\":\"new.reviewer@approvalflow.test\",\"password\":\"Password@123\",\"role\":\"REVIEWER\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("REVIEWER"));
    }

    @Test
    void swaggerOpenApiEndpointIsAccessibleWithoutAuth() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }
}

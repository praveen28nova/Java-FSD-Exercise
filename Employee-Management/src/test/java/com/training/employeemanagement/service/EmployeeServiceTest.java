package com.training.employeemanagement.service;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmployeeException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.model.Employee;
import com.training.employeemanagement.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private EmployeeService employeeService;

    private EmployeeRequest buildRequest() {
        EmployeeRequest r = new EmployeeRequest();
        r.setFirstName("Priya");
        r.setLastName("Sharma");
        r.setEmail("Priya@Example.com");
        r.setMobileNumber("9876543210");
        r.setDateOfBirth(LocalDate.of(1996, 5, 10));
        r.setGender("female");
        r.setDepartment("it");
        r.setDesignation("Software Engineer");
        r.setSalary(60000.0);
        r.setJoiningDate(LocalDate.now());
        r.setEmploymentType("full_time");
        r.setExperience(3);
        r.setSkills(List.of("Java", "Spring Boot"));
        r.setPinCode("600001");
        r.setAddress("12 Anna Salai, Chennai");
        return r;
    }

    @Test
    void createEmployeePersistsDocumentAndNormalizesFields() {
        EmployeeRequest request = buildRequest();
        when(employeeRepository.existsByEmailIgnoreCase("priya@example.com")).thenReturn(false);
        when(employeeRepository.existsByMobileNumber("9876543210")).thenReturn(false);
        when(employeeRepository.save(any(Employee.class))).thenAnswer(invocation -> {
            Employee saved = invocation.getArgument(0);
            saved.setEmployeeId("675a1f2b9c8e7d6a5b4c3d99");
            return saved;
        });

        EmployeeResponse response = employeeService.createEmployee(request);

        assertThat(response.employeeId()).isEqualTo("675a1f2b9c8e7d6a5b4c3d99");
        assertThat(response.email()).isEqualTo("priya@example.com");
        assertThat(response.department()).isEqualTo("IT");
        assertThat(response.employmentType()).isEqualTo("FULL_TIME");
        assertThat(response.gender()).isEqualTo("FEMALE");
    }

    @Test
    void createEmployeeRejectsDuplicateEmail() {
        EmployeeRequest request = buildRequest();
        when(employeeRepository.existsByEmailIgnoreCase("priya@example.com")).thenReturn(true);

        assertThatThrownBy(() -> employeeService.createEmployee(request))
                .isInstanceOf(DuplicateEmployeeException.class);
    }

    @Test
    void updateEmployeeAllowsSameEmailAndMobileForSameId() {
        Employee existing = new Employee("Priya", "Sharma", "priya@example.com", "9876543210",
                LocalDate.of(1996, 5, 10), "FEMALE", "IT", "Software Engineer", 60000.0,
                LocalDate.now(), "FULL_TIME", 3, List.of("Java"), "600001", "12 Anna Salai, Chennai");
        existing.setEmployeeId("emp-1");

        EmployeeRequest request = buildRequest();
        request.setDesignation("Senior Engineer");

        when(employeeRepository.findById("emp-1")).thenReturn(Optional.of(existing));
        when(employeeRepository.existsByEmailIgnoreCaseAndEmployeeIdNot("priya@example.com", "emp-1")).thenReturn(false);
        when(employeeRepository.existsByMobileNumberAndEmployeeIdNot("9876543210", "emp-1")).thenReturn(false);
        when(employeeRepository.save(existing)).thenReturn(existing);

        EmployeeResponse updated = employeeService.updateEmployee("emp-1", request);
        assertThat(updated.designation()).isEqualTo("Senior Engineer");
    }

    @Test
    void filterAndDeleteDelegateToRepository() {
        Employee existing = new Employee("Priya", "Sharma", "priya@example.com", "9876543210",
                LocalDate.of(1996, 5, 10), "FEMALE", "IT", "Software Engineer", 60000.0,
                LocalDate.now(), "FULL_TIME", 3, List.of("Java"), "600001", "12 Anna Salai, Chennai");
        existing.setEmployeeId("emp-1");

        when(employeeRepository.findByDepartmentIgnoreCase("IT")).thenReturn(List.of(existing));
        when(employeeRepository.findByEmploymentTypeIgnoreCase("FULL_TIME")).thenReturn(List.of(existing));
        when(employeeRepository.findById("emp-1")).thenReturn(Optional.of(existing));
        when(employeeRepository.findById("missing")).thenReturn(Optional.empty());

        assertThat(employeeService.getByDepartment("it")).hasSize(1);
        assertThat(employeeService.getByType("full_time")).hasSize(1);

        employeeService.deleteEmployee("emp-1");
        verify(employeeRepository).delete(existing);

        assertThatThrownBy(() -> employeeService.getEmployeeById("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

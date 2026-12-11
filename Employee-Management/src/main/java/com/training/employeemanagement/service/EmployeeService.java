package com.training.employeemanagement.service;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmployeeException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.model.Employee;
import com.training.employeemanagement.repository.EmployeeRepository;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    private static final Set<String> DEPARTMENTS = Set.of("IT", "HR", "FINANCE", "MARKETING", "SALES", "OPERATIONS");
    private static final Set<String> GENDERS = Set.of("MALE", "FEMALE", "OTHER");
    private static final Set<String> TYPES = Set.of("FULL_TIME", "PART_TIME", "CONTRACT");

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    public EmployeeResponse createEmployee(EmployeeRequest r) {
        validateBusinessRules(r);
        checkDuplicates(r, null);

        Employee e = new Employee(
                r.getFirstName().trim(),
                r.getLastName().trim(),
                normalize(r.getEmail()),
                r.getMobileNumber(),
                r.getDateOfBirth(),
                upper(r.getGender()),
                upper(r.getDepartment()),
                r.getDesignation().trim(),
                r.getSalary(),
                r.getJoiningDate(),
                upper(r.getEmploymentType()),
                r.getExperience(),
                List.copyOf(r.getSkills()),
                r.getPinCode(),
                r.getAddress().trim()
        );

        return toResponse(employeeRepository.save(e));
    }

    public List<EmployeeResponse> getAllEmployees() {
        return employeeRepository.findAll().stream().map(this::toResponse).toList();
    }

    public EmployeeResponse getEmployeeById(String id) {
        return toResponse(findEmployee(id));
    }

    public EmployeeResponse updateEmployee(String id, EmployeeRequest r) {
        Employee e = findEmployee(id);
        validateBusinessRules(r);
        checkDuplicates(r, id);

        e.setFirstName(r.getFirstName().trim());
        e.setLastName(r.getLastName().trim());
        e.setEmail(normalize(r.getEmail()));
        e.setMobileNumber(r.getMobileNumber());
        e.setDateOfBirth(r.getDateOfBirth());
        e.setGender(upper(r.getGender()));
        e.setDepartment(upper(r.getDepartment()));
        e.setDesignation(r.getDesignation().trim());
        e.setSalary(r.getSalary());
        e.setJoiningDate(r.getJoiningDate());
        e.setEmploymentType(upper(r.getEmploymentType()));
        e.setExperience(r.getExperience());
        e.setSkills(List.copyOf(r.getSkills()));
        e.setPinCode(r.getPinCode());
        e.setAddress(r.getAddress().trim());

        return toResponse(employeeRepository.save(e));
    }

    public void deleteEmployee(String id) {
        Employee e = findEmployee(id);
        employeeRepository.delete(e);
    }

    public List<EmployeeResponse> getByDepartment(String department) {
        String d = upper(department);
        if (!DEPARTMENTS.contains(d)) {
            throw new IllegalArgumentException("Invalid department. Allowed: " + DEPARTMENTS);
        }
        return employeeRepository.findByDepartmentIgnoreCase(d).stream().map(this::toResponse).toList();
    }

    public List<EmployeeResponse> getByType(String type) {
        String t = upper(type);
        if (!TYPES.contains(t)) {
            throw new IllegalArgumentException("Employment type must be FULL_TIME, PART_TIME or CONTRACT");
        }
        return employeeRepository.findByEmploymentTypeIgnoreCase(t).stream().map(this::toResponse).toList();
    }

    private Employee findEmployee(String id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with ID: " + id));
    }

    private void validateBusinessRules(EmployeeRequest r) {
        if (!GENDERS.contains(upper(r.getGender()))) {
            throw new IllegalArgumentException("Gender must be MALE, FEMALE or OTHER");
        }
        if (!DEPARTMENTS.contains(upper(r.getDepartment()))) {
            throw new IllegalArgumentException("Invalid department. Allowed: " + DEPARTMENTS);
        }
        if (!TYPES.contains(upper(r.getEmploymentType()))) {
            throw new IllegalArgumentException("Employment type must be FULL_TIME, PART_TIME or CONTRACT");
        }
        int age = Period.between(r.getDateOfBirth(), LocalDate.now()).getYears();
        if (age < 18) {
            throw new IllegalArgumentException("Employee must be at least 18 years old");
        }
    }

    private void checkDuplicates(EmployeeRequest r, String currentId) {
        String email = normalize(r.getEmail());
        boolean emailExists = currentId == null
                ? employeeRepository.existsByEmailIgnoreCase(email)
                : employeeRepository.existsByEmailIgnoreCaseAndEmployeeIdNot(email, currentId);
        if (emailExists) {
            throw new DuplicateEmployeeException("Email is already registered");
        }

        boolean mobileExists = currentId == null
                ? employeeRepository.existsByMobileNumber(r.getMobileNumber())
                : employeeRepository.existsByMobileNumberAndEmployeeIdNot(r.getMobileNumber(), currentId);
        if (mobileExists) {
            throw new DuplicateEmployeeException("Mobile number is already registered");
        }
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String upper(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private EmployeeResponse toResponse(Employee e) {
        return new EmployeeResponse(
                e.getEmployeeId(), e.getFirstName(), e.getLastName(), e.getEmail(),
                e.getMobileNumber(), e.getDateOfBirth(), e.getGender(), e.getDepartment(), e.getDesignation(),
                e.getSalary(), e.getJoiningDate(), e.getEmploymentType(), e.getExperience(), e.getSkills(),
                e.getPinCode(), e.getAddress()
        );
    }
}

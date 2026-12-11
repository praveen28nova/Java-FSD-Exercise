package com.training.employeemanagement.repository;

import com.training.employeemanagement.model.Employee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface EmployeeRepository extends MongoRepository<Employee, String> {
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndEmployeeIdNot(String email, String employeeId);
    boolean existsByMobileNumber(String mobileNumber);
    boolean existsByMobileNumberAndEmployeeIdNot(String mobileNumber, String employeeId);
    List<Employee> findByDepartmentIgnoreCase(String department);
    List<Employee> findByEmploymentTypeIgnoreCase(String employmentType);
}

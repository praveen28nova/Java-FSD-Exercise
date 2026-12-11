package com.example.approvalflow.service;

import com.example.approvalflow.repository.RequestRepository;
import org.springframework.stereotype.Service;

import java.time.Year;
import java.util.Locale;
import java.util.UUID;

@Service
public class RequestNumberService {
    private final RequestRepository requestRepository;

    public RequestNumberService(RequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    public String next() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String suffix = UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 6).toUpperCase(Locale.ROOT);
            String number = "REQ-" + Year.now().getValue() + "-" + suffix;
            if (!requestRepository.existsByRequestNo(number)) {
                return number;
            }
        }
        throw new IllegalStateException("Could not generate a unique request number");
    }
}

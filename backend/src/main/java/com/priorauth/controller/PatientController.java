package com.priorauth.controller;

import com.priorauth.dto.PatientDto;
import com.priorauth.repository.PatientRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/patients")
public class PatientController {

    private final PatientRepository patientRepository;

    public PatientController(PatientRepository patientRepository) {
        this.patientRepository = patientRepository;
    }

    @GetMapping
    public List<PatientDto> listPatients() {
        return patientRepository.findAllByOrderByFullNameAsc().stream()
                .map(p -> new PatientDto(p.getId(), p.getMrn(), p.getFullName(), p.getDob(), p.getInsurerName(), p.getMemberId()))
                .toList();
    }
}

package com.priorauth.dto;

import java.time.LocalDate;

public record PatientDto(
        Long id,
        String mrn,
        String fullName,
        LocalDate dob,
        String insurerName,
        String memberId
) {}

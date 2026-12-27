package com.priorauth.repository;

import com.priorauth.domain.Patient;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientRepository extends JpaRepository<Patient, Long> {
    List<Patient> findAllByOrderByFullNameAsc();
}

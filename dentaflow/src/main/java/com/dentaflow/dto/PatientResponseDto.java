package com.dentaflow.dto;

import com.dentaflow.domain.patient.Patient;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.UUID;

@Data
@Builder
public class PatientResponseDto {

    private UUID id;
    private String firstName;
    private String lastName;
    private LocalDate dateOfBirth;
    private String gender;
    private String phone;
    private String email;
    private String address;
    private String nationality;
    private String occupation;
    private String emergencyContact;
    private Patient.ContactPreference contactPreference;

    // Calculated / Enriched Fields
    private Integer age;
    private String insuranceStatus; // VALID, EXPIRING_SOON, EXPIRED, NONE
    private LocalDateTime nextAppointmentDate;
    private String referralSource;
    private String mrn;
    private java.math.BigDecimal creditBalance;

    public static PatientResponseDto fromEntity(Patient patient, LocalDate insuranceExpiry, LocalDateTime nextAppt) {
        Integer age = patient.getDateOfBirth() != null 
            ? Period.between(patient.getDateOfBirth(), LocalDate.now()).getYears() 
            : null;

        String insStatus = "NONE";
        if (insuranceExpiry != null) {
            if (insuranceExpiry.isBefore(LocalDate.now())) {
                insStatus = "EXPIRED";
            } else if (insuranceExpiry.isBefore(LocalDate.now().plusDays(30))) {
                insStatus = "EXPIRING_SOON";
            } else {
                insStatus = "VALID";
            }
        }

        return PatientResponseDto.builder()
                .id(patient.getId())
                .firstName(patient.getFirstName())
                .lastName(patient.getLastName())
                .dateOfBirth(patient.getDateOfBirth())
                .gender(patient.getGender())
                .phone(patient.getPhone())
                .email(patient.getEmail())
                .address(patient.getAddress())
                .nationality(patient.getNationality())
                .occupation(patient.getOccupation())
                .emergencyContact(patient.getEmergencyContact())
                .contactPreference(patient.getContactPreference())
                .age(age)
                .insuranceStatus(insStatus)
                .nextAppointmentDate(nextAppt)
                .referralSource(patient.getReferralSource())
                .mrn(patient.getMrn())
                .creditBalance(patient.getCreditBalance())
                .build();
    }
}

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

    /** Short summary of allergies / medical conditions, null when none recorded. */
    private String medicalAlert;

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
                .medicalAlert(buildMedicalAlert(patient))
                .build();
    }

    static String buildMedicalAlert(Patient patient) {
        try {
            var mh = patient.getMedicalHistory();
            if (mh == null || mh.isDeleted()) return null;
            java.util.List<String> parts = new java.util.ArrayList<>();
            if (mh.getAllergies() != null && !mh.getAllergies().isBlank()) {
                parts.add("Allergy: " + mh.getAllergies().trim());
            }
            if (mh.getConditionFlags() != null && !mh.getConditionFlags().isBlank()) {
                for (String f : mh.getConditionFlags().split(",")) {
                    if (!f.isBlank()) parts.add(prettify(f.trim()));
                }
            }
            if (mh.getUnderlyingConditions() != null && !mh.getUnderlyingConditions().isBlank()) {
                parts.add(mh.getUnderlyingConditions().trim());
            }
            return parts.isEmpty() ? null : String.join(" • ", parts);
        } catch (RuntimeException e) {
            return null; // never break patient loading because of medical history
        }
    }

    private static String prettify(String code) {
        String s = code.replace('_', ' ').toLowerCase();
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}

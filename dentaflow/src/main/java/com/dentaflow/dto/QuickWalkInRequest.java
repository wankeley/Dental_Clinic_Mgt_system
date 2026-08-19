package com.dentaflow.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class QuickWalkInRequest {

    @NotBlank(message = "First name is required")
    private String firstName;

    @NotBlank(message = "Last name is required")
    private String lastName;

    private LocalDate dateOfBirth;

    private String gender;

    @NotBlank(message = "Phone number is required")
    private String phone;

    private String email;

    private String address;

    private String nationality;

    private String occupation;

    private String emergencyContact;

    private String referralSource;

    @NotNull(message = "Dentist ID is required")
    private UUID dentistId;

    private boolean xRayOnly;

    @JsonProperty("isEmergency")
    private boolean isEmergency;

    private String emergencyReason;

    @NotBlank(message = "Reason for visit is required")
    private String reasonForVisit;

    private String notes;
}


package com.dentaflow.domain.patient;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "patients")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Patient extends BaseEntity {

    @NotBlank
    @Column(nullable = false, length = 100)
    private String firstName;

    @NotBlank
    @Column(nullable = false, length = 100)
    private String lastName;

    private LocalDate dateOfBirth;
    
    @Column(length = 20)
    private String gender;

    @NotBlank
    @Column(nullable = false, length = 20)
    private String phone;

    @Email
    @Column(length = 150)
    private String email;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(length = 100)
    private String nationality;

    @Column(length = 100)
    private String occupation;

    @Column(length = 200)
    private String emergencyContact;

    // Contact Preferences (kept for backward compatibility)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    @Builder.Default
    private ContactPreference contactPreference = ContactPreference.PHONE;

    @OneToOne(mappedBy = "patient", cascade = CascadeType.ALL, orphanRemoval = true)
    private MedicalHistory medicalHistory;

    @OneToOne(mappedBy = "patient", cascade = CascadeType.ALL, orphanRemoval = true)
    private Insurance insurance;

    @Column(length = 100)
    private String referralSource;

    @Column(unique = true, length = 20)
    private String mrn;

    @Column(precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal creditBalance = BigDecimal.ZERO;

    @OneToMany(mappedBy = "patient", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<EmergencyContact> emergencyContacts = new ArrayList<>();

    /** When the clinic last sent this patient a recall (check-up) reminder. */
    @Column(name = "last_recall_reminder_at")
    private java.time.LocalDateTime lastRecallReminderAt;

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public enum ContactPreference {
        SMS, EMAIL, PHONE
    }
}

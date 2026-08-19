package com.dentaflow.domain.patient;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "insurances")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Insurance extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false, unique = true)
    private Patient patient;

    @NotBlank
    @Column(nullable = false, length = 150)
    private String providerName;

    @NotBlank
    @Column(nullable = false, length = 100)
    private String policyNumber;

    @Column(length = 100)
    private String groupNumber;

    private LocalDate expirationDate;
}

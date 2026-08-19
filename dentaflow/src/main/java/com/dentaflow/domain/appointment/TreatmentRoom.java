package com.dentaflow.domain.appointment;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "treatment_rooms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TreatmentRoom extends BaseEntity {

    @Column(unique = true, nullable = false, length = 50)
    private String name;

    @Column
    @Builder.Default
    private Boolean isActive = true;
}

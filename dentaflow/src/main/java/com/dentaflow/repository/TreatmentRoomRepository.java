package com.dentaflow.repository;

import com.dentaflow.domain.appointment.TreatmentRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TreatmentRoomRepository extends JpaRepository<TreatmentRoom, UUID> {

    List<TreatmentRoom> findByIsActiveTrue();
    
    boolean existsByNameAndIdNot(String name, UUID id);
}

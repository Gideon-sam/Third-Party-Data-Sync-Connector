package com.growfin.datasync.repository;

import com.growfin.datasync.entity.FieldMapping;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FieldMappingRepository extends JpaRepository<FieldMapping, Long> {

    // get all field map detiails by connection id
    List<FieldMapping> findByConnectionIdOrderById(Long connectionId);

    // Runs the DELETE at once. A normal JPA delete would run after the new inserts
    // and break the unique rule
    @Modifying
    @Query("delete from FieldMapping m where m.connectionId = :connectionId")
    void deleteByConnectionId(Long connectionId);
}

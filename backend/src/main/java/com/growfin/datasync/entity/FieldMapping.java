package com.growfin.datasync.entity;

import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One rule: which partner field goes into which of our fields. */
@Entity
@Table(name = "field_mapping")
public class FieldMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long connectionId;

    /** A path in the partner's JSON, such as "email" or "address.city". */
    private String externalField;

    // Our column is VARCHAR. Without JdbcTypeCode, Hibernate expects a MySQL ENUM
    // column
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private LocalField localField;

    // forces Hibernate to store the enum's text
    // name directly in a standard database VARCHAR
    // column
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Transform transform;

    /** Needed by JPA. */
    protected FieldMapping() {
    }

    public FieldMapping(Long connectionId, String externalField, LocalField localField, Transform transform) {
        this.connectionId = connectionId;
        this.externalField = externalField;
        this.localField = localField;
        this.transform = transform;
    }

    public Long getId() {
        return id;
    }

    public Long getConnectionId() {
        return connectionId;
    }

    public String getExternalField() {
        return externalField;
    }

    public LocalField getLocalField() {
        return localField;
    }

    public Transform getTransform() {
        return transform;
    }
}

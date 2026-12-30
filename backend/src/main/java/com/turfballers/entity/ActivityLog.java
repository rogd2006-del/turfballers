package com.turfballers.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "activity_logs")
public class ActivityLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String actor;
    public String action;
    @Column(name = "entity_type") public String entityType;
    @Column(name = "entity_id") public Long entityId;
    public String details;
    @Column(name = "created_at") public LocalDateTime createdAt = LocalDateTime.now();
}

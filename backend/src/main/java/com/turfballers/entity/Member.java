package com.turfballers.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "members")
public class Member extends Base {
    @Column(name = "full_name") public String fullName;
    public String phone;
    public String email;
    @Enumerated(EnumType.STRING) @Column(name = "membership_plan") public Enums.MembershipPlan membershipPlan = Enums.MembershipPlan.BASIC;
    @Enumerated(EnumType.STRING) public Enums.MemberStatus status = Enums.MemberStatus.ACTIVE;
    public String notes;
    @Column(name = "registered_on") public LocalDate registeredOn;
}

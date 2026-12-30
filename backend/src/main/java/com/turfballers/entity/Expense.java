package com.turfballers.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "expenses")
public class Expense extends Base {
    public String description;
    public BigDecimal amount;
    @Column(name = "expense_date") public LocalDate expenseDate;
    @Enumerated(EnumType.STRING) public Enums.ExpenseCategory category;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method") public Enums.PaymentMethod paymentMethod;
    public String notes;
    public boolean voided;
    @Column(name = "void_reason") public String voidReason;
}

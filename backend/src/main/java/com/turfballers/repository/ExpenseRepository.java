package com.turfballers.repository;

import com.turfballers.entity.Enums.ExpenseCategory;
import com.turfballers.entity.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {
    @Query("""
        select e from Expense e
        where (:search = '' or lower(e.description) like concat('%', :search, '%'))
          and (:category is null or e.category = :category)
          and e.expenseDate >= :from and e.expenseDate <= :to
          and (:includeVoided = true or e.voided = false)
        """)
    Page<Expense> search(@Param("search") String search, @Param("category") ExpenseCategory category,
                         @Param("from") LocalDate from, @Param("to") LocalDate to,
                         @Param("includeVoided") boolean includeVoided, Pageable pageable);

    List<Expense> findByVoidedFalseAndExpenseDateBetweenOrderByExpenseDateAsc(LocalDate from, LocalDate to);

    @Query("select coalesce(sum(e.amount), 0) from Expense e where e.voided = false")
    BigDecimal total();
}

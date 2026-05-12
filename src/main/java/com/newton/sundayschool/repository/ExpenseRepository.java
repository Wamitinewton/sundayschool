package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    @Query("SELECT e FROM Expense e WHERE " +
           "(:category IS NULL OR e.category = :category) AND " +
           "(:from IS NULL OR e.expenseDate >= :from) AND " +
           "(:to IS NULL OR e.expenseDate <= :to)")
    Page<Expense> findFiltered(
            @Param("category") Expense.Category category,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            Pageable pageable);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e")
    BigDecimal sumAllExpenses();

    @Query(value = """
            SELECT DATE_TRUNC('month', expense_date) AS month,
                   SUM(amount)                       AS total
            FROM expenses
            WHERE (:year IS NULL OR EXTRACT(YEAR FROM expense_date) = :year)
            GROUP BY DATE_TRUNC('month', expense_date)
            ORDER BY month DESC
            """, nativeQuery = true)
    List<Object[]> monthlyExpenses(@Param("year") Integer year);
}

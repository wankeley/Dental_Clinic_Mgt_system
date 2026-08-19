package com.dentaflow.repository;

import com.dentaflow.domain.billing.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    List<Expense> findByExpenseDateBetweenOrderByExpenseDateDesc(LocalDate from, LocalDate to);

    List<Expense> findByCategoryOrderByExpenseDateDesc(Expense.ExpenseCategory category);

    List<Expense> findByExpenseDateBetweenAndCategoryOrderByExpenseDateDesc(LocalDate from, LocalDate to, Expense.ExpenseCategory category);

    @Query("SELECT e.category, SUM(e.amount) FROM Expense e WHERE e.expenseDate BETWEEN :from AND :to GROUP BY e.category ORDER BY SUM(e.amount) DESC")
    List<Object[]> getExpenseSummaryByCategory(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("SELECT FUNCTION('DATE_FORMAT', e.expenseDate, '%Y-%m') as month, SUM(e.amount) FROM Expense e WHERE e.expenseDate BETWEEN :from AND :to GROUP BY FUNCTION('DATE_FORMAT', e.expenseDate, '%Y-%m') ORDER BY month")
    List<Object[]> getMonthlyExpenseSummary(@Param("from") LocalDate from, @Param("to") LocalDate to);
}

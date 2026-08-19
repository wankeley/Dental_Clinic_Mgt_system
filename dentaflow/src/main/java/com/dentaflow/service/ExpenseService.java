package com.dentaflow.service;

import com.dentaflow.domain.billing.Expense;
import com.dentaflow.dto.ExpenseDto;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.ExpenseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExpenseService {

    private final ExpenseRepository expenseRepository;

    @Transactional
    public ExpenseDto createExpense(ExpenseDto request) {
        Expense expense = Expense.builder()
                .description(request.getDescription())
                .amount(request.getAmount())
                .expenseDate(request.getExpenseDate())
                .category(request.getCategory() != null ? Expense.ExpenseCategory.valueOf(request.getCategory()) : Expense.ExpenseCategory.OTHER)
                .vendor(request.getVendor())
                .invoiceNumber(request.getInvoiceNumber())
                .receiptUrl(request.getReceiptUrl())
                .isRecurring(request.getIsRecurring() != null ? request.getIsRecurring() : false)
                .recurringFrequency(request.getRecurringFrequency())
                .build();

        expense = expenseRepository.save(expense);
        return ExpenseDto.fromEntity(expense);
    }

    @Transactional
    public ExpenseDto updateExpense(UUID id, ExpenseDto request) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expense", "id", id));

        expense.setDescription(request.getDescription());
        expense.setAmount(request.getAmount());
        expense.setExpenseDate(request.getExpenseDate());
        if (request.getCategory() != null) {
            expense.setCategory(Expense.ExpenseCategory.valueOf(request.getCategory()));
        }
        expense.setVendor(request.getVendor());
        expense.setInvoiceNumber(request.getInvoiceNumber());
        expense.setReceiptUrl(request.getReceiptUrl());
        expense.setIsRecurring(request.getIsRecurring());
        expense.setRecurringFrequency(request.getRecurringFrequency());

        expense = expenseRepository.save(expense);
        return ExpenseDto.fromEntity(expense);
    }

    @Transactional
    public void deleteExpense(UUID id) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expense", "id", id));
        expenseRepository.delete(expense);
    }

    @Transactional(readOnly = true)
    public List<ExpenseDto> getExpenses(LocalDate from, LocalDate to, String category) {
        List<Expense> expenses;
        if (from != null && to != null && category != null) {
            expenses = expenseRepository.findByExpenseDateBetweenAndCategoryOrderByExpenseDateDesc(from, to, Expense.ExpenseCategory.valueOf(category));
        } else if (from != null && to != null) {
            expenses = expenseRepository.findByExpenseDateBetweenOrderByExpenseDateDesc(from, to);
        } else if (category != null) {
            expenses = expenseRepository.findByCategoryOrderByExpenseDateDesc(Expense.ExpenseCategory.valueOf(category));
        } else {
            expenses = expenseRepository.findAll().stream()
                    .sorted((a, b) -> b.getExpenseDate().compareTo(a.getExpenseDate()))
                    .collect(Collectors.toList());
        }
        return expenses.stream().map(ExpenseDto::fromEntity).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Object[]> getExpenseSummaryByCategory(LocalDate from, LocalDate to) {
        if (from == null) from = LocalDate.now().minusMonths(1);
        if (to == null) to = LocalDate.now();
        return expenseRepository.getExpenseSummaryByCategory(from, to);
    }

    @Transactional(readOnly = true)
    public List<Object[]> getMonthlyExpenseSummary(LocalDate from, LocalDate to) {
        if (from == null) from = LocalDate.now().minusMonths(6);
        if (to == null) to = LocalDate.now();
        return expenseRepository.getMonthlyExpenseSummary(from, to);
    }
}

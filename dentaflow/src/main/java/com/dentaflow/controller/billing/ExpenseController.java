package com.dentaflow.controller.billing;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.ExpenseDto;
import com.dentaflow.service.ExpenseService;
import com.dentaflow.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService expenseService;
    private final InventoryService inventoryService;

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<List<ExpenseDto>> getExpenses(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String category) {
        return ApiResponse.success(expenseService.getExpenses(from, to, category));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<ExpenseDto> createExpense(@RequestBody ExpenseDto request) {
        return ApiResponse.created("Expense created", expenseService.createExpense(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<ExpenseDto> updateExpense(@PathVariable UUID id, @RequestBody ExpenseDto request) {
        return ApiResponse.success("Expense updated", expenseService.updateExpense(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<Void> deleteExpense(@PathVariable UUID id) {
        expenseService.deleteExpense(id);
        return ApiResponse.success("Expense deleted", null);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<List<Object[]>> getExpenseSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        // Use inventory consumption costs instead of manual expenses
        return ApiResponse.success(inventoryService.getMonthlyConsumptionCosts(from, to));
    }

    @GetMapping("/monthly")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<List<Object[]>> getMonthlySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        // Use inventory consumption costs instead of manual expenses
        return ApiResponse.success(inventoryService.getMonthlyConsumptionCosts(from, to));
    }
}

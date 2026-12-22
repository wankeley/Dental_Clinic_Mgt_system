package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.clinical.TreatmentPlan;
import com.dentaflow.domain.clinical.TreatmentPlanItem;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.dto.CreateInvoiceRequest;
import com.dentaflow.dto.InvoiceDto;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.PatientRepository;
import com.dentaflow.repository.TreatmentPlanRepository;
import com.dentaflow.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Phased treatment plans / cost estimates with acceptance tracking and
 * one-click conversion of planned work into an invoice.
 */
@Service
@RequiredArgsConstructor
public class TreatmentPlanService {

    private final TreatmentPlanRepository planRepository;
    private final PatientRepository patientRepository;
    private final InvoiceService invoiceService;
    private final AuditLogService auditLogService;

    // ── DTOs ────────────────────────────────────────────────────────────────

    public record ItemRequest(UUID id, String toothNumber, String procedureName, Integer phase,
                              Integer quantity, BigDecimal unitPrice, String notes) {
    }

    public record PlanRequest(String title, String notes, List<ItemRequest> items) {
    }

    public record InvoiceFromPlanRequest(List<UUID> itemIds, BigDecimal discountAmount) {
    }

    public record ItemDto(UUID id, String toothNumber, String procedureName, int phase, int quantity,
                          BigDecimal unitPrice, BigDecimal lineTotal, String status, boolean invoiced,
                          String invoiceNumber, String notes, LocalDateTime completedAt) {
        static ItemDto from(TreatmentPlanItem i) {
            return new ItemDto(i.getId(), i.getToothNumber(), i.getProcedureName(), i.getPhase(), i.getQuantity(),
                    i.getUnitPrice(), i.getLineTotal(), i.getStatus().name(), i.isInvoiced(), i.getInvoiceNumber(),
                    i.getNotes(), i.getCompletedAt());
        }
    }

    public record PlanDto(UUID id, UUID patientId, String patientName, String title, String status, String notes,
                          String createdByName, LocalDateTime createdAt, LocalDateTime presentedAt,
                          LocalDateTime acceptedAt, LocalDateTime completedAt, BigDecimal estimatedTotal,
                          BigDecimal completedTotal, BigDecimal invoicedTotal, int itemCount, int completedCount,
                          List<ItemDto> items) {
        static PlanDto from(TreatmentPlan p) {
            List<TreatmentPlanItem> active = p.getItems().stream()
                    .filter(i -> i.getStatus() != TreatmentPlanItem.Status.CANCELLED).toList();
            BigDecimal completed = active.stream().filter(i -> i.getStatus() == TreatmentPlanItem.Status.COMPLETED)
                    .map(TreatmentPlanItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal invoiced = active.stream().filter(TreatmentPlanItem::isInvoiced)
                    .map(TreatmentPlanItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            int completedCount = (int) active.stream()
                    .filter(i -> i.getStatus() == TreatmentPlanItem.Status.COMPLETED).count();
            return new PlanDto(p.getId(), p.getPatient().getId(), p.getPatient().getFullName(), p.getTitle(),
                    p.getStatus().name(), p.getNotes(), p.getCreatedByName(), p.getCreatedAt(), p.getPresentedAt(),
                    p.getAcceptedAt(), p.getCompletedAt(), p.getEstimatedTotal(), completed, invoiced,
                    active.size(), completedCount, p.getItems().stream().map(ItemDto::from).toList());
        }
    }

    // ── Queries ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PlanDto> getPlansForPatient(UUID patientId) {
        fetchPatient(patientId);
        return planRepository.findByPatientIdAndDeletedAtIsNullOrderByCreatedAtDesc(patientId)
                .stream().map(PlanDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PlanDto getPlan(UUID planId) {
        return PlanDto.from(fetchPlan(planId));
    }

    // ── Commands ────────────────────────────────────────────────────────────

    @Transactional
    public PlanDto createPlan(UUID patientId, PlanRequest request) {
        Patient patient = fetchPatient(patientId);
        validate(request);
        TreatmentPlan plan = TreatmentPlan.builder()
                .patient(patient)
                .title(request.title().trim())
                .notes(request.notes())
                .createdByName(CurrentUser.displayName())
                .build();
        applyItems(plan, request.items());
        plan = planRepository.save(plan);
        auditLogService.log("TREATMENT_PLAN_CREATE", "TreatmentPlan", plan.getId().toString(),
                "Created treatment plan '" + plan.getTitle() + "' for patient " + patientId);
        return PlanDto.from(plan);
    }

    @Transactional
    public PlanDto updatePlan(UUID planId, PlanRequest request) {
        TreatmentPlan plan = fetchPlan(planId);
        if (plan.getStatus() == TreatmentPlan.Status.COMPLETED) {
            throw new BadRequestException("Completed treatment plans cannot be edited.");
        }
        validate(request);
        plan.setTitle(request.title().trim());
        plan.setNotes(request.notes());
        applyItems(plan, request.items());
        refreshStatus(plan);
        plan = planRepository.save(plan);
        auditLogService.log("TREATMENT_PLAN_UPDATE", "TreatmentPlan", plan.getId().toString(), "Updated treatment plan");
        return PlanDto.from(plan);
    }

    @Transactional
    public PlanDto updateStatus(UUID planId, String statusValue) {
        TreatmentPlan plan = fetchPlan(planId);
        TreatmentPlan.Status status;
        try {
            status = TreatmentPlan.Status.valueOf(String.valueOf(statusValue).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid plan status: " + statusValue);
        }
        LocalDateTime now = LocalDateTime.now();
        switch (status) {
            case PRESENTED -> plan.setPresentedAt(now);
            case ACCEPTED -> {
                if (plan.getPresentedAt() == null) plan.setPresentedAt(now);
                plan.setAcceptedAt(now);
            }
            case COMPLETED -> plan.setCompletedAt(now);
            default -> { }
        }
        plan.setStatus(status);
        plan = planRepository.save(plan);
        auditLogService.log("TREATMENT_PLAN_STATUS", "TreatmentPlan", plan.getId().toString(), "Status changed to " + status);
        return PlanDto.from(plan);
    }

    @Transactional
    public PlanDto updateItemStatus(UUID planId, UUID itemId, String statusValue) {
        TreatmentPlan plan = fetchPlan(planId);
        TreatmentPlanItem item = plan.getItems().stream().filter(i -> i.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Treatment plan item", "id", itemId));
        TreatmentPlanItem.Status status;
        try {
            status = TreatmentPlanItem.Status.valueOf(String.valueOf(statusValue).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid item status: " + statusValue);
        }
        if (status == TreatmentPlanItem.Status.CANCELLED && item.isInvoiced()) {
            throw new BadRequestException("This procedure has already been invoiced and cannot be cancelled.");
        }
        item.setStatus(status);
        item.setCompletedAt(status == TreatmentPlanItem.Status.COMPLETED ? LocalDateTime.now() : null);
        refreshStatus(plan);
        plan = planRepository.save(plan);
        return PlanDto.from(plan);
    }

    @Transactional
    public InvoiceDto createInvoiceFromPlan(UUID planId, InvoiceFromPlanRequest request) {
        TreatmentPlan plan = fetchPlan(planId);
        Set<UUID> selected = request != null && request.itemIds() != null && !request.itemIds().isEmpty()
                ? new HashSet<>(request.itemIds()) : null;

        List<TreatmentPlanItem> billable = plan.getItems().stream()
                .filter(i -> i.getStatus() != TreatmentPlanItem.Status.CANCELLED && !i.isInvoiced())
                .filter(i -> selected == null || selected.contains(i.getId()))
                .toList();
        if (billable.isEmpty()) {
            throw new BadRequestException("There are no un-invoiced procedures to bill on this plan.");
        }

        List<CreateInvoiceRequest.LineItemRequest> lines = billable.stream()
                .map(i -> CreateInvoiceRequest.LineItemRequest.builder()
                        .description(i.getProcedureName()
                                + (i.getToothNumber() != null && !i.getToothNumber().isBlank()
                                ? " (Tooth " + i.getToothNumber() + ")" : ""))
                        .quantity(Math.max(i.getQuantity(), 1))
                        .unitPrice(i.getUnitPrice() != null ? i.getUnitPrice() : BigDecimal.ZERO)
                        .build())
                .collect(Collectors.toList());

        CreateInvoiceRequest invoiceRequest = CreateInvoiceRequest.builder()
                .patientId(plan.getPatient().getId())
                .items(lines)
                .discountAmount(request != null ? request.discountAmount() : null)
                .billingNotes("Generated from treatment plan: " + plan.getTitle())
                .build();

        InvoiceDto invoice = invoiceService.createInvoice(invoiceRequest);
        String invoiceNumber = invoice != null ? invoice.getInvoiceNumber() : null;
        billable.forEach(i -> {
            i.setInvoiced(true);
            i.setInvoiceNumber(invoiceNumber);
        });
        planRepository.save(plan);
        auditLogService.log("TREATMENT_PLAN_INVOICE", "TreatmentPlan", plan.getId().toString(),
                "Invoiced " + billable.size() + " procedure(s) as " + invoiceNumber);
        return invoice;
    }

    @Transactional
    public void deletePlan(UUID planId) {
        TreatmentPlan plan = fetchPlan(planId);
        plan.softDelete();
        planRepository.save(plan);
        auditLogService.log("TREATMENT_PLAN_DELETE", "TreatmentPlan", plan.getId().toString(), "Deleted treatment plan");
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private void validate(PlanRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new BadRequestException("A plan title is required.");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new BadRequestException("Add at least one procedure to the plan.");
        }
        for (ItemRequest i : request.items()) {
            if (i.procedureName() == null || i.procedureName().isBlank()) {
                throw new BadRequestException("Every procedure needs a name.");
            }
            if (i.unitPrice() != null && i.unitPrice().signum() < 0) {
                throw new BadRequestException("Prices cannot be negative.");
            }
        }
    }

    /** Merge incoming items: update existing by id, add new, remove missing (invoiced items are always kept). */
    private void applyItems(TreatmentPlan plan, List<ItemRequest> requests) {
        Map<UUID, TreatmentPlanItem> existing = plan.getItems().stream()
                .filter(i -> i.getId() != null)
                .collect(Collectors.toMap(TreatmentPlanItem::getId, i -> i));
        Set<UUID> keep = new HashSet<>();
        int order = 0;
        for (ItemRequest r : requests) {
            TreatmentPlanItem item = r.id() != null ? existing.get(r.id()) : null;
            if (item == null) {
                item = TreatmentPlanItem.builder().plan(plan).build();
                plan.getItems().add(item);
            } else {
                keep.add(item.getId());
            }
            if (!item.isInvoiced()) {
                item.setProcedureName(r.procedureName().trim());
                item.setToothNumber(r.toothNumber() == null || r.toothNumber().isBlank() ? null : r.toothNumber().trim());
                item.setQuantity(r.quantity() != null && r.quantity() > 0 ? r.quantity() : 1);
                item.setUnitPrice(r.unitPrice() != null ? r.unitPrice() : BigDecimal.ZERO);
            }
            item.setPhase(r.phase() != null && r.phase() > 0 ? r.phase() : 1);
            item.setNotes(r.notes());
            item.setSortOrder(order++);
        }
        plan.getItems().removeIf(i -> i.getId() != null && !keep.contains(i.getId()) && !i.isInvoiced()
                && existing.containsKey(i.getId()));
    }

    /** Automatically move plans to IN_PROGRESS / COMPLETED based on item progress. */
    private void refreshStatus(TreatmentPlan plan) {
        List<TreatmentPlanItem> active = plan.getItems().stream()
                .filter(i -> i.getStatus() != TreatmentPlanItem.Status.CANCELLED).toList();
        if (active.isEmpty()) return;
        long done = active.stream().filter(i -> i.getStatus() == TreatmentPlanItem.Status.COMPLETED).count();
        if (done == active.size()) {
            plan.setStatus(TreatmentPlan.Status.COMPLETED);
            if (plan.getCompletedAt() == null) plan.setCompletedAt(LocalDateTime.now());
        } else if (done > 0) {
            plan.setStatus(TreatmentPlan.Status.IN_PROGRESS);
            plan.setCompletedAt(null);
            if (plan.getAcceptedAt() == null) plan.setAcceptedAt(LocalDateTime.now());
        } else if (plan.getStatus() == TreatmentPlan.Status.COMPLETED || plan.getStatus() == TreatmentPlan.Status.IN_PROGRESS) {
            plan.setStatus(TreatmentPlan.Status.ACCEPTED);
            plan.setCompletedAt(null);
        }
    }

    private TreatmentPlan fetchPlan(UUID planId) {
        return planRepository.findById(planId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Treatment plan", "id", planId));
    }

    private Patient fetchPatient(UUID patientId) {
        return patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));
    }
}

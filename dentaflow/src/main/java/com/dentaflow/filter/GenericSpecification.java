package com.dentaflow.filter;

import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Generic JPA Specification builder for dynamic filtering across all entities.
 * Usage: Specification.where(GenericSpecification.equals("status", "ACTIVE"))
 *                     .and(GenericSpecification.between("createdAt", from, to))
 */
public class GenericSpecification {

    private GenericSpecification() {}

    /**
     * Field equals a value.
     */
    public static <T> Specification<T> equals(String field, Object value) {
        return (root, query, cb) -> {
            if (value == null) return cb.conjunction();
            return cb.equal(root.get(field), value);
        };
    }

    /**
     * Field contains a value (case-insensitive LIKE).
     */
    public static <T> Specification<T> contains(String field, String value) {
        return (root, query, cb) -> {
            if (value == null || value.isBlank()) return cb.conjunction();
            return cb.like(cb.lower(root.get(field)), "%" + value.toLowerCase() + "%");
        };
    }

    /**
     * Date/DateTime field between two values (inclusive).
     */
    public static <T> Specification<T> between(String field, LocalDateTime from, LocalDateTime to) {
        return (root, query, cb) -> {
            if (from == null && to == null) return cb.conjunction();
            if (from != null && to != null) return cb.between(root.get(field), from, to);
            if (from != null) return cb.greaterThanOrEqualTo(root.get(field), from);
            return cb.lessThanOrEqualTo(root.get(field), to);
        };
    }

    /**
     * Date field between two dates (inclusive).
     */
    public static <T> Specification<T> dateBetween(String field, LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            if (from == null && to == null) return cb.conjunction();
            if (from != null && to != null) return cb.between(root.get(field), from, to);
            if (from != null) return cb.greaterThanOrEqualTo(root.get(field), from);
            return cb.lessThanOrEqualTo(root.get(field), to);
        };
    }

    /**
     * Exclude soft-deleted records (deletedAt IS NULL).
     */
    public static <T> Specification<T> notDeleted() {
        return (root, query, cb) -> cb.isNull(root.get("deletedAt"));
    }

    /**
     * Field is in a list of values.
     */
    public static <T> Specification<T> in(String field, java.util.Collection<?> values) {
        return (root, query, cb) -> {
            if (values == null || values.isEmpty()) return cb.conjunction();
            return root.get(field).in(values);
        };
    }

    /**
     * Nested field equals (e.g. "dentist.id" = value).
     */
    public static <T> Specification<T> nestedEquals(String relation, String field, Object value) {
        return (root, query, cb) -> {
            if (value == null) return cb.conjunction();
            return cb.equal(root.join(relation, JoinType.LEFT).get(field), value);
        };
    }
}

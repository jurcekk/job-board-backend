package com.jobboard.reference;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * A job category, e.g. "Software Development". The list is fixed: Flyway fills it (V2) and the app only reads it.
 * @Immutable tells Hibernate the same: it never writes UPDATEs for these rows and skips checking them for changes.
 */
@Entity
@Immutable
@Table(name = "categories")
public class Category {

    @Id
    private Long id;

    private String name;

    protected Category() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}

package com.jobboard.reference;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** A company's industry, e.g. "Financial Services". A fixed list, like {@link Category}. */
@Entity
@Immutable
@Table(name = "industries")
public class Industry {

    @Id
    private Long id;

    private String name;

    protected Industry() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}

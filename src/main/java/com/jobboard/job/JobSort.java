package com.jobboard.job;

import org.springframework.data.domain.Sort;

/**
 * The orders a search can use. A fixed list instead of "sort by any field": clients can't sort by a
 * field that has no index, or that we'd rather not expose. The id comes last as a tie-breaker: without
 * a unique last key, rows with equal values can swap places between pages and appear twice.
 */
public enum JobSort {
    NEWEST(Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"))),
    SALARY(Sort.by(Sort.Order.desc("salaryMaxPerYear"), Sort.Order.desc("publishedAt"), Sort.Order.desc("id")));

    private final Sort sort;

    JobSort(Sort sort) {
        this.sort = sort;
    }

    Sort sort() {
        return sort;
    }
}

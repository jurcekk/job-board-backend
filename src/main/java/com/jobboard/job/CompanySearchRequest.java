package com.jobboard.job;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * The query parameters of GET /companies, e.g. {@code ?q=north&page=0}.
 *
 * @param q    part of the company's name; leave out for all
 * @param page 0 = the first page
 * @param size results per page, 20 if not given
 */
public record CompanySearchRequest(@Size(max = 100) String q, @Min(0) Integer page, @Min(1) @Max(50) Integer size) {

    static final int DEFAULT_SIZE = 20;
}

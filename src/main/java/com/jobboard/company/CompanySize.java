package com.jobboard.company;

/**
 * Number of employees. Enum names can't start with a digit, hence the "S_" prefix; the label is
 * what a person would read.
 */
public enum CompanySize {
    S_1_10("1-10"),
    S_11_50("11-50"),
    S_51_200("51-200"),
    S_201_500("201-500"),
    S_501_1000("501-1000"),
    S_1000_PLUS("1000+");

    private final String label;

    CompanySize(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}

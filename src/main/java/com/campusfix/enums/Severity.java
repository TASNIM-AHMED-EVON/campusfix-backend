package com.campusfix.enums;

public enum Severity {
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    CRITICAL(4);

    private final int weight;

    Severity(int weight) {
        this.weight = weight;
    }

    /** Normalized weight used by the priority calculation (1-4). */
    public int getWeight() {
        return weight;
    }
}

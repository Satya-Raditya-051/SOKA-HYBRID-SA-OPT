package com.example;

public enum DjayaAlgorithmChoice {
    BASELINE("Baseline (Round Robin broker)"),
    DISCRETE_JAYA("Discrete JAYA (DJAYA)"),
    DJAYA_OPT2("Discrete JAYA + 2-opt (DJAYA + OPT-2)");

    private final String label;

    DjayaAlgorithmChoice(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}

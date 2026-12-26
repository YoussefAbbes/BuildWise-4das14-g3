package com.dynamika.buildwise.workforce.dto;

import java.util.List;

public record SafetyInspectionResponse(
        String summary,
        List<PersonFinding> people,
        List<HazardFinding> hazards,
        List<String> uncertainties,
        String model,
        boolean manualReviewRequired,
        String safetyNotice) {

    public enum PpeStatus {
        PRESENT, MISSING, UNCERTAIN
    }

    public enum Severity {
        LOW, MEDIUM, HIGH
    }

    public record PersonFinding(PpeStatus helmet, PpeStatus vest, String evidence) {}

    public record HazardFinding(String label, Severity severity, String evidence) {}
}

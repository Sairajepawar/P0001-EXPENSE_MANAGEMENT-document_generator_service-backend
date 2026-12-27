package com.sairaj.document.generator.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Payload published by the document orchestrator to the report queue.
 * The expense snapshot is embedded so the generator does not need to call
 * any other service (and therefore needs no user credentials).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportGenerationJob {
    private UUID jobId;
    private UUID userId;
    private String fileType;
    private List<ExpenseDetails> expenses;
}

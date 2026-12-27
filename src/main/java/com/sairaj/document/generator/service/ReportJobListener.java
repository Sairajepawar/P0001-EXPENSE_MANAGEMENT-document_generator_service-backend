package com.sairaj.document.generator.service;

import com.sairaj.document.generator.config.SqsQueueResolver;
import com.sairaj.document.generator.dto.ReportGenerationJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

/**
 * Long-polls the report generation queue and renders each job.
 * On success the bytes are delivered to the orchestrator and the message is
 * deleted. Transient callback failures leave the message on the queue so SQS
 * can redeliver it; deterministic generation failures are reported once.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "aws.sqs.enabled", havingValue = "true", matchIfMissing = true)
public class ReportJobListener {

    private final SqsClient sqsClient;
    private final SqsQueueResolver queueResolver;
    private final ReportGenerationService reportGenerationService;
    private final OrchestratorClient orchestratorClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${aws.sqs.max-messages:1}")
    private int maxMessages;

    @Value("${aws.sqs.wait-time-seconds:10}")
    private int waitTimeSeconds;

    @Value("${aws.sqs.visibility-timeout-seconds:120}")
    private int visibilityTimeoutSeconds;

    public ReportJobListener(SqsClient sqsClient,
                             SqsQueueResolver queueResolver,
                             ReportGenerationService reportGenerationService,
                             OrchestratorClient orchestratorClient) {
        this.sqsClient = sqsClient;
        this.queueResolver = queueResolver;
        this.reportGenerationService = reportGenerationService;
        this.orchestratorClient = orchestratorClient;
    }

    @Scheduled(fixedDelayString = "${aws.sqs.poll-delay-ms:1000}")
    public void poll() {
        String queueUrl;
        try {
            queueUrl = queueResolver.resolve();
        } catch (Exception e) {
            log.error("Unable to resolve SQS queue: {}", e.getMessage());
            return;
        }

        List<Message> messages;
        try {
            ReceiveMessageRequest request = ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(maxMessages)
                    .waitTimeSeconds(waitTimeSeconds)
                    .visibilityTimeout(visibilityTimeoutSeconds)
                    .build();
            messages = sqsClient.receiveMessage(request).messages();
        } catch (Exception e) {
            log.error("Failed to poll SQS queue: {}", e.getMessage());
            return;
        }

        for (Message message : messages) {
            process(queueUrl, message);
        }
    }

    private void process(String queueUrl, Message message) {
        ReportGenerationJob job;
        try {
            job = objectMapper.readValue(message.body(), ReportGenerationJob.class);
        } catch (Exception e) {
            log.error("Discarding malformed report job message {}", message.messageId(), e);
            deleteMessage(queueUrl, message);
            return;
        }

        UUID jobId = job.getJobId();
        byte[] report;
        try {
            report = reportGenerationService.generate(job);
        } catch (Exception e) {
            log.error("Report generation failed for job {}", jobId, e);
            boolean failureReported = reportFailure(jobId, e);
            if (failureReported) {
                deleteMessage(queueUrl, message);
            }
            return;
        }

        try {
            orchestratorClient.deliver(jobId, job.getFileType(), report);
            deleteMessage(queueUrl, message);
            log.info("Completed report job {} ({} bytes, {})", jobId, report.length, job.getFileType());
        } catch (Exception e) {
            // Leave the message on the queue; SQS will redeliver after the visibility timeout.
            log.error("Failed to deliver report for job {}; message will be retried", jobId, e);
        }
    }

    private boolean reportFailure(UUID jobId, Exception cause) {
        try {
            orchestratorClient.fail(jobId, cause.getMessage());
            return true;
        } catch (Exception callbackError) {
            log.error("Failed to report generation failure for job {}; message will be retried", jobId, callbackError);
            return false;
        }
    }

    private void deleteMessage(String queueUrl, Message message) {
        try {
            sqsClient.deleteMessage(builder -> builder
                    .queueUrl(queueUrl)
                    .receiptHandle(message.receiptHandle()));
        } catch (Exception e) {
            log.error("Failed to delete SQS message {}", message.messageId(), e);
        }
    }
}

package org.example.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.dto.ProbeResultEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class SqsProbeResultConsumer {

    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;
    private final IncidentEvaluationService evaluationService;

    @Value("${aws.sqs.probe-results-queue-url}")
    private String queueUrl;

    @Scheduled(fixedDelay = 500)
    public void pollMessages() {
        ReceiveMessageRequest receiveRequest = ReceiveMessageRequest.builder()
                .queueUrl(queueUrl)
                .maxNumberOfMessages(10)
                .waitTimeSeconds(20) // Long Polling: queue හිස් නම් තත්පර 20ක් බලන් ඉන්නවා
                .build();

        List<Message> messages = sqsClient.receiveMessage(receiveRequest).messages();
        if (messages.isEmpty()) {
            return;
        }

        log.debug("Received {} message(s) from SQS", messages.size());

        for (Message message : messages) {
            processSingleMessage(message);
        }
    }

    private void processSingleMessage(Message message) {
        try {
            ProbeResultEvent event = objectMapper.readValue(message.body(), ProbeResultEvent.class);

            evaluationService.processEvent(event);

            // සාර්ථකව DB save සහ evaluation ඉවර වුණාට පස්සේ විතරක් SQS එකෙන් delete කරනවා
            sqsClient.deleteMessage(DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(message.receiptHandle())
                    .build());

        } catch (Exception ex) {
            // Delete කරන්නේ නැතුව අතහරිනවා -> Visibility Timeout (30s) වලින් පස්සේ retry වෙලා 3 පාරක් fail වුණොත් DLQ යනවා
            log.error("Failed to process SQS messageId={}. Will retry via SQS visibility timeout.", message.messageId(), ex);
        }
    }
}

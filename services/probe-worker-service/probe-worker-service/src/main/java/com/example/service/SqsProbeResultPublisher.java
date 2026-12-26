package com.example.service;

import com.example.dto.ProbeResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SqsProbeResultPublisher implements ProbeResultPublisher{

    private final SqsClient sqsClient;
    private final ObjectMapper objectMapper;

    @Value("${aws.sqs.probe-results-queue-url}")
    private String queueUrl;

    @Override
    public void publish(ProbeResult result) {
        try {
            String payloadJson = objectMapper.writeValueAsString(result);

            SendMessageRequest request = SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(payloadJson)
                    .messageAttributes(Map.of(
                            "eventId", stringAttr(result.eventId().toString()),
                            "monitorId", stringAttr(result.monitorId().toString()),
                            "success", stringAttr(String.valueOf(result.success()))
                    ))
                    .build();

            SendMessageResponse response = sqsClient.sendMessage(request);
            log.debug("Published ProbeResult to SQS | sqsMessageId={} | eventId={}", response.messageId(), result.eventId());

        } catch (Exception ex) {
            log.error("Failed to publish ProbeResult to SQS | eventId={} | monitorId={}", result.eventId(), result.monitorId(), ex);
        }
    }

    private MessageAttributeValue stringAttr(String value) {
        return MessageAttributeValue.builder()
                .dataType("String")
                .stringValue(value)
                .build();
    }
}

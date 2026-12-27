package com.priorauth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.priorauth.dto.CaseAnalysisCompletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CaseAnalysisKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(CaseAnalysisKafkaConsumer.class);

    private final ObjectMapper objectMapper;
    private final CaseService caseService;

    public CaseAnalysisKafkaConsumer(ObjectMapper objectMapper, CaseService caseService) {
        this.objectMapper = objectMapper;
        this.caseService = caseService;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.analysis-completed:case.analysis.completed}",
            groupId = "${spring.kafka.consumer.group-id:prior-auth-backend}"
    )
    public void onAnalysisCompleted(String payload) {
        try {
            CaseAnalysisCompletedEvent event = objectMapper.readValue(payload, CaseAnalysisCompletedEvent.class);
            caseService.applyAsyncAnalysisResult(event);
        } catch (Exception ex) {
            log.error("Failed to process case.analysis.completed message: {}", ex.getMessage(), ex);
        }
    }
}

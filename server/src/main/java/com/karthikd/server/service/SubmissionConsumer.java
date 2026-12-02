package com.karthikd.server.service;

import com.karthikd.server.entity.SubmissionStatus;
import com.karthikd.server.repository.SubmissionRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@ConditionalOnProperty(name = "judge.queue", havingValue = "kafka")
public class SubmissionConsumer {

    @Autowired
    private SubmissionProcessor processor;

    @Autowired
    private SubmissionRepository submissionRepository;

    @KafkaListener(
            topics = "${judge.kafka.topic:submissions}",
            groupId = "judge-workers",
            concurrency = "${judge.kafka.workers:3}")
    public void onMessage(ConsumerRecord<String, String> record) {
        Long id = Long.valueOf(record.value().trim());
        log.info("[{}] partition={} offset={} submission={}",
                Thread.currentThread().getName(), record.partition(), record.offset(), id);
        processor.process(id);
    }

    @KafkaListener(topics = "${judge.kafka.topic:submissions}.DLT", groupId = "judge-dlt")
    public void onDeadLetter(ConsumerRecord<String, String> record) {
        try {
            Long id = Long.valueOf(record.value().trim());
            submissionRepository.findById(id).ifPresent(sub -> {
                if (sub.getStatus() == SubmissionStatus.QUEUED || sub.getStatus() == SubmissionStatus.RUNNING) {
                    sub.setStatus(SubmissionStatus.FAILED);
                    sub.setVerdict("❌ Server error");
                    sub.setFinishedAt(LocalDateTime.now());
                    submissionRepository.save(sub);
                }
            });
            log.warn("Dead-lettered submission {} marked FAILED", id);
        } catch (Exception e) {
            log.error("Bad dead-letter record: {}", record.value());
        }
    }
}

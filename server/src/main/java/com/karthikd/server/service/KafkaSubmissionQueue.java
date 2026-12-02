package com.karthikd.server.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "judge.queue", havingValue = "kafka")
public class KafkaSubmissionQueue implements SubmissionQueue {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Value("${judge.kafka.topic:submissions}")
    private String topic;

    @Value("${judge.kafka.partitions:3}")
    private int partitions;

    @Override
    public void enqueue(Long submissionId) {
        String value = String.valueOf(submissionId);
        int partition = (int) (submissionId % partitions);
        try {
            kafkaTemplate.send(topic, partition, value, value).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while queueing", e);
        } catch (Exception e) {
            throw new IllegalStateException("Queue unavailable", e);
        }
    }
}
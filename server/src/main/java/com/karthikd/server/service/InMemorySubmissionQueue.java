package com.karthikd.server.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;


@Component
@ConditionalOnProperty(name = "judge.queue", havingValue = "memory", matchIfMissing = true)
public class InMemorySubmissionQueue implements SubmissionQueue {

    private final ThreadPoolTaskExecutor executor;
    private final SubmissionProcessor processor;

    public InMemorySubmissionQueue(@Qualifier("judgeExecutor") ThreadPoolTaskExecutor executor,
                                   SubmissionProcessor processor) {
        this.executor = executor;
        this.processor = processor;
    }

    @Override
    public void enqueue(Long submissionId) {
        executor.execute(() -> processor.process(submissionId));
    }
}
package com.karthikd.server.service;

import com.karthikd.server.entity.Submission;
import com.karthikd.server.entity.SubmissionStatus;
import com.karthikd.server.repository.SubmissionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
public class SubmissionRecoveryService {

    @Autowired
    private SubmissionRepository submissionRepository;

    @Autowired
    private SubmissionQueue submissionQueue;

    @Value("${judge.recovery.running-timeout-seconds:180}")
    private long runningTimeoutSec;

    @Value("${judge.recovery.queued-timeout-seconds:120}")
    private long queuedTimeoutSec;

    @Value("${judge.recovery.max-attempts:3}")
    private int maxAttempts;

    @Scheduled(
            fixedDelayString = "${judge.recovery.interval-ms:60000}",
            initialDelayString = "${judge.recovery.initial-delay-ms:30000}")
    public void recover() {
        recoverStaleRunning();
        recoverOldQueued();
    }

    private void recoverStaleRunning() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(runningTimeoutSec);
        for (Submission s : submissionRepository
                .findTop50ByStatusAndStartedAtBefore(SubmissionStatus.RUNNING, cutoff)) {
            int attempts = s.getAttempts() == null ? 0 : s.getAttempts();
            if (attempts >= maxAttempts) {
                int updated = submissionRepository.failStale(s.getId(), SubmissionStatus.RUNNING,
                        SubmissionStatus.FAILED, "❌ Server error", cutoff, LocalDateTime.now());
                if (updated == 1) log.warn("Submission {} failed after {} attempts", s.getId(), attempts);
            } else if (submissionRepository.requeueStale(
                    s.getId(), SubmissionStatus.RUNNING, SubmissionStatus.QUEUED, cutoff) == 1) {
                log.warn("Requeued stale submission {} (attempt {})", s.getId(), attempts);
                enqueueSafely(s.getId());
            }
        }
    }

    private void recoverOldQueued() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(queuedTimeoutSec);
        for (Submission s : submissionRepository
                .findTop50ByStatusAndCreatedAtBefore(SubmissionStatus.QUEUED, cutoff)) {
            log.warn("Re-enqueueing old queued submission {}", s.getId());
            enqueueSafely(s.getId());
        }
    }

    private void enqueueSafely(Long id) {
        try {
            submissionQueue.enqueue(id);
        } catch (Exception e) {
            log.error("Could not enqueue submission {}", id, e);
        }
    }
}
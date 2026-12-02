package com.karthikd.server.repository;

import com.karthikd.server.entity.Submission;
import com.karthikd.server.entity.SubmissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    @Transactional
    @Modifying
    @Query("update Submission s set s.status = :running, s.startedAt = :now, " +
            "s.attempts = coalesce(s.attempts, 0) + 1 " +
            "where s.id = :id and s.status = :queued")
    int claim(@Param("id") Long id,
              @Param("queued") SubmissionStatus queued,
              @Param("running") SubmissionStatus running,
              @Param("now") LocalDateTime now);

    List<Submission> findTop50ByStatusAndStartedAtBefore(SubmissionStatus status, LocalDateTime cutoff);

    List<Submission> findTop50ByStatusAndCreatedAtBefore(SubmissionStatus status, LocalDateTime cutoff);

    @Transactional
    @Modifying
    @Query("update Submission s set s.status = :queued, s.startedAt = null " +
            "where s.id = :id and s.status = :running and s.startedAt < :cutoff")
    int requeueStale(@Param("id") Long id,
                     @Param("running") SubmissionStatus running,
                     @Param("queued") SubmissionStatus queued,
                     @Param("cutoff") LocalDateTime cutoff);

    @Transactional
    @Modifying
    @Query("update Submission s set s.status = :failed, s.verdict = :verdict, s.finishedAt = :now " +
            "where s.id = :id and s.status = :running and s.startedAt < :cutoff")
    int failStale(@Param("id") Long id,
                  @Param("running") SubmissionStatus running,
                  @Param("failed") SubmissionStatus failed,
                  @Param("verdict") String verdict,
                  @Param("cutoff") LocalDateTime cutoff,
                  @Param("now") LocalDateTime now);
}
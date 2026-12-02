package com.karthikd.server.service;

import com.karthikd.server.entity.Submission;
import com.karthikd.server.entity.SubmissionStatus;
import com.karthikd.server.repository.SubmissionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.Set;

@Service
public class SubmissionService {

    private static final Set<String> LANGUAGES = Set.of("cpp", "java", "python");

    @Autowired
    private SubmissionRepository submissionRepository;

    @Autowired
    private ProblemCacheService problemCacheService;

    @Autowired
    private SubmissionQueue submissionQueue;

    public Submission submit(String email, String slug, String language, String code) {
        if (email == null || slug == null || language == null || code == null || code.isBlank()) {
            throw new IllegalArgumentException("Missing fields");
        }
        if (!LANGUAGES.contains(language)) {
            throw new IllegalArgumentException("Unsupported language");
        }
        if (code.length() > 100_000) {
            throw new IllegalArgumentException("Code too large");
        }
        if (problemCacheService.getPublic(slug) == null) {
            throw new NoSuchElementException("Problem not found");
        }

        Submission sub = new Submission();
        sub.setUserEmail(email);
        sub.setProblemSlug(slug);
        sub.setLanguage(language);
        sub.setCode(code);
        sub.setStatus(SubmissionStatus.QUEUED);
        sub.setCreatedAt(LocalDateTime.now());
        sub = submissionRepository.save(sub);

        try {
            submissionQueue.enqueue(sub.getId());
        } catch (RuntimeException e) {
            sub.setStatus(SubmissionStatus.FAILED);
            sub.setVerdict("❌ Server busy, try again");
            sub.setFinishedAt(LocalDateTime.now());
            sub = submissionRepository.save(sub);
        }
        return sub;
    }
}
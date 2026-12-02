package com.karthikd.server.service;

import com.karthikd.server.dto.JudgeCase;
import com.karthikd.server.entity.Problem;
import com.karthikd.server.entity.Submission;
import com.karthikd.server.entity.SubmissionStatus;
import com.karthikd.server.entity.User;
import com.karthikd.server.entity.UserProblem;
import com.karthikd.server.repository.ProblemRepository;
import com.karthikd.server.repository.SubmissionRepository;
import com.karthikd.server.repository.UserProblemRepository;
import com.karthikd.server.repository.UserRepository;
import com.karthikd.server.util.CppExecutor;
import com.karthikd.server.util.FileUtil;
import com.karthikd.server.util.JavaExecutor;
import com.karthikd.server.util.PythonExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.File;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.karthikd.server.util.CodeWrapper.wrap;

@Slf4j
@Service
public class SubmissionProcessor {

    @Autowired
    private SubmissionRepository submissionRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProblemRepository userProblemRepository;

    @Autowired
    private CodeExecutionService executionService;

    @Autowired
    private ProblemCacheService problemCacheService;

    @Autowired
    private TransactionTemplate tx;

    public void process(Long submissionId) {
        int claimed = submissionRepository.claim(
                submissionId, SubmissionStatus.QUEUED, SubmissionStatus.RUNNING, LocalDateTime.now());
        if (claimed == 0) {
            log.warn("Submission {} already claimed or missing, skipping", submissionId);
            return;
        }

        Submission sub = submissionRepository.findById(submissionId).orElseThrow();
        String identifier = "sub_" + submissionId + "_" + UUID.randomUUID();

        try {
            judge(sub, identifier);
            sub.setStatus(SubmissionStatus.COMPLETED);
        } catch (Exception e) {
            log.error("Submission {} failed", submissionId, e);
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("Compilation Error")) {
                sub.setVerdict("❌ Compilation Error");
                sub.setOutput(msg);
                sub.setStatus(SubmissionStatus.COMPLETED);
            } else {
                sub.setVerdict("❌ Server error");
                sub.setOutput(msg);
                sub.setStatus(SubmissionStatus.FAILED);
            }
        } finally {
            FileUtil.cleanupDirectory(identifier);
        }

        sub.setFinishedAt(LocalDateTime.now());
        submissionRepository.save(sub);
    }

    private void judge(Submission sub, String identifier) throws Exception {
        String language = sub.getLanguage();
        String slug = sub.getProblemSlug();

        List<JudgeCase> cases = problemCacheService.getJudgeCases(slug);
        if (cases == null) throw new IllegalStateException("Problem not found");

        int total = cases.size();
        sub.setTotal(total);
        sub.setPassed(0);

        String finalCode = switch (language) {
            case "python" -> wrap(sub.getCode(), "python", slug);
            case "cpp"    -> wrap(sub.getCode(), "cpp", slug);
            case "java"   -> wrap(sub.getCode(), "java", slug);
            default       -> sub.getCode();
        };

        List<String> inputs = cases.stream()
                .map(c -> c.input().endsWith("\n") ? c.input() : c.input() + "\n")
                .collect(Collectors.toList());

        List<String> results = switch (language) {
            case "cpp" -> {
                Object compiled = executionService.compile("cpp", finalCode, identifier);
                yield CppExecutor.runAllTestCases((File) compiled, inputs, identifier);
            }
            case "java" -> {
                Object compiled = executionService.compile("java", finalCode, identifier);
                yield JavaExecutor.runAllTestCases((File) compiled, inputs, identifier);
            }
            case "python" -> PythonExecutor.runAllTestCases(finalCode, inputs, identifier);
            default -> throw new IllegalArgumentException("Unsupported language");
        };

        int passed = 0;
        long maxTime = 0;
        long maxMem = 0;

        for (int i = 0; i < total; i++) {
            String raw = results.get(i);
            String output = extractBetween(raw, "OUTPUT_START", "OUTPUT_END").trim();
            long timeUsed = parseLong(extractAfter(raw, "TIME:"), "ms");
            long memoryUsed = parseLong(extractAfter(raw, "MEMORY:"), "KB");

            if (timeUsed < 0 || timeUsed > 3000) {
                finish(sub, "❌ Time Limit Exceeded at test case " + (i + 1), passed, 3000, maxMem);
                return;
            }
            if (memoryUsed > 262144) {
                finish(sub, "❌ Memory Limit Exceeded at test case " + (i + 1), passed, maxTime, maxMem);
                return;
            }

            maxTime = Math.max(maxTime, timeUsed);
            maxMem = Math.max(maxMem, memoryUsed);

            List<String> outTokens = Arrays.stream(output.split("\\s+"))
                    .filter(s -> !s.isEmpty()).toList();
            List<String> expTokens = Arrays.stream(cases.get(i).expected().trim().split("\\s+"))
                    .filter(s -> !s.isEmpty()).toList();

            if (!outTokens.equals(expTokens)) {
                finish(sub, "❌ Wrong Answer at test case " + (i + 1), passed, maxTime, maxMem);
                return;
            }
            passed++;
        }

        finish(sub, "✅ Accepted", passed, maxTime, maxMem);
        saveAccepted(sub.getUserEmail(), slug);
    }

    private void finish(Submission sub, String verdict, int passed, long timeMs, long memKb) {
        sub.setVerdict(verdict);
        sub.setPassed(passed);
        sub.setTimeMs(timeMs);
        sub.setMemoryKb(memKb);
    }

    private void saveAccepted(String email, String slug) {
        tx.executeWithoutResult(status -> {
            User user = userRepository.findByEmail(email).orElseThrow();
            Problem problem = problemRepository.findBySlug(slug);
            userProblemRepository.findByUserAndProblem(user, problem)
                    .orElseGet(() -> userProblemRepository.save(new UserProblem(user, problem, true)));
        });
    }

    private String extractBetween(String text, String startMarker, String endMarker) {
        int start = text.indexOf(startMarker);
        int end = text.indexOf(endMarker);
        if (start == -1 || end == -1 || end < start) return "Unknown";
        return text.substring(start + startMarker.length(), end).trim();
    }

    private String extractAfter(String text, String marker) {
        int start = text.indexOf(marker);
        if (start == -1) return "Unknown";
        return text.substring(start + marker.length()).split("\n")[0].trim();
    }

    private long parseLong(String value, String suffix) {
        try {
            return Long.parseLong(value.replace(suffix, "").trim());
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}
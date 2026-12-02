package com.karthikd.server.controller;

import com.karthikd.server.entity.Problem;
import com.karthikd.server.entity.Submission;
import com.karthikd.server.repository.ProblemRepository;
import com.karthikd.server.repository.SubmissionRepository;
import com.karthikd.server.service.CodeExecutionService;
import com.karthikd.server.service.SubmissionService;
import com.karthikd.server.util.FileUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.karthikd.server.repository.UserRepository;
import org.springframework.security.core.Authentication;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

import static com.karthikd.server.util.CodeWrapper.wrap;

@RestController
@RequestMapping("/problems")
@CrossOrigin(origins = "*")
public class CodeExecutionController {

    @Autowired
    private CodeExecutionService executionService;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SubmissionService submissionService;

    @Autowired
    private SubmissionRepository submissionRepository;

    @Autowired
    private UserRepository userRepository;

    // RUN — single test case, unchanged
    @PostMapping("/run")
    public Map<String, String> runCode(@RequestBody Map<String, String> request) {
        String identifier = null;
        try {
            String rawCode = request.get("code");
            String input = request.get("input");
            String language = request.get("language");
            String slug = request.get("slug");

            String finalCode = switch (language) {
                case "python" -> wrap(rawCode, "python", slug);
                case "cpp"    -> wrap(rawCode, "cpp", slug);
                case "java"   -> wrap(rawCode, "java", slug);
                default       -> rawCode;
            };

            identifier = "temp_user_" + slug + "_" + language + "_" + UUID.randomUUID();

            Map<String, String> result = executionService.runCode(language, finalCode, input, identifier);

            if (result == null || !result.containsKey("output")) {
                return Map.of("output", "❌ Execution failed", "verdict", "❌ Error");
            }

            String timeStr = result.getOrDefault("timeUsed", "0");
            long timeUsed = parseLong(timeStr, "ms");
            if (timeUsed < 0 || timeUsed > 3000) {
                return Map.of(
                        "output", "❌ Time Limit Exceeded (timeUsed=" + timeStr + ")",
                        "verdict", "❌ Time Limit Exceeded"
                );
            }

            String memStr = result.getOrDefault("memoryUsed", "0");
            long memoryUsed = parseLong(memStr, "KB");
            if (memoryUsed > 0 && memoryUsed > 262144) {
                return Map.of("output", "❌ Memory Limit Exceeded", "verdict", "❌ Memory Limit Exceeded");
            }

            String output = result.get("output").trim();
            Problem problem = problemRepository.findBySlug(slug);
            String expected = problem.getSampleOutput().trim();
            String verdict = output.equals(expected) ? "✅ Correct" : "❌ Incorrect";

            return Map.of("output", output, "verdict", verdict);

        } catch (Exception e) {
            e.printStackTrace();
            return Map.of("output", "❌ Server error: " + e.getMessage(), "verdict", "❌ Error");
        } finally {
            if (identifier != null) FileUtil.cleanupDirectory(identifier);
        }
    }

    // SUBMIT — saves as QUEUED, returns immediately
    @PostMapping("/submit")
    public ResponseEntity<Map<String, Object>> submitCode(@RequestBody Map<String, String> request,
                                                          Authentication authentication) {
        String email = authentication.getName();
        if (userRepository.findByEmail(email).isEmpty()) {
            return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        }
        try {
            Submission sub = submissionService.submit(
                    email,
                    request.get("slug"),
                    request.get("language"),
                    request.get("code"));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("submissionId", sub.getId());
            body.put("status", sub.getStatus().name());
            return ResponseEntity.accepted().body(body);

        } catch (NoSuchElementException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // SUBMISSION STATUS — only the owner can read it
    @GetMapping("/submissions/{id}")
    public ResponseEntity<Map<String, Object>> getSubmission(@PathVariable Long id,
                                                             Authentication authentication) {
        return submissionRepository.findById(id)
                .filter(sub -> sub.getUserEmail().equals(authentication.getName()))
                .map(sub -> {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("submissionId", sub.getId());
                    body.put("status", sub.getStatus().name());
                    body.put("verdict", sub.getVerdict());
                    body.put("output", sub.getOutput());
                    body.put("passed", sub.getPassed());
                    body.put("total", sub.getTotal());
                    body.put("timeUsed", sub.getTimeMs() == null ? null : sub.getTimeMs() + "ms");
                    body.put("memoryUsed", sub.getMemoryKb() == null ? null : sub.getMemoryKb() + "KB");
                    return ResponseEntity.ok(body);
                })
                .orElseGet(() -> ResponseEntity.status(404).body(Map.of("error", "Submission not found")));
    }

    // AI DEBUG — unchanged
    @PostMapping("/ai/debug")
    public Map<String, String> getAiDebugHelp(@RequestBody Map<String, String> request) {
        try {
            String suggestion = executionService.getAiDebugSuggestion(
                    request.get("code"),
                    request.get("output"),
                    request.get("problemDescription"),
                    request.get("language")
            );
            return Map.of("response", suggestion);
        } catch (Exception e) {
            e.printStackTrace();
            return Map.of("response", "⚠️ AI failed: " + e.getMessage());
        }
    }

    private long parseLong(String value, String suffix) {
        try {
            return Long.parseLong(value.replace(suffix, "").trim());
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}
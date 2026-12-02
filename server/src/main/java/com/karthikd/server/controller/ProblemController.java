package com.karthikd.server.controller;

import com.karthikd.server.dto.AddProblemRequest;
import com.karthikd.server.dto.ProblemPublicDTO;
import com.karthikd.server.entity.Problem;
import com.karthikd.server.repository.ProblemRepository;
import com.karthikd.server.service.ProblemCacheService;
import com.karthikd.server.service.ProblemService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/problems")
@Slf4j
public class ProblemController {

    @Autowired
    private ProblemService problemService;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private ProblemCacheService problemCacheService;

    @PostMapping("/add-full")
    public ResponseEntity<?> addProblemWithTestCases(@RequestBody AddProblemRequest request) {
        return ResponseEntity.ok(problemService.addFullProblem(request));
    }

    @GetMapping("/{slug}/hidden")
    public ResponseEntity<?> getHidden(@PathVariable String slug) {
        Problem problem = problemService.getBySlug(slug);
        if (problem == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(problem.getHiddenTestCases());
    }

    @GetMapping("/all")
    public ResponseEntity<?> getAllProblems(Authentication authentication) {
        return ResponseEntity.ok(problemService.getAllProblemsWithSolvedStatus(authentication.getName()));
    }

    @GetMapping("/admin/all")
    public ResponseEntity<?> getAllProblemsForAdmin() {
        List<Problem> problems = problemRepository.findAll();
        return ResponseEntity.ok(problems);
    }

    @GetMapping("/{slug}")
    public ResponseEntity<?> getProblemBySlug(@PathVariable String slug, Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        Problem problem = null;
        ProblemPublicDTO p;
        if (isAdmin) {
            problem = problemService.getBySlug(slug);
            p = problem == null ? null : ProblemPublicDTO.from(problem);
        } else {
            p = problemCacheService.getPublic(slug);
        }
        if (p == null) return ResponseEntity.notFound().build();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", p.title());
        body.put("slug", p.slug());
        body.put("description", p.description());
        body.put("difficulty", p.difficulty());
        body.put("sampleInput", p.sampleInput());
        body.put("sampleOutput", p.sampleOutput());
        if (isAdmin) body.put("hiddenTestCases", problem.getHiddenTestCases());

        return ResponseEntity.ok(body);
    }

    @PutMapping("/{slug}")
    public ResponseEntity<?> updateProblem(@PathVariable String slug, @RequestBody AddProblemRequest request) {
        System.out.println("🔍 Incoming hiddenTestCases: " + request.getHiddenTestCases());
        return ResponseEntity.ok(problemService.updateProblem(slug, request));
    }

}
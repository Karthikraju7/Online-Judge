package com.karthikd.server.service;

import com.karthikd.server.dto.JudgeCase;
import com.karthikd.server.dto.ProblemPublicDTO;
import com.karthikd.server.entity.Problem;
import com.karthikd.server.repository.ProblemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProblemCacheService {

    @Autowired
    private ProblemRepository problemRepository;

    @Cacheable(cacheNames = "problemPublic", key = "#slug", unless = "#result == null")
    public ProblemPublicDTO getPublic(String slug) {
        Problem p = problemRepository.findBySlug(slug);
        return p == null ? null : ProblemPublicDTO.from(p);
    }

    @Cacheable(cacheNames = "judgeCases", key = "#slug", unless = "#result == null")
    public List<JudgeCase> getJudgeCases(String slug) {
        Problem p = problemRepository.findBySlug(slug);
        if (p == null) return null;
        return p.getHiddenTestCases().stream()
                .map(tc -> new JudgeCase(tc.getInput(), tc.getExpectedOutput()))
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
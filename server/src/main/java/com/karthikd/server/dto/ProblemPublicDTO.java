package com.karthikd.server.dto;

import com.karthikd.server.entity.Problem;

import java.io.Serializable;

public record ProblemPublicDTO(String title, String slug, String description, String difficulty,
                               String sampleInput, String sampleOutput) implements Serializable {

    public static ProblemPublicDTO from(Problem p) {
        return new ProblemPublicDTO(p.getTitle(), p.getSlug(), p.getDescription(),
                p.getDifficulty(), p.getSampleInput(), p.getSampleOutput());
    }
}
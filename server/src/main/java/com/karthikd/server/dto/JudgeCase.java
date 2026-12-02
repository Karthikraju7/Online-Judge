package com.karthikd.server.dto;

import java.io.Serializable;

public record JudgeCase(String input, String expected) implements Serializable {
}
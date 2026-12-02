package com.karthikd.server.service;

public interface SubmissionQueue {
    void enqueue(Long submissionId);
}
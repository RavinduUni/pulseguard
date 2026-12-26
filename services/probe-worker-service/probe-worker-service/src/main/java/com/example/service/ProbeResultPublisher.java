package com.example.service;

import com.example.dto.ProbeResult;

public interface ProbeResultPublisher {
    void publish(ProbeResult result);
}

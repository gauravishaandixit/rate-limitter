package com.gaurav.dixit.distributedratelimitter.ratelimit.controller;

import java.time.Instant;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DemoController {

    private final String applicationName;

    public DemoController(@Value("${spring.application.name}") String applicationName) {
        this.applicationName = applicationName;
    }

    @GetMapping("/limited")
    public Map<String, Object> limited() {
        return Map.of(
                "message", "request allowed",
                "application", applicationName,
                "timestamp", Instant.now());
    }

    @GetMapping("/unlimited")
    public Map<String, Object> unlimited() {
        return Map.of(
                "message", "request allowed without rate limiting",
                "application", applicationName,
                "timestamp", Instant.now());
    }
}

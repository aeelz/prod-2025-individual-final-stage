package com.halcyon.platform.decide.cache;

public record PolicyInfo(int maxConcurrentExperiments, int cooldownSeconds) {}

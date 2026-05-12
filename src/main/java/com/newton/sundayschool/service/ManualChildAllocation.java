package com.newton.sundayschool.service;

import java.math.BigDecimal;
import java.util.UUID;

public record ManualChildAllocation(UUID childId, BigDecimal amount) {}

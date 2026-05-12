package com.newton.sundayschool.service;

import java.math.BigDecimal;
import java.util.List;

public sealed interface AllocationOutcome
        permits AllocationOutcome.Allocated, AllocationOutcome.AllocatedBirthday, AllocationOutcome.Unallocated {

    record Allocated(List<ChildAllocation> childAllocations) implements AllocationOutcome {}

    record AllocatedBirthday(BigDecimal amount) implements AllocationOutcome {}

    record Unallocated(String flagReason) implements AllocationOutcome {}
}

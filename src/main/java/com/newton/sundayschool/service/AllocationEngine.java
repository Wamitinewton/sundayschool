package com.newton.sundayschool.service;

import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AllocationEngine {

    private final ParentRepository parentRepository;
    private final ChildRepository childRepository;
    private final PhoneNormalizer phoneNormalizer;

    public AllocationOutcome decide(String rawPhone, BigDecimal amount, String accountReference) {
        String phone = phoneNormalizer.normalise(rawPhone);
        Optional<Parent> parentOpt = parentRepository.findByPhoneNumber(phone);

        if (parentOpt.isEmpty()) {
            log.info("Unknown phone {} — flagging UNKNOWN_PHONE", phone);
            return new AllocationOutcome.Unallocated(FlagReason.UNKNOWN_PHONE);
        }

        Parent parent = parentOpt.get();
        String ref = accountReference != null ? accountReference.trim().toUpperCase() : "";

        if ("BDAY".equals(ref)) {
            return new AllocationOutcome.AllocatedBirthday(amount);
        }

        if (!ref.isBlank()) {
            List<Child> matches = childRepository.findByParentIdAndNameFuzzy(parent.getId(), ref);
            if (!matches.isEmpty()) {
                Child match = matches.get(0);
                if (match.getParent() != null && match.getParent().getId().equals(parent.getId())) {
                    return new AllocationOutcome.Allocated(
                            List.of(new ChildAllocation(match.getId(), amount)));
                }
                return new AllocationOutcome.Unallocated(FlagReason.CROSS_PARENT_REFERENCE);
            }
            return new AllocationOutcome.Unallocated(FlagReason.AMBIGUOUS_REFERENCE);
        }

        List<Child> children = childRepository.findByParentId(parent.getId());
        if (children.isEmpty()) {
            return new AllocationOutcome.Unallocated(FlagReason.NO_CHILDREN_LINKED);
        }
        if (children.size() == 1) {
            return new AllocationOutcome.Allocated(
                    List.of(new ChildAllocation(children.get(0).getId(), amount)));
        }

        return splitEvenly(children, amount);
    }

    private AllocationOutcome splitEvenly(List<Child> children, BigDecimal amount) {
        try {
            int n = children.size();
            BigDecimal perChild = amount.divide(BigDecimal.valueOf(n), 2, RoundingMode.FLOOR);
            BigDecimal remainder = amount.subtract(perChild.multiply(BigDecimal.valueOf(n)));
            List<ChildAllocation> allocations = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                // Remainder from floor division goes to first child
                BigDecimal share = (i == 0) ? perChild.add(remainder) : perChild;
                allocations.add(new ChildAllocation(children.get(i).getId(), share));
            }
            return new AllocationOutcome.Allocated(allocations);
        } catch (Exception e) {
            log.error("Split calculation error for {} children", children.size(), e);
            return new AllocationOutcome.Unallocated(FlagReason.SPLIT_ERROR);
        }
    }
}

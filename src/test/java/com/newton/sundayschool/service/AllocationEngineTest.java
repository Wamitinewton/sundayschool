package com.newton.sundayschool.service;

import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AllocationEngineTest {

    @Mock private ParentRepository parentRepository;
    @Mock private ChildRepository childRepository;
    @Mock private PhoneNormalizer phoneNormalizer;

    @InjectMocks
    private AllocationEngine engine;

    private static final String RAW_PHONE = "0712345678";
    private static final String NORMALISED = "254712345678";
    private static final BigDecimal AMOUNT = new BigDecimal("1000.00");

    private Parent parent;

    @BeforeEach
    void setUp() {
        parent = Parent.builder()
                .id(UUID.randomUUID())
                .phoneNumber(NORMALISED)
                .name("Jane Doe")
                .build();
        when(phoneNormalizer.normalise(RAW_PHONE)).thenReturn(NORMALISED);
    }

    @Test
    void decide_withUnknownPhone_returnsUnallocated() {
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.empty());

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, null);

        assertThat(result).isInstanceOf(AllocationOutcome.Unallocated.class);
        assertThat(((AllocationOutcome.Unallocated) result).flagReason())
                .isEqualTo(FlagReason.UNKNOWN_PHONE);
    }

    @Test
    void decide_withBdayReference_returnsAllocatedBirthday() {
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, "BDAY");

        assertThat(result).isInstanceOf(AllocationOutcome.AllocatedBirthday.class);
        assertThat(((AllocationOutcome.AllocatedBirthday) result).amount()).isEqualByComparingTo(AMOUNT);
    }

    @Test
    void decide_withBdayReferenceLowercase_returnsAllocatedBirthday() {
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, "bday");

        assertThat(result).isInstanceOf(AllocationOutcome.AllocatedBirthday.class);
    }

    @Test
    void decide_withMatchingChildReference_returnsAllocatedToThatChild() {
        Child child = child(parent);
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentIdAndNameFuzzy(parent.getId(), "ALICE")).thenReturn(List.of(child));

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, "alice");

        assertThat(result).isInstanceOf(AllocationOutcome.Allocated.class);
        AllocationOutcome.Allocated allocated = (AllocationOutcome.Allocated) result;
        assertThat(allocated.childAllocations()).hasSize(1);
        assertThat(allocated.childAllocations().get(0).childId()).isEqualTo(child.getId());
        assertThat(allocated.childAllocations().get(0).amount()).isEqualByComparingTo(AMOUNT);
    }

    @Test
    void decide_withReferenceMatchingChildOfDifferentParent_returnsCrossParentReference() {
        Parent otherParent = Parent.builder().id(UUID.randomUUID()).build();
        Child child = child(otherParent);
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentIdAndNameFuzzy(parent.getId(), "ALICE")).thenReturn(List.of(child));

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, "alice");

        assertThat(result).isInstanceOf(AllocationOutcome.Unallocated.class);
        assertThat(((AllocationOutcome.Unallocated) result).flagReason())
                .isEqualTo(FlagReason.CROSS_PARENT_REFERENCE);
    }

    @Test
    void decide_withNonBlankReferenceNoMatch_returnsAmbiguousReference() {
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentIdAndNameFuzzy(parent.getId(), "UNKNOWN")).thenReturn(List.of());

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, "unknown");

        assertThat(result).isInstanceOf(AllocationOutcome.Unallocated.class);
        assertThat(((AllocationOutcome.Unallocated) result).flagReason())
                .isEqualTo(FlagReason.AMBIGUOUS_REFERENCE);
    }

    @Test
    void decide_withBlankRefAndNoChildren_returnsNoChildrenLinked() {
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentId(parent.getId())).thenReturn(List.of());

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, null);

        assertThat(result).isInstanceOf(AllocationOutcome.Unallocated.class);
        assertThat(((AllocationOutcome.Unallocated) result).flagReason())
                .isEqualTo(FlagReason.NO_CHILDREN_LINKED);
    }

    @Test
    void decide_withBlankRefAndOneChild_returnsFullAmountToChild() {
        Child child = child(parent);
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentId(parent.getId())).thenReturn(List.of(child));

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, "");

        assertThat(result).isInstanceOf(AllocationOutcome.Allocated.class);
        AllocationOutcome.Allocated allocated = (AllocationOutcome.Allocated) result;
        assertThat(allocated.childAllocations()).hasSize(1);
        assertThat(allocated.childAllocations().get(0).amount()).isEqualByComparingTo(AMOUNT);
    }

    @Test
    void decide_withBlankRefAndThreeChildren_splitsSoAmountsSumToTotal() {
        Child c1 = child(parent);
        Child c2 = child(parent);
        Child c3 = child(parent);
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentId(parent.getId())).thenReturn(List.of(c1, c2, c3));

        AllocationOutcome result = engine.decide(RAW_PHONE, AMOUNT, null);

        assertThat(result).isInstanceOf(AllocationOutcome.Allocated.class);
        AllocationOutcome.Allocated allocated = (AllocationOutcome.Allocated) result;
        assertThat(allocated.childAllocations()).hasSize(3);

        BigDecimal total = allocated.childAllocations().stream()
                .map(ChildAllocation::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo(AMOUNT);

        // Floor division: 1000 / 3 = 333.33; first child gets remainder → 334.01, others 333.33
        // With scale 2 floor: perChild=333.33, remainder=0.01 → first=333.34, rest=333.33
        BigDecimal first = allocated.childAllocations().get(0).amount();
        BigDecimal second = allocated.childAllocations().get(1).amount();
        BigDecimal third = allocated.childAllocations().get(2).amount();
        assertThat(first).isGreaterThanOrEqualTo(second);
        assertThat(second).isEqualByComparingTo(third);
    }

    @Test
    void decide_withBlankRefAndTwoEqualChildren_splitEvenly() {
        Child c1 = child(parent);
        Child c2 = child(parent);
        when(parentRepository.findByPhoneNumber(NORMALISED)).thenReturn(Optional.of(parent));
        when(childRepository.findByParentId(parent.getId())).thenReturn(List.of(c1, c2));

        AllocationOutcome result = engine.decide(RAW_PHONE, new BigDecimal("100.00"), null);

        assertThat(result).isInstanceOf(AllocationOutcome.Allocated.class);
        AllocationOutcome.Allocated allocated = (AllocationOutcome.Allocated) result;
        assertThat(allocated.childAllocations()).hasSize(2);
        assertThat(allocated.childAllocations().get(0).amount()).isEqualByComparingTo("50.00");
        assertThat(allocated.childAllocations().get(1).amount()).isEqualByComparingTo("50.00");
    }

    private Child child(Parent owner) {
        return Child.builder()
                .id(UUID.randomUUID())
                .firstName("Alice")
                .lastName("Doe")
                .dateOfBirth(LocalDate.of(2015, 1, 1))
                .parent(owner)
                .build();
    }
}

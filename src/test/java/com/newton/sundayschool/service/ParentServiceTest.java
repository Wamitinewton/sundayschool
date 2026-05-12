package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.ParentResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentServiceTest {

    @Mock private ParentRepository parentRepository;
    @Mock private PhoneNormalizer phoneNormalizer;

    @InjectMocks
    private ParentService parentService;

    @Test
    void getParent_withExistingId_returnsPopulatedResponse() {
        UUID id = UUID.randomUUID();
        Parent parent = parent(id, "Jane Doe", "254712345678");

        when(parentRepository.findById(id)).thenReturn(Optional.of(parent));
        when(parentRepository.sumContributionsByParentId(id)).thenReturn(BigDecimal.valueOf(1200));

        ParentResponse response = parentService.getParent(id);

        assertThat(response.getId()).isEqualTo(id);
        assertThat(response.getName()).isEqualTo("Jane Doe");
        assertThat(response.getTotalContributions()).isEqualByComparingTo("1200");
    }

    @Test
    void getParent_withUnknownId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(parentRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> parentService.getParent(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateParent_withBothFields_updatesNameAndPhone() {
        UUID id = UUID.randomUUID();
        Parent parent = parent(id, "Old Name", "254700000000");

        when(parentRepository.findById(id)).thenReturn(Optional.of(parent));
        when(phoneNormalizer.normalise("0712345678")).thenReturn("254712345678");
        when(parentRepository.save(parent)).thenReturn(parent);
        when(parentRepository.sumContributionsByParentId(id)).thenReturn(BigDecimal.ZERO);

        ParentResponse response = parentService.updateParent(id, "New Name", "0712345678");

        assertThat(response.getName()).isEqualTo("New Name");
        assertThat(parent.getPhoneNumber()).isEqualTo("254712345678");
    }

    @Test
    void updateParent_withNullName_doesNotOverwriteName() {
        UUID id = UUID.randomUUID();
        Parent parent = parent(id, "Original", "254712345678");

        when(parentRepository.findById(id)).thenReturn(Optional.of(parent));
        when(parentRepository.save(parent)).thenReturn(parent);
        when(parentRepository.sumContributionsByParentId(id)).thenReturn(BigDecimal.ZERO);

        parentService.updateParent(id, null, null);

        assertThat(parent.getName()).isEqualTo("Original");
        verify(phoneNormalizer, never()).normalise(any());
    }

    @Test
    void updateParent_withUnknownId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(parentRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> parentService.updateParent(id, "Name", null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findOrCreateByPhone_withExistingPhone_returnsExistingParent() {
        Parent existing = parent(UUID.randomUUID(), "Jane Doe", "254712345678");

        when(phoneNormalizer.normalise("0712345678")).thenReturn("254712345678");
        when(parentRepository.findByPhoneNumber("254712345678")).thenReturn(Optional.of(existing));

        Parent result = parentService.findOrCreateByPhone("0712345678", "Jane Doe");

        assertThat(result).isSameAs(existing);
        verify(parentRepository, never()).save(any());
    }

    @Test
    void findOrCreateByPhone_withNewPhone_createsAndSavesParent() {
        when(phoneNormalizer.normalise("0799999999")).thenReturn("254799999999");
        when(parentRepository.findByPhoneNumber("254799999999")).thenReturn(Optional.empty());
        when(parentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Parent result = parentService.findOrCreateByPhone("0799999999", "New Parent");

        assertThat(result.getPhoneNumber()).isEqualTo("254799999999");
        assertThat(result.getName()).isEqualTo("New Parent");
        verify(parentRepository).save(any(Parent.class));
    }

    @Test
    void listParents_withSearch_delegatesToSearchQuery() {
        when(parentRepository.searchParents(eq("Amara"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        parentService.listParents("Amara", 0, 20);

        verify(parentRepository).searchParents(eq("Amara"), any(Pageable.class));
        verify(parentRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void listParents_withoutSearch_delegatesToFindAll() {
        when(parentRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<ParentResponse> result = parentService.listParents(null, 0, 20);

        assertThat(result.getContent()).isEmpty();
        verify(parentRepository).findAll(any(Pageable.class));
        verify(parentRepository, never()).searchParents(any(), any());
    }

    private Parent parent(UUID id, String name, String phone) {
        return Parent.builder()
                .id(id)
                .name(name)
                .phoneNumber(phone)
                .build();
    }
}

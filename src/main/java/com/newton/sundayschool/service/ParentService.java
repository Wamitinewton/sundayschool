package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.ParentResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ParentService {

    private final ParentRepository parentRepository;
    private final PhoneNormalizer phoneNormalizer;

    @Transactional(readOnly = true)
    public PageResponse<ParentResponse> listParents(String search, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("name").ascending());
        Page<Parent> parents = (search != null && !search.isBlank())
                ? parentRepository.searchParents(search, pageable)
                : parentRepository.findAll(pageable);
        return toPageResponse(parents);
    }

    @Transactional(readOnly = true)
    public ParentResponse getParent(UUID id) {
        Parent parent = parentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
        return toResponse(parent, true);
    }

    @Transactional
    public ParentResponse updateParent(UUID id, String name, String phone) {
        Parent parent = parentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
        if (name != null && !name.isBlank()) parent.setName(name);
        if (phone != null && !phone.isBlank()) parent.setPhoneNumber(phoneNormalizer.normalise(phone));
        return toResponse(parentRepository.save(parent), false);
    }

    @Transactional
    public Parent findOrCreateByPhone(String rawPhone, String name) {
        String normalised = phoneNormalizer.normalise(rawPhone);
        return parentRepository.findByPhoneNumber(normalised).orElseGet(() -> {
            Parent ghost = Parent.builder()
                    .phoneNumber(normalised)
                    .name(name)
                    .build();
            return parentRepository.save(ghost);
        });
    }

    ParentResponse toResponse(Parent parent, boolean includeChildren) {
        var builder = ParentResponse.builder()
                .id(parent.getId())
                .name(parent.getName())
                .phoneNumber(parent.getPhoneNumber())
                .createdAt(parent.getCreatedAt())
                .totalContributions(parentRepository.sumContributionsByParentId(parent.getId()));
        if (includeChildren) {
            builder.children(parent.getChildren().stream()
                    .map(c -> ParentResponse.ChildSummary.builder()
                            .id(c.getId())
                            .firstName(c.getFirstName())
                            .lastName(c.getLastName())
                            .build())
                    .collect(Collectors.toList()));
        }
        return builder.build();
    }

    private PageResponse<ParentResponse> toPageResponse(Page<Parent> page) {
        return PageResponse.<ParentResponse>builder()
                .content(page.getContent().stream()
                        .map(p -> toResponse(p, false))
                        .collect(Collectors.toList()))
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .page(page.getNumber())
                .size(page.getSize())
                .build();
    }
}

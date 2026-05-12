package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.CreateChildRequest;
import com.newton.sundayschool.dto.request.UpdateChildRequest;
import com.newton.sundayschool.dto.response.ChildResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.DateUtil;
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
public class ChildService {

    private final ChildRepository childRepository;
    private final ParentRepository parentRepository;
    private final ParentService parentService;
    private final DateUtil dateUtil;

    @Transactional(readOnly = true)
    public PageResponse<ChildResponse> listChildren(String search, int page, int size, String sort) {
        Sort sortBy = Sort.by(sort != null ? sort : "firstName").ascending();
        Pageable pageable = PageRequest.of(page, size, sortBy);
        Page<Child> children = (search != null && !search.isBlank())
                ? childRepository.searchChildren(search, pageable)
                : childRepository.findAll(pageable);
        return toPageResponse(children);
    }

    @Transactional(readOnly = true)
    public ChildResponse getChild(UUID id) {
        return toResponse(childRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Child not found")));
    }

    @Transactional
    public ChildResponse createChild(CreateChildRequest req) {
        var parent = parentService.findOrCreateByPhone(req.getParentPhone(), req.getParentName());
        if (parent.getName() == null && req.getParentName() != null) {
            parent.setName(req.getParentName());
            parentRepository.save(parent);
        }
        Child child = Child.builder()
                .firstName(req.getFirstName())
                .lastName(req.getLastName())
                .dateOfBirth(req.getDateOfBirth())
                .parent(parent)
                .build();
        return toResponse(childRepository.save(child));
    }

    @Transactional
    public ChildResponse updateChild(UUID id, UpdateChildRequest req) {
        Child child = childRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Child not found"));
        if (req.getFirstName() != null) child.setFirstName(req.getFirstName());
        if (req.getLastName() != null) child.setLastName(req.getLastName());
        if (req.getDateOfBirth() != null) child.setDateOfBirth(req.getDateOfBirth());
        if (req.getParentId() != null) {
            var parent = parentRepository.findById(req.getParentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
            child.setParent(parent);
        }
        return toResponse(childRepository.save(child));
    }

    @Transactional
    public void deleteChild(UUID id) {
        if (!childRepository.existsById(id)) throw new ResourceNotFoundException("Child not found");
        childRepository.deleteById(id);
    }

    ChildResponse toResponse(Child child) {
        var parentSummary = child.getParent() == null ? null :
                ChildResponse.ParentSummary.builder()
                        .id(child.getParent().getId())
                        .name(child.getParent().getName())
                        .phoneNumber(child.getParent().getPhoneNumber())
                        .build();
        return ChildResponse.builder()
                .id(child.getId())
                .firstName(child.getFirstName())
                .lastName(child.getLastName())
                .dateOfBirth(child.getDateOfBirth())
                .age(dateUtil.calculateAge(child.getDateOfBirth()))
                .parent(parentSummary)
                .build();
    }

    private PageResponse<ChildResponse> toPageResponse(Page<Child> page) {
        return PageResponse.<ChildResponse>builder()
                .content(page.getContent().stream().map(this::toResponse).collect(Collectors.toList()))
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .page(page.getNumber())
                .size(page.getSize())
                .build();
    }
}

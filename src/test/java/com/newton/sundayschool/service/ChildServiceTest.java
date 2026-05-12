package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.CreateChildRequest;
import com.newton.sundayschool.dto.request.UpdateChildRequest;
import com.newton.sundayschool.dto.response.ChildResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.DateUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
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
class ChildServiceTest {

    @Mock private ChildRepository childRepository;
    @Mock private ParentRepository parentRepository;
    @Mock private ParentService parentService;
    @Mock private DateUtil dateUtil;

    @InjectMocks
    private ChildService childService;

    private static final LocalDate DOB = LocalDate.of(2015, 6, 15);

    @Test
    void getChild_withExistingId_returnsResponse() {
        UUID id = UUID.randomUUID();
        Child child = child(id, "John", "Doe", parent());

        when(childRepository.findById(id)).thenReturn(Optional.of(child));
        when(dateUtil.calculateAge(DOB)).thenReturn(9);

        ChildResponse response = childService.getChild(id);

        assertThat(response.getId()).isEqualTo(id);
        assertThat(response.getFirstName()).isEqualTo("John");
        assertThat(response.getAge()).isEqualTo(9);
    }

    @Test
    void getChild_withUnknownId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(childRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> childService.getChild(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createChild_withNewPhone_createsParentAndChild() {
        CreateChildRequest req = createRequest("John", "Doe", "Jane Doe", "0712345678");
        Parent parent = parent();
        Child saved = child(UUID.randomUUID(), "John", "Doe", parent);

        when(parentService.findOrCreateByPhone("0712345678", "Jane Doe")).thenReturn(parent);
        when(childRepository.save(any())).thenReturn(saved);
        when(dateUtil.calculateAge(DOB)).thenReturn(9);

        ChildResponse response = childService.createChild(req);

        assertThat(response.getFirstName()).isEqualTo("John");
        verify(parentService).findOrCreateByPhone("0712345678", "Jane Doe");
    }

    @Test
    void createChild_withExistingPhone_linksChildToExistingParent() {
        CreateChildRequest req = createRequest("Amara", "Osei", "Grace Osei", "0712345678");
        Parent existingParent = parent();
        Child saved = child(UUID.randomUUID(), "Amara", "Osei", existingParent);

        when(parentService.findOrCreateByPhone("0712345678", "Grace Osei")).thenReturn(existingParent);
        when(childRepository.save(any())).thenReturn(saved);
        when(dateUtil.calculateAge(DOB)).thenReturn(9);

        ChildResponse response = childService.createChild(req);

        assertThat(response.getParent().getId()).isEqualTo(existingParent.getId());
    }

    @Test
    void createChild_whenParentHasNullName_updatesParentName() {
        CreateChildRequest req = createRequest("John", "Doe", "Jane Doe", "0712345678");
        Parent ghostParent = Parent.builder()
                .id(UUID.randomUUID())
                .phoneNumber("254712345678")
                .name(null)
                .build();
        Child saved = child(UUID.randomUUID(), "John", "Doe", ghostParent);

        when(parentService.findOrCreateByPhone("0712345678", "Jane Doe")).thenReturn(ghostParent);
        when(childRepository.save(any())).thenReturn(saved);
        when(dateUtil.calculateAge(DOB)).thenReturn(9);

        childService.createChild(req);

        assertThat(ghostParent.getName()).isEqualTo("Jane Doe");
        verify(parentRepository).save(ghostParent);
    }

    @Test
    void updateChild_withPartialFields_updatesOnlyProvidedFields() {
        UUID id = UUID.randomUUID();
        Child child = child(id, "OldFirst", "OldLast", parent());

        when(childRepository.findById(id)).thenReturn(Optional.of(child));
        when(childRepository.save(child)).thenReturn(child);
        when(dateUtil.calculateAge(any())).thenReturn(9);

        UpdateChildRequest req = new UpdateChildRequest();
        req.setFirstName("NewFirst");

        ChildResponse response = childService.updateChild(id, req);

        assertThat(child.getFirstName()).isEqualTo("NewFirst");
        assertThat(child.getLastName()).isEqualTo("OldLast");
    }

    @Test
    void updateChild_withNewParentId_reassignsParent() {
        UUID childId = UUID.randomUUID();
        UUID newParentId = UUID.randomUUID();
        Parent newParent = Parent.builder().id(newParentId).name("New Parent").phoneNumber("254799999999").build();
        Child child = child(childId, "John", "Doe", parent());

        when(childRepository.findById(childId)).thenReturn(Optional.of(child));
        when(parentRepository.findById(newParentId)).thenReturn(Optional.of(newParent));
        when(childRepository.save(child)).thenReturn(child);
        when(dateUtil.calculateAge(any())).thenReturn(9);

        UpdateChildRequest req = new UpdateChildRequest();
        req.setParentId(newParentId);

        childService.updateChild(childId, req);

        assertThat(child.getParent().getId()).isEqualTo(newParentId);
    }

    @Test
    void updateChild_withUnknownParentId_throwsResourceNotFoundException() {
        UUID childId = UUID.randomUUID();
        UUID unknownParentId = UUID.randomUUID();
        Child child = child(childId, "John", "Doe", parent());

        when(childRepository.findById(childId)).thenReturn(Optional.of(child));
        when(parentRepository.findById(unknownParentId)).thenReturn(Optional.empty());

        UpdateChildRequest req = new UpdateChildRequest();
        req.setParentId(unknownParentId);

        assertThatThrownBy(() -> childService.updateChild(childId, req))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateChild_withUnknownChildId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(childRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> childService.updateChild(id, new UpdateChildRequest()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteChild_withExistingId_deletesSuccessfully() {
        UUID id = UUID.randomUUID();
        when(childRepository.existsById(id)).thenReturn(true);

        childService.deleteChild(id);

        verify(childRepository).deleteById(id);
    }

    @Test
    void deleteChild_withUnknownId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(childRepository.existsById(id)).thenReturn(false);

        assertThatThrownBy(() -> childService.deleteChild(id))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(childRepository, never()).deleteById(any());
    }

    @Test
    void listChildren_withSearch_delegatesToSearchQuery() {
        when(childRepository.searchChildren(eq("Amara"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        childService.listChildren("Amara", 0, 20, "firstName");

        verify(childRepository).searchChildren(eq("Amara"), any(Pageable.class));
        verify(childRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void listChildren_withoutSearch_delegatesToFindAll() {
        when(childRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<ChildResponse> result = childService.listChildren(null, 0, 20, "firstName");

        assertThat(result.getContent()).isEmpty();
        verify(childRepository).findAll(any(Pageable.class));
    }

    private Parent parent() {
        return Parent.builder()
                .id(UUID.randomUUID())
                .name("Jane Doe")
                .phoneNumber("254712345678")
                .build();
    }

    private Child child(UUID id, String firstName, String lastName, Parent parent) {
        return Child.builder()
                .id(id)
                .firstName(firstName)
                .lastName(lastName)
                .dateOfBirth(DOB)
                .parent(parent)
                .build();
    }

    private CreateChildRequest createRequest(String firstName, String lastName,
                                              String parentName, String parentPhone) {
        CreateChildRequest req = new CreateChildRequest();
        req.setFirstName(firstName);
        req.setLastName(lastName);
        req.setDateOfBirth(DOB);
        req.setParentName(parentName);
        req.setParentPhone(parentPhone);
        return req;
    }
}

package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;

import com.campusfix.dto.CategoryRequest;
import com.campusfix.dto.CategoryResponse;
import com.campusfix.entity.Category;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.CategoryRepository;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private CategoryService service;

    private Category category(long id, String name, boolean active) {
        return Category.builder().id(id).name(name).description("desc").active(active).build();
    }

    @Test
    void activeCategoriesAreMappedToResponses() {
        when(categoryRepository.findByActiveTrue()).thenReturn(List.of(category(1, "NETWORK", true)));

        assertThat(service.getActiveCategories()).extracting(CategoryResponse::name).containsExactly("NETWORK");
    }

    @Test
    void getAllCategoriesAlsoReturnsInactiveOnes() {
        when(categoryRepository.findAll(any(Sort.class))).thenReturn(
                List.of(category(1, "NETWORK", true), category(2, "OLD", false)));

        assertThat(service.getAllCategories()).extracting(CategoryResponse::active).containsExactly(true, false);
    }

    @Test
    void getByIdThrowsWhenTheCategoryDoesNotExist() {
        when(categoryRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createStoresTheNameInUpperCaseAndDefaultsToActive() {
        when(categoryRepository.existsByName("AIR CONDITIONING")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse response = service.create(new CategoryRequest("  Air conditioning ", "  Cooling faults ", null));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("AIR CONDITIONING");
        assertThat(saved.getValue().getDescription()).isEqualTo("Cooling faults");
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(response.name()).isEqualTo("AIR CONDITIONING");
    }

    @Test
    void createRejectsANameThatAlreadyExists() {
        when(categoryRepository.existsByName("NETWORK")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CategoryRequest("network", null, true)))
                .isInstanceOf(DuplicateResourceException.class);

        verify(categoryRepository, never()).save(any(Category.class));
    }

    @Test
    void updateChangesTheDetailsAndKeepsTheActiveFlagWhenItIsOmitted() {
        Category existing = category(1, "NETWORK", true);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByNameAndIdNot("WIFI", 1L)).thenReturn(false);
        when(categoryRepository.save(existing)).thenReturn(existing);

        CategoryResponse response = service.update(1L, new CategoryRequest("wifi", "Wireless", null));

        assertThat(response.name()).isEqualTo("WIFI");
        assertThat(response.description()).isEqualTo("Wireless");
        assertThat(response.active()).isTrue();
    }

    @Test
    void updateCanDeactivateACategory() {
        Category existing = category(1, "NETWORK", true);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(categoryRepository.save(existing)).thenReturn(existing);

        CategoryResponse response = service.update(1L, new CategoryRequest("NETWORK", null, false));

        assertThat(response.active()).isFalse();
        assertThat(response.description()).isNull();
    }

    @Test
    void updateRejectsANameUsedByAnotherCategory() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category(1, "NETWORK", true)));
        when(categoryRepository.existsByNameAndIdNot("PLUMBING", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, new CategoryRequest("Plumbing", null, null)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void updateThrowsWhenTheCategoryDoesNotExist() {
        when(categoryRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(9L, new CategoryRequest("X", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteRemovesACategoryThatNoRequestUses() {
        Category existing = category(1, "OLD", false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(categoryRepository).delete(existing);
        verify(categoryRepository).flush();
    }

    @Test
    void deleteOfACategoryThatRequestsUseIsAConflict() {
        Category existing = category(1, "NETWORK", true);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(existing));
        doThrow(new DataIntegrityViolationException("fk")).when(categoryRepository).flush();

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("Deactivate");
    }

    @Test
    void deleteThrowsWhenTheCategoryDoesNotExist() {
        when(categoryRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(ResourceNotFoundException.class);
    }
}

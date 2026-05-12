package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Child;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ChildRepository extends JpaRepository<Child, UUID> {

    List<Child> findByParentId(UUID parentId);

    long countByParentId(UUID parentId);

    @Query("SELECT c FROM Child c WHERE LOWER(c.firstName) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(c.lastName) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<Child> searchChildren(@Param("search") String search, Pageable pageable);

    @Query("SELECT c FROM Child c WHERE c.parent.id = :parentId AND " +
           "(LOWER(c.firstName) = LOWER(:name) OR LOWER(CONCAT(c.firstName, ' ', c.lastName)) = LOWER(:name) " +
           "OR LOWER(c.firstName) LIKE LOWER(CONCAT(:name, '%')))")
    List<Child> findByParentIdAndNameFuzzy(@Param("parentId") UUID parentId, @Param("name") String name);

    @Query(value = "SELECT * FROM children WHERE EXTRACT(MONTH FROM date_of_birth) = :month " +
                   "ORDER BY EXTRACT(DAY FROM date_of_birth)", nativeQuery = true)
    List<Child> findByBirthMonth(@Param("month") int month);
}

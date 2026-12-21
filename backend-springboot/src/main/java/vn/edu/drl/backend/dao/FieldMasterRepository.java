package vn.edu.drl.backend.dao;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.drl.backend.enu.FieldDataType;
import vn.edu.drl.backend.model.FieldMaster;
import java.util.List;
import java.util.Optional;

public interface FieldMasterRepository extends JpaRepository<FieldMaster, Long> {
    boolean existsByFieldCode(String fieldCode);
    Optional<FieldMaster> findByFieldCode(String fieldCode);
    List<FieldMaster> findByIsActive(Boolean isActive);

    @Query("SELECT f FROM FieldMaster f WHERE " +
           "(:keyword IS NULL OR :keyword = '' OR LOWER(f.fieldCode) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(f.fieldName) LIKE LOWER(CONCAT('%', :keyword, '%'))) AND " +
           "(:category IS NULL OR :category = '' OR f.category = :category) AND " +
           "(:dataType IS NULL OR f.dataType = :dataType) AND " +
           "(:isActive IS NULL OR f.isActive = :isActive)")
    Page<FieldMaster> searchFields(
            @Param("keyword") String keyword,
            @Param("category") String category,
            @Param("dataType") FieldDataType dataType,
            @Param("isActive") Boolean isActive,
            Pageable pageable);

    @Query("SELECT DISTINCT f.category FROM FieldMaster f WHERE f.category IS NOT NULL AND f.category <> '' ORDER BY f.category ASC")
    List<String> findDistinctCategories();
}

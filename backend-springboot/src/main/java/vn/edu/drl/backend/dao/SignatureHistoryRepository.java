package vn.edu.drl.backend.dao;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.drl.backend.model.SignatureHistory;
import java.util.List;

public interface SignatureHistoryRepository extends JpaRepository<SignatureHistory, Long> {
    List<SignatureHistory> findByUserIdOrderByCreatedAtDesc(Long userId);
}

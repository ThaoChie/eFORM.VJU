package vn.edu.drl.backend.dao;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.drl.backend.model.ProfileCorrectionRequest;

import java.util.List;

public interface ProfileCorrectionRequestRepository extends JpaRepository<ProfileCorrectionRequest, Long> {
    List<ProfileCorrectionRequest> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<ProfileCorrectionRequest> findByStatusOrderByCreatedAtDesc(String status);
    List<ProfileCorrectionRequest> findAllByOrderByCreatedAtDesc();
}

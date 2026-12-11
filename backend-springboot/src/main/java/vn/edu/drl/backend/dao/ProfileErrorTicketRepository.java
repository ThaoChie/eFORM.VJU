package vn.edu.drl.backend.dao;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.drl.backend.model.ProfileErrorTicket;
import java.util.List;

public interface ProfileErrorTicketRepository extends JpaRepository<ProfileErrorTicket, Long> {
    List<ProfileErrorTicket> findByUserIdOrderByCreatedAtDesc(Long userId);
}

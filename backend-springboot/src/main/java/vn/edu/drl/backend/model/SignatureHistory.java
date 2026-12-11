package vn.edu.drl.backend.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.Instant;

@Data
@Entity
@Table(name = "signature_history")
public class SignatureHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "old_hash", length = 64)
    private String oldHash;

    @Column(name = "new_hash", nullable = false, length = 64)
    private String newHash;

    @Column(name = "changed_by_id")
    private Long changedById;

    @Column(name = "changed_by_name")
    private String changedByName;

    @Column(name = "created_at")
    private Instant createdAt = Instant.now();
}

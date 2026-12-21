package vn.dongthap.riceai.protocol;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "protocol_audit_logs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProtocolAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "protocol_id", nullable = false)
    private Long protocolId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuditAction action;

    @Column(name = "changed_by", nullable = false)
    private Long changedBy;

    @Column(name = "old_value_json", columnDefinition = "JSON")
    private String oldValueJson;

    @Column(name = "new_value_json", nullable = false, columnDefinition = "JSON")
    private String newValueJson;

    @Column(name = "change_reason", nullable = false, length = 500)
    private String changeReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

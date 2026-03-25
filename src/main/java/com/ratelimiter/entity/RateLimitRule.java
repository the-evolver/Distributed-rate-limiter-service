package com.ratelimiter.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "rate_limit_rules",
       uniqueConstraints = @UniqueConstraint(columnNames = {"rule_key", "rule_type"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RateLimitRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_key", nullable = false, length = 255)
    private String ruleKey;

    @Column(name = "rule_type", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private RuleType ruleType;

    @Column(name = "algorithm", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private Algorithm algorithm;

    @Column(name = "max_requests", nullable = false)
    private Integer maxRequests;

    @Column(name = "window_seconds", nullable = false)
    private Integer windowSeconds;

    @Column(name = "burst_capacity")
    private Integer burstCapacity;

    @Column(name = "refill_rate")
    private Double refillRate;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private Boolean enabled = true;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * Get effective burst capacity (defaults to maxRequests if not set)
     */
    public int getEffectiveBurstCapacity() {
        return burstCapacity != null ? burstCapacity : maxRequests;
    }

    /**
     * Get effective refill rate (defaults to maxRequests/windowSeconds)
     */
    public double getEffectiveRefillRate() {
        return refillRate != null ? refillRate : (double) maxRequests / windowSeconds;
    }

    public enum RuleType {
        KEY_BASED,
        IP_BASED,
        USER_BASED,
        ENDPOINT_BASED
    }

    public enum Algorithm {
        TOKEN_BUCKET,
        SLIDING_WINDOW
    }
}

package com.ratelimiter.repository;

import com.ratelimiter.entity.RateLimitRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RateLimitRuleRepository extends JpaRepository<RateLimitRule, Long> {

    Optional<RateLimitRule> findByRuleKeyAndRuleType(String ruleKey, RateLimitRule.RuleType ruleType);

    List<RateLimitRule> findByRuleKey(String ruleKey);

    List<RateLimitRule> findByRuleType(RateLimitRule.RuleType ruleType);

    List<RateLimitRule> findByEnabledTrue();

    @Query("SELECT r FROM RateLimitRule r WHERE r.ruleKey = :ruleKey AND r.enabled = true")
    List<RateLimitRule> findActiveRulesByKey(@Param("ruleKey") String ruleKey);

    @Query("SELECT r FROM RateLimitRule r WHERE r.ruleKey = :ruleKey AND r.ruleType = :ruleType AND r.enabled = true")
    Optional<RateLimitRule> findActiveRule(@Param("ruleKey") String ruleKey, @Param("ruleType") RateLimitRule.RuleType ruleType);

    boolean existsByRuleKeyAndRuleType(String ruleKey, RateLimitRule.RuleType ruleType);

    long countByEnabledTrue();
}

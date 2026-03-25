package com.ratelimiter.service;

import com.ratelimiter.dto.RateLimitDTOs.CreateRuleRequest;
import com.ratelimiter.dto.RateLimitDTOs.RuleResponse;
import com.ratelimiter.entity.RateLimitRule;
import com.ratelimiter.repository.RateLimitRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RuleManagementService {

    private final RateLimitRuleRepository ruleRepository;
    private final RateLimiterService rateLimiterService;

    @Transactional
    public RuleResponse createRule(CreateRuleRequest request) {
        if (ruleRepository.existsByRuleKeyAndRuleType(request.getRuleKey(), request.getRuleType())) {
            throw new IllegalArgumentException(
                    "Rule already exists for key=" + request.getRuleKey() + " type=" + request.getRuleType());
        }

        RateLimitRule rule = RateLimitRule.builder()
                .ruleKey(request.getRuleKey())
                .ruleType(request.getRuleType())
                .algorithm(request.getAlgorithm())
                .maxRequests(request.getMaxRequests())
                .windowSeconds(request.getWindowSeconds())
                .burstCapacity(request.getBurstCapacity())
                .refillRate(request.getRefillRate())
                .enabled(true)
                .description(request.getDescription())
                .build();

        rule = ruleRepository.save(rule);
        rateLimiterService.refreshRuleCache();
        log.info("Created rate limit rule: key={}, type={}, algo={}", rule.getRuleKey(), rule.getRuleType(), rule.getAlgorithm());
        return RuleResponse.from(rule);
    }

    @Transactional
    public RuleResponse updateRule(Long id, CreateRuleRequest request) {
        RateLimitRule rule = ruleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Rule not found with id: " + id));

        rule.setAlgorithm(request.getAlgorithm());
        rule.setMaxRequests(request.getMaxRequests());
        rule.setWindowSeconds(request.getWindowSeconds());
        rule.setBurstCapacity(request.getBurstCapacity());
        rule.setRefillRate(request.getRefillRate());
        rule.setDescription(request.getDescription());

        rule = ruleRepository.save(rule);
        rateLimiterService.refreshRuleCache();
        log.info("Updated rate limit rule: id={}, key={}", id, rule.getRuleKey());
        return RuleResponse.from(rule);
    }

    @Transactional
    public void toggleRule(Long id, boolean enabled) {
        RateLimitRule rule = ruleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Rule not found with id: " + id));
        rule.setEnabled(enabled);
        ruleRepository.save(rule);
        rateLimiterService.refreshRuleCache();
        log.info("{} rate limit rule: id={}, key={}", enabled ? "Enabled" : "Disabled", id, rule.getRuleKey());
    }

    @Transactional
    public void deleteRule(Long id) {
        ruleRepository.deleteById(id);
        rateLimiterService.refreshRuleCache();
        log.info("Deleted rate limit rule: id={}", id);
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> getAllRules() {
        return ruleRepository.findAll().stream()
                .map(RuleResponse::from)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public RuleResponse getRule(Long id) {
        return ruleRepository.findById(id)
                .map(RuleResponse::from)
                .orElseThrow(() -> new IllegalArgumentException("Rule not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public long countActiveRules() {
        return ruleRepository.countByEnabledTrue();
    }
}

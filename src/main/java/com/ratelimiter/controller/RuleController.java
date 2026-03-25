package com.ratelimiter.controller;

import com.ratelimiter.dto.RateLimitDTOs.*;
import com.ratelimiter.service.RuleManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST API for managing rate limit rules stored in MySQL.
 * Changes take effect immediately (cache is refreshed on mutation).
 */
@RestController
@RequestMapping("/v1/rules")
@RequiredArgsConstructor
public class RuleController {

    private final RuleManagementService ruleService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<RuleResponse>>> getAllRules() {
        return ResponseEntity.ok(ApiResponse.ok(ruleService.getAllRules()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RuleResponse>> getRule(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(ruleService.getRule(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RuleResponse>> createRule(@Valid @RequestBody CreateRuleRequest request) {
        RuleResponse rule = ruleService.createRule(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(rule));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<RuleResponse>> updateRule(
            @PathVariable Long id, @Valid @RequestBody CreateRuleRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(ruleService.updateRule(id, request)));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<ApiResponse<Void>> toggleRule(
            @PathVariable Long id, @RequestParam boolean enabled) {
        ruleService.toggleRule(id, enabled);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRule(@PathVariable Long id) {
        ruleService.deleteRule(id);
        return ResponseEntity.noContent().build();
    }
}

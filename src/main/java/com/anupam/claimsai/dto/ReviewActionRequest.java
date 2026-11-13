package com.anupam.claimsai.dto;

import java.util.Map;

import com.anupam.claimsai.entity.FeedbackAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Body for POST /findings/{id}/review and POST /fields/{id}/review. For CORRECT, correctedValue holds the
 * replacement data: for a finding {"part":..,"damageType":..,"severity":..}, for a field {"value": ".."}.
 */
public record ReviewActionRequest(@NotNull FeedbackAction action, @NotBlank String adjusterId,
                                  Map<String, Object> correctedValue, String comment) {
}

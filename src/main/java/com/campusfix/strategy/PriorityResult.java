package com.campusfix.strategy;

import com.campusfix.enums.PriorityLevel;

/** Outcome of a priority calculation: a numeric score and the level derived from it. */
public record PriorityResult(int score, PriorityLevel level) {
}

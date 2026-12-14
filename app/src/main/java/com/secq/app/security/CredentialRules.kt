package com.secq.app.security

import com.secq.app.data.LockType

/** Validation rules and encoding shared by setup and unlock. */
object CredentialRules {
    const val MIN_PASSWORD_LENGTH = 4
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 12
    const val MIN_PATTERN_DOTS = 4

    /** Returns null when the secret is acceptable, or a short reason when it is not. */
    fun validate(type: LockType, secret: String): String? = when (type) {
        LockType.PASSWORD ->
            if (secret.length < MIN_PASSWORD_LENGTH) "Use at least $MIN_PASSWORD_LENGTH characters" else null
        LockType.PIN -> when {
            !secret.all { it.isDigit() } -> "A PIN can only contain digits"
            secret.length < MIN_PIN_LENGTH -> "Use at least $MIN_PIN_LENGTH digits"
            secret.length > MAX_PIN_LENGTH -> "Use at most $MAX_PIN_LENGTH digits"
            else -> null
        }
        LockType.PATTERN -> {
            val dots = secret.map { it.digitToIntOrNull() }
            when {
                dots.any { it == null || it !in 0..8 } -> "Invalid pattern"
                dots.toSet().size != dots.size -> "Invalid pattern"
                dots.size < MIN_PATTERN_DOTS -> "Connect at least $MIN_PATTERN_DOTS dots"
                else -> null
            }
        }
    }

    /** Encodes a pattern (dot indexes 0..8, row by row) as a string of digits. */
    fun encodePattern(dots: List<Int>): String = dots.joinToString("")

    /** Seconds to lock out after [failedAttempts] consecutive failures, or 0 for none. */
    fun lockoutSeconds(failedAttempts: Int): Int = when {
        failedAttempts < 5 -> 0
        failedAttempts < 10 -> 30
        failedAttempts < 15 -> 5 * 60
        else -> 60 * 60
    }
}

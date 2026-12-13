package com.secq.app.data

/** The knowledge factor that protects locked apps. Biometrics are layered on top of one of these. */
enum class LockType {
    PASSWORD,
    PIN,
    PATTERN;

    companion object {
        fun fromName(name: String?): LockType? = entries.firstOrNull { it.name == name }
    }
}

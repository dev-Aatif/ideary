package com.ideary.app.core.domain

/**
 * Abstraction for system epoch timestamps, enabling deterministic time injection in tests.
 */
interface TimeProvider {
    fun currentTimeMillis(): Long
}

/**
 * Default [TimeProvider] utilizing the system clock.
 */
class DefaultTimeProvider : TimeProvider {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
}

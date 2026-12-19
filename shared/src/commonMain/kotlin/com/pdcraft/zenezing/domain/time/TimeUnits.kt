package com.pdcraft.zenezing.domain.time

private const val NANOS_PER_MILLI = 1_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000f

fun millisToNanos(millis: Long): Long = millis * NANOS_PER_MILLI

fun nanosToMillis(nanos: Long): Long = nanos / NANOS_PER_MILLI

fun nanosToSeconds(nanos: Long): Float = nanos / NANOS_PER_SECOND

fun secondsToNanos(seconds: Float): Long = (seconds * NANOS_PER_SECOND).toLong()

fun millisFloatToNanos(millis: Float): Long = (millis * NANOS_PER_MILLI).toLong()

fun nanosToMillisFloat(nanos: Long): Float = nanos.toFloat() / NANOS_PER_MILLI

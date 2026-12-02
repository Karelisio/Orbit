package io.karelisio.orbit.logic

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// Dates construites en heure locale, comme le smoke-test d'origine : les
// vérifications doivent passer quel que soit le fuseau (-PtestTz=...).

fun local(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): ZonedDateTime =
    ZonedDateTime.of(y, m, d, h, min, 0, 0, ZoneId.systemDefault())

fun iso(y: Int, m: Int, d: Int, h: Int = 9, min: Int = 0): Instant = local(y, m, d, h, min).toInstant()

fun day(y: Int, m: Int, d: Int): LocalDate = LocalDate.of(y, m, d)

fun ZonedDateTime.fmt(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern))

package de.gurum.besseresser.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val DATE_FORMAT_PATTERN = "dd.MM.yyyy"
const val TIME_FORMAT_PATTERN = "HH:mm"
const val DATE_TIME_FORMAT_PATTERN = "$DATE_FORMAT_PATTERN $TIME_FORMAT_PATTERN"

val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(DATE_FORMAT_PATTERN)
val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(TIME_FORMAT_PATTERN)
val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(DATE_TIME_FORMAT_PATTERN)

fun formatTime(dateMillis: Long): String =
    Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).format(TIME_FORMATTER)

fun formatDate(dateMillis: Long): String =
    Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).format(DATE_FORMATTER)

fun formatDateTime(dateMillis: Long): String =
    Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).format(DATE_TIME_FORMATTER)

fun formatTime(date: LocalDate, time: LocalTime): String =
    date.atTime(time).atZone(ZoneId.systemDefault()).format(TIME_FORMATTER)

package it.timervocale

import java.util.Locale

fun formatActivity(s: Long): String =
    String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)

fun formatCountdown(s: Int): String = String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)

package it.timervocale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandsTest {
    private fun countdown(text: String) = (parseCommand("countdown $text") as? Command.Countdown)?.seconds

    @Test fun numbers() {
        assertEquals((0..99).toSet(), ITALIAN_NUMBERS.values.toSet())
        assertEquals(21, ITALIAN_NUMBERS["ventuno"])
        assertEquals(38, ITALIAN_NUMBERS["trentotto"])
        assertEquals(45, ITALIAN_NUMBERS["quarantacinque"])
    }

    @Test fun durations() {
        assertEquals(60, countdown("un minuto"))
        assertEquals(30, countdown("trenta secondi"))
        assertEquals(150, countdown("due minuti e trenta secondi"))
        assertEquals(150, countdown("due minuti trenta secondi"))
        assertEquals(90, countdown("un minuto e trenta"))
        assertEquals(90, countdown("un minuto e mezzo"))
        assertEquals(30, countdown("mezzo minuto"))
        assertEquals(90, countdown("novanta secondi"))
    }

    @Test fun badDurations() {
        for (t in listOf("", "trenta", "zero secondi", "minuti", "due minuti e", "due [unk] secondi", "due minuti tre minuti"))
            assertEquals(t, Command.BadCountdown, parseCommand("countdown $t"))
    }

    @Test fun simpleCommands() {
        assertEquals(Command.StartActivity, parseCommand("inizio attività"))
        assertEquals(Command.EndActivity, parseCommand("[unk] fine attività"))
        assertEquals(Command.Stop, parseCommand("stop"))
        assertNull(parseCommand("[unk]"))
        assertNull(parseCommand("inizio [unk] attività"))
    }

    @Test fun reset() {
        for (t in listOf("azzera", "azzera tutto", "resetta", "ricomincia", "[unk] resetta tutto")) {
            assertEquals(t, Command.Reset, parseCommand(t))
            assertEquals(t, Command.Reset, VoiceInterpreter().onFinal(t, true, 0))
        }
        assertNull(parseCommand("tutto"))
        assertNull(parseCommand("azzera [unk] tutto"))
    }

    @Test fun exit() {
        assertEquals(Command.Exit, VoiceInterpreter().onFinal("esci", false, 0))
        assertNull(VoiceInterpreter().onFinal("esci", true, 0))
    }

    @Test fun onlyStopDuringCountdown() {
        val v = VoiceInterpreter()
        assertNull(v.onFinal("countdown un minuto", true, 0))
        assertNull(v.onFinal("stop", false, 0))
        assertNull(v.onPartial("stop", true))
        assertEquals(Command.Stop, v.onPartial("stop", true))
        assertEquals(Command.Stop, v.onFinal("stop", true, 0))
    }

    @Test fun pauseAfterCountdown() {
        val v = VoiceInterpreter()
        assertNull(v.onFinal("countdown", false, 0))
        assertEquals(Command.Countdown(120), v.onFinal("due minuti", false, 2000))
        assertNull(v.onFinal("due minuti", false, 3000))
        assertNull(v.onFinal("countdown", false, 10_000))
        assertNull(v.onFinal("due minuti", false, 20_000))
    }

    @Test fun cues() {
        assertEquals(
            listOf(Cue.MEDIUM, Cue.LIGHT, Cue.LIGHT, Cue.MEDIUM, Cue.LIGHT, Cue.LIGHT, Cue.END),
            (30 downTo 0).mapNotNull(::cueFor),
        )
    }

    @Test fun formats() {
        assertEquals("1:05", formatCountdown(65))
        assertEquals("1:01:01", formatActivity(3661))
    }
}

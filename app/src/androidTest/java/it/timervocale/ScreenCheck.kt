package it.timervocale

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.TextView
import java.io.File

/** Esegue i comandi nell'app vera, controlla i testi e salva le schermate. */
fun Instrumentation.screenCheck() {
    val log = StringBuilder("\n")
    var ok = true
    try {
        val a = startActivitySync(
            Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as MainActivity
        fun text(id: Int) = a.findViewById<TextView>(id).text.toString()
        fun check(name: String, id: Int, vararg expected: String) {
            val got = text(id)
            if (got !in expected) ok = false
            log.append("${if (got in expected) "OK  " else "FAIL"} $name: $got\n")
        }
        fun run(c: Command) = runOnMainSync {
            MainActivity::class.java.getDeclaredMethod("execute", Command::class.java)
                .apply { isAccessible = true }.invoke(a, c)
        }
        fun shot(name: String) = uiAutomation.takeScreenshot()?.let { b ->
            File(targetContext.getExternalFilesDir(null), "$name.png").outputStream()
                .use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val listening = a.getString(R.string.listening)
        for (i in 0 until 100) { if (text(R.id.status) == listening) break; Thread.sleep(200) }
        check("in ascolto", R.id.status, listening)
        shot("1_ascolto")
        run(Command.StartActivity)
        run(Command.Countdown(95))
        Thread.sleep(3500)
        check("countdown", R.id.countdown, "1:32")
        check("attività", R.id.activityTimer, "Attività 0:00:03")
        check("stato", R.id.status, a.getString(R.string.listening_stop))
        shot("2_countdown")
        run(Command.Stop)
        val stopped = text(R.id.countdown)
        Thread.sleep(1500)
        check("fermato", R.id.countdown, stopped)
        check("di nuovo in ascolto", R.id.status, listening)
        run(Command.Countdown(6))
        Thread.sleep(2500)
        shot("4_ultimi")
        Thread.sleep(4000)
        check("scaduto", R.id.countdown, "0:00")
        check("in ascolto dopo la scadenza", R.id.status, listening)
        run(Command.EndActivity)
        val end = text(R.id.activityTimer)
        Thread.sleep(1500)
        check("attività ferma", R.id.activityTimer, end)
        repeat(3) {
            runOnMainSync { callActivityOnPause(a); callActivityOnStop(a) }
            runOnMainSync { callActivityOnRestart(a); callActivityOnStart(a); callActivityOnResume(a) }
        }
        Thread.sleep(500)
        check("dopo background", R.id.status, listening)
        shot("3_fine")
    } catch (e: Throwable) {
        ok = false
        log.append(e.stackTraceToString())
    }
    finish(if (ok) Activity.RESULT_OK else 1, Bundle().apply { putString("stream", log.toString()) })
}

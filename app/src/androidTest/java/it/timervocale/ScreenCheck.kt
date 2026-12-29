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
        run(Command.StartActivity)
        run(Command.Countdown(40))
        Thread.sleep(1300)
        run(Command.Reset)
        Thread.sleep(1300)
        check("azzerato", R.id.activityTimer, "Attività 0:00:00")
        check("countdown vuoto", R.id.countdown, "")
        check("in ascolto dopo azzera", R.id.status, listening)
        shot("5_azzerato")
        repeat(3) {
            runOnMainSync { callActivityOnPause(a); callActivityOnStop(a) }
            runOnMainSync { callActivityOnRestart(a); callActivityOnStart(a); callActivityOnResume(a) }
        }
        Thread.sleep(500)
        check("dopo background", R.id.status, listening)
        shot("3_fine")
        run(Command.Exit)
        val exitAt = System.currentTimeMillis()
        fun waited() = System.currentTimeMillis() - exitAt
        while (!a.isFinishing && waited() < 3000) Thread.sleep(50)
        val finishing = waited()
        while (a.hasWindowFocus() && waited() < 5000) Thread.sleep(50)
        val hidden = waited()
        // la distruzione vera e propria può arrivare più tardi: la decide Android
        while (!a.isDestroyed && waited() < 15000) Thread.sleep(50)
        val closed = a.isFinishing && !a.hasWindowFocus() && a.isDestroyed
        if (!closed) ok = false
        log.append("${if (closed) "OK  " else "FAIL"} esci: chiusura $finishing ms, nascosta $hidden ms, distrutta ${waited()} ms\n")
    } catch (e: Throwable) {
        ok = false
        log.append(e.stackTraceToString())
    }
    finish(if (ok) Activity.RESULT_OK else 1, Bundle().apply { putString("stream", log.toString()) })
}

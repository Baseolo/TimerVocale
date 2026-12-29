# Timer Vocale

App Android per l'allenamento che si usa solo con la voce, in italiano. Il riconoscimento
vocale avviene sul telefono: non serve internet e l'audio non viene inviato a nessuno.

Versione attuale: **1.0**

![Schermate: in ascolto, countdown, ultimi secondi](docs/schermate.png)

## Installazione sul telefono

Serve Android 8.0 o successivo.

1. Apri [apk/TimerVocale-1.0.apk](apk/TimerVocale-1.0.apk) e scaricalo con il pulsante di download (circa 82 MB).
2. Apri il file dal telefono e consenti l'installazione da origini sconosciute.
3. Al primo avvio concedi il permesso del microfono e attendi la scritta «In ascolto».

## Comandi vocali

| Comando | Effetto |
|---|---|
| «inizio attività» | Avvia il timer in alto |
| «fine attività» | Ferma il timer; il tempo resta visibile |
| «countdown» + durata | Avvia il countdown grande al centro |
| «stop» | Ferma il countdown e torna in ascolto dei comandi |
| «azzera», «azzera tutto», «resetta» o «ricomincia» | Ferma e azzera timer e countdown |
| «esci» | Chiude l'app (non durante il countdown) |

Esempi di durata: «trenta secondi», «due minuti», «un minuto e trenta secondi»,
«un minuto e mezzo», «mezzo minuto». L'unità serve: «countdown trenta» non è accettato.

Quando riconosce un comando, l'app emette due note che salgono.

### Suoni del countdown

| Tempo che manca | Suono |
|---|---|
| Multipli di 5 secondi | Leggerissimo |
| Multipli di 15 secondi | Più consistente |
| Zero | Secco e forte |

Il volume è quello dei contenuti multimediali.

### Da sapere

- Durante il countdown vengono ascoltati solo «stop» e i comandi per azzerare.
- Lo schermo resta acceso finché l'app è aperta. Bloccando il telefono o cambiando app
  l'ascolto si interrompe, e riprende al ritorno.

## Strumenti usati

| Strumento | Versione | A cosa serve |
|---|---|---|
| Kotlin | incluso nel plugin Android | Linguaggio dell'app |
| Android Studio | con supporto ad Android Gradle Plugin 9.1 | Ambiente di sviluppo (include il JDK) |
| JDK | 17 o successivo | Compilazione |
| Android SDK | Platform 36 | Compilazione |
| Gradle | 9.3.1, tramite `gradlew` | Compilazione |
| Android Gradle Plugin | 9.1.0 | Compilazione |
| [Vosk](https://alphacephei.com/vosk/) | 0.3.75 | Riconoscimento vocale offline |
| Modello `vosk-model-small-it-0.22` | 0.22 | Lingua italiana, già in `app/src/main/assets/model-it` |
| JNA | 5.18.1 | Richiesto da Vosk |
| JUnit | 4.13.2 | Test |

Gradle scarica da solo le librerie. L'interfaccia usa le View standard di Android.

## Compilazione

```
git clone https://github.com/Baseolo/TimerVocale.git
```

**Con Android Studio:** apri la cartella, attendi la sincronizzazione, collega il telefono
con il debug USB attivo e premi Run.

**Da terminale**, con `JAVA_HOME` e `ANDROID_HOME` impostati (su Windows `gradlew.bat`):

```
./gradlew assembleDebug
```

L'APK viene creato in `app/build/outputs/apk/debug/app-debug.apk`. È firmato con la chiave
di debug del computer che lo compila: per passare a un APK compilato su un altro computer
bisogna prima disinstallare l'app.

## Test

Interpretazione dei comandi, durate e suoni:

```
./gradlew testDebugUnitTest
```

Riconoscimento vocale e schermate, con emulatore o telefono collegato. Le frasi si generano
su Windows con le voci italiane installate:

```
pwsh tools/genera-frasi-prova.ps1
./gradlew installDebug installDebugAndroidTest
adb shell pm grant it.timervocale android.permission.RECORD_AUDIO
adb shell am instrument -w it.timervocale.test/it.timervocale.VoiceCheck
adb shell am instrument -w -e check screen it.timervocale.test/it.timervocale.VoiceCheck
```

## Struttura del codice

In `app/src/main/java/it/timervocale`:

| File | Contenuto |
|---|---|
| `Commands.kt` | Frasi riconosciute e loro interpretazione |
| `MainActivity.kt` | Ascolto, timer e schermo |
| `RingLayout.kt` | Anello colorato del countdown |
| `Sounds.kt` | Suoni del countdown e di conferma |
| `Format.kt` | Formato dei tempi |

I colori sono in `app/src/main/res/values/colors.xml`.

## Licenza

Il codice è distribuito con la licenza nel file [LICENSE](LICENSE). Vosk e il modello
italiano sono distribuiti da Alpha Cephei con licenza Apache 2.0.

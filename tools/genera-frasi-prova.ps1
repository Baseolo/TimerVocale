# Genera le frasi di prova con le voci italiane di Windows (non incluse nel repository).
param([string]$Out = "$PSScriptRoot/../app/src/androidTest/assets")
$Out = (New-Item -ItemType Directory -Force $Out).FullName
Add-Type -AssemblyName System.Speech
$s = New-Object System.Speech.Synthesis.SpeechSynthesizer
$fmt = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, 'Sixteen', 'Mono')
$q = [char]0xE0
# frase | countdown in corso | comandi attesi
$cases = @(
  @("inizio attivit$q", 0, 'StartActivity'),
  @("fine attivit$q", 0, 'EndActivity'),
  @('stop', 1, 'Stop'),
  @('stop', 0, ''),
  @('azzera', 0, 'Reset'),
  @('azzera tutto', 1, 'Reset'),
  @('resetta', 1, 'Reset'),
  @('ricomincia', 0, 'Reset'),
  @('ricomincia', 1, 'Reset'),
  @('esci', 0, 'Exit'),
  @('esci', 1, ''),
  @('lui esce sempre alle sei', 0, ''),
  @('sei', 0, ''),
  @('hai mangiato tutto il pane', 1, ''),
  @('cauntdaun un minuto', 0, 'Countdown(seconds=60)'),
  @('cauntdaun trenta secondi', 0, 'Countdown(seconds=30)'),
  @('cauntdaun due minuti e trenta secondi', 0, 'Countdown(seconds=150)'),
  @('cauntdaun un minuto e quarantacinque secondi', 0, 'Countdown(seconds=105)'),
  @('cauntdaun dieci minuti', 0, 'Countdown(seconds=600)'),
  @('cauntdaun un minuto e mezzo', 0, 'Countdown(seconds=90)'),
  @('cauntdaun novanta secondi', 0, 'Countdown(seconds=90)'),
  @('cauntdaun sei minuti e dieci secondi', 0, 'Countdown(seconds=370)'),
  @('cauntdaun un minuto', 1, ''),
  @('oggi fa molto caldo e voglio bere un bicchiere di acqua fresca', 0, ''),
  @('ieri sera sono andato al cinema con mia sorella', 1, ''),
  @('dobbiamo finire il lavoro entro due minuti', 0, '')
)
$lines = @(); $n = 0
foreach ($v in $s.GetInstalledVoices() | Where-Object { $_.VoiceInfo.Culture.Name -eq 'it-IT' }) {
  $s.SelectVoice($v.VoiceInfo.Name)
  foreach ($c in $cases) {
    $f = '{0:00}.wav' -f $n; $n++
    $s.SetOutputToWaveFile((Join-Path $Out $f), $fmt)
    $p = New-Object System.Speech.Synthesis.PromptBuilder([Globalization.CultureInfo]'it-IT')
    $p.AppendBreak([TimeSpan]::FromMilliseconds(600)); $p.AppendText($c[0]); $p.AppendBreak([TimeSpan]::FromMilliseconds(2000))
    $s.Speak($p); $s.SetOutputToNull()
    $lines += "$f|$($c[1])|$($c[2])|$($c[0])"
  }
}
# la conferma "bene" detta dall'app non deve valere come comando
$s.SetOutputToWaveFile((Join-Path $Out 'conferma.wav'), $fmt)
$p = New-Object System.Speech.Synthesis.PromptBuilder([Globalization.CultureInfo]'it-IT')
$p.AppendBreak([TimeSpan]::FromMilliseconds(600)); $p.AppendText('Bene'); $p.AppendBreak([TimeSpan]::FromMilliseconds(2000))
$s.Speak($p); $s.SetOutputToNull()
$lines += 'conferma.wav|1||bene', 'conferma.wav|0||bene'
[IO.File]::WriteAllLines((Join-Path $Out 'cases.txt'), $lines)
"$n file"

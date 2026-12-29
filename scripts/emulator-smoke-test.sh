#!/usr/bin/env bash
# Smoke test on the emulator, with the debug APK (whose files the test can write):
# 1. what the old web version left on the phone is deleted, and the first screen shows up;
# 2. linking Google on an emulator without Google services fails with a message, without
#    crashing the app (the real login can only be tested on a phone);
# 3. turning the reminders on asks for Android's permission;
# 4. without Google, an entry is added in Finances, changed and deleted; it survives closing the app,
#    a backup is made, everything is deleted and restored from it, and a damaged file is reported and
#    left as it is;
#    what is left counts the income and the bills, a passed limit is told, and a bill is paid once and can be undone;
#    a bank statement is shown, imported only once and undone;
#    the tab opens only with the phone's PIN, and closes again when leaving the app;
#    without Google, a bill due today is counted on the Day screen, without its name or amount;
# 5. with a read of Google stored by the test, every screen shows it, also when a new read fails
#    and after closing and reopening the app;
# 6. the morning summary arrives with the event and the bill, and the next one is scheduled, also after the
#    phone restarts;
# 7. with the second APK (the release build, which goes to the phone), installs from scratch, opens
#    and tries to link; its files cannot be reached.
# The app's interface is in Portuguese, and so are the texts expected here.
set -euo pipefail

apk="$1"
release_apk="$2"
package=io.github.rya112.jeeves
mkdir -p emulator

# The texts on the screen, one per line, in emulator/text.txt; the tree in emulator/screen.xml.
read_screen() {
  adb shell rm -f /sdcard/screen.xml >/dev/null 2>&1 || true
  adb shell uiautomator dump /sdcard/screen.xml > emulator/dump.txt 2>&1 || return 1
  adb shell cat /sdcard/screen.xml > emulator/screen.xml 2>/dev/null || return 1
  grep -oE '(text|content-desc)="[^"]+"' emulator/screen.xml | sed -E 's/^[a-z-]+="//; s/"$//' > emulator/text.txt
}

picture() {
  adb exec-out screencap -p > "emulator/$1.png" || true
}

fail() {
  echo "$1 See the artifacts (failure.png, screen.xml, logcat.txt)."
  echo "Last dump: $(cat emulator/dump.txt 2>/dev/null)"
  echo "On screen:"; cat emulator/text.txt 2>/dev/null || true
  picture failure
  adb logcat -d > emulator/logcat.txt || true
  grep -E 'AndroidRuntime|FATAL' emulator/logcat.txt | tail -40 || true
  exit 1
}

# Shows what is further down: the emulator's screen is small. Above the keypad of a new entry.
swipe_up() { adb shell input swipe 160 270 160 90 300; }

# Waits until the screen shows the text (up to ~60 s); if it takes long, looks further down too.
wait_for() {
  for try in $(seq 1 25); do
    if read_screen && grep -qE "$1" emulator/text.txt; then return 0; fi
    if [ "$try" -gt 10 ]; then swipe_up; fi
    sleep 1
  done
  return 1
}

# Scrolls down until the text shows up.
scroll_to() {
  for _ in $(seq 1 10); do
    if read_screen && grep -qE "$1" emulator/text.txt; then return 0; fi
    swipe_up
    sleep 1
  done
  return 1
}

# Taps the centre of the first element with exactly this attribute.
tap() {
  local bounds
  for try in $(seq 1 10); do
    if read_screen; then
      bounds=$(grep -oE "<node[^>]*$1[^>]*>" emulator/screen.xml | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ')
      # shellcheck disable=SC2086
      set -- "$1" $bounds
      if [ "$#" -eq 5 ]; then
        adb shell input tap $((($2 + $4) / 2)) $((($3 + $5) / 2))
        return 0
      fi
    fi
    if [ "$try" -gt 4 ]; then swipe_up; fi
    sleep 1
  done
  return 1
}

open_app() {
  adb shell am start -W -n "$package/.MainActivity" >/dev/null
}

app_sh() {
  adb shell "run-as $package sh -c '$1'"
}

# Writes stdin to a file of the app.
app_write() {
  app_sh "cat > $1"
}

adb logcat -c
adb install -r "$apk"
app_sh 'mkdir -p app_webview/Default shared_prefs no_backup && echo secret > app_webview/Default/old && echo secret > shared_prefs/NOTIFICATION_STORE.xml'

open_app
wait_for '^Vincular Google$' || fail "The first screen did not show up."
grep -q '^Ajustes$' emulator/text.txt || fail "The tab bar is not on the screen."
picture 1-welcome
left="$(app_sh 'ls app_webview shared_prefs/NOTIFICATION_STORE.xml 2>/dev/null' || true)"
[ -z "$left" ] || fail "The old version's data is still there: $left"
echo "First screen loaded, and the old version's data is gone."

# Google: the emulator image does not include Google Play Services.
tap 'text="Vincular Google"' || fail "Button to link Google not found."
wait_for 'Resposta do Google: ' || fail "Linking without Google services did not show the failure."
grep 'Resposta do Google: ' emulator/text.txt
picture 2-link-failure
echo "Google: without Google services, the app says so and keeps working."

# Reminders.
tap 'text="Ajustes"' && wait_for 'Não vinculada' || fail "Settings did not show up."
tap 'text="Resumo da manhã"' && scroll_to '^Ligar avisos$' || fail "The Reminders screen did not show up."
tap 'text="Ligar avisos"' || fail "Button to turn the reminders on not found."
tap 'resource-id="com.android.permissioncontroller:id/permission_allow_button"' || fail "Android did not ask for the permission."
wait_for 'Avisos ligados' || fail "The reminders did not turn on."
scroll_to '^07:00$' || fail "The summary time did not show up."
tap 'text="07:00"' && wait_for '^(OK|Cancel)$' || fail "Android's time picker did not open."
picture 3-time-picker
adb shell input keyevent BACK
echo "Reminders: permission asked when turned on, and the time can be changed."

# Finances, still without Google. The file is what counts: what is on the screen must be in it.
finances() { app_sh 'cat no_backup/finances.json'; }
# Back closes the keyboard, but without one it would leave the screen.
hide_keyboard() {
  if grep -q 'mInputShown=true' <<<"$(adb shell dumpsys input_method)"; then adb shell input keyevent BACK; sleep 1; fi
}
secure_window() { adb shell dumpsys window windows | grep -A 30 "Window{.*$package/.*MainActivity" | grep -q 'SECURE'; }
tap 'text="Finanças"' && wait_for 'Nenhum lançamento neste mês' || fail "The Finances screen did not show up."
grep -q 'não tem bloqueio de tela' emulator/text.txt || fail "The screen did not say that the phone has no lock."
secure_window || fail "The Finances screen can be captured."
# Off, for the pictures below; there is nothing to confirm while the phone has no PIN.
tap 'text="Ajustes"' && scroll_to '^Proteger Finanças$' && tap 'text="Proteger Finanças"' || fail "The protection is not in Settings."
sleep 1
app_sh 'cat no_backup/settings.json' | grep -q '"protect":false' || fail "Turning the protection off was not stored."
tap 'text="Finanças"' && wait_for 'Nenhum lançamento neste mês' || fail "The Finances screen did not show up again."
if secure_window; then fail "Without the protection, the Finances screen still cannot be captured."; fi
# On the app's own keypad.
press() { local digit; for digit in "$@"; do tap "text=\"$digit\"" || return 1; done; }
tap 'content-desc="Novo lançamento"' && wait_for '^Gastei ' || fail "The new entry did not open."
press 1 2 3 4 4 && tap 'content-desc="Apagar o último número"' || fail "The keypad did not show up."
wait_for '^Gastei R.+12,34 em' || fail "The typed amount did not show up."
picture 4-entry-typing
tap 'text="Estorno"' && wait_for '^Recebi de volta R.+12,34 de' && tap 'text="Gasto"' && wait_for '^Gastei ' || fail "A refund could not be chosen."
tap 'text="Mercado"' || fail "The category did not show up."
scroll_to '^Salvar$' || fail "The button to save did not show up."
picture 5-entry
tap 'text="Salvar"' && wait_for '^Esconder valores$' || fail "Saving did not go back to the list."
scroll_to '^Mercado$' || fail "The new entry is not in the list."
picture 6-finances
finances | grep -q '"cents":1234,"kind":"EXPENSE","category":"groceries"' || fail "The entry was not stored."
adb shell am force-stop "$package"
# The largest text, on a 320 px wide screen.
adb shell settings put system font_scale 2.0
open_app
tap 'text="Finanças"' && scroll_to '^Mercado$' || fail "The entry is gone after closing the app."
picture 7-finances-large-text
adb shell settings put system font_scale 1.0
sleep 2
scroll_to '^Mercado$' && tap 'text="Mercado"' && wait_for '^Editar lançamento$' || fail "The entry did not open."
tap 'text="Receita"' && wait_for '^Salário$' && tap 'text="Salário"' || fail "The income categories did not show up."
scroll_to '^Salvar$' && tap 'text="Salvar"' && wait_for '^Esconder valores$' || fail "Saving the change did not go back to the list."
finances | grep -q '"cents":1234,"kind":"INCOME","category":"salary"' || fail "The change was not stored."
# The backup, through Android's own file picker.
stored="$(finances)"
scroll_to '^Fazer ou restaurar backup$' && tap 'text="Fazer ou restaurar backup"' && wait_for '^Ainda não há backup' || fail "The Backup screen did not show up."
type_password() {
  scroll_to "^$1\$" && tap "text=\"$1\"" && sleep 1 && adb shell input text "$2" && sleep 1 && hide_keyboard
}
type_password 'Senha do backup' correct-horse && type_password 'Repita a senha' correct-horse || fail "The password fields did not show up."
picture 8-backup
scroll_to '^Escolher onde salvar$' && tap 'text="Escolher onde salvar"' || fail "The button to save the backup did not show up."
wait_for '^jeeves-financas-.*backup$' || fail "Android did not ask where to save the backup."
picture 9-save-backup
tap 'text="(SAVE|Save)"' && wait_for '^Backup salvo' || fail "The backup was not saved."
# With the slash: /sdcard is a link, which find does not follow.
backup_file="$(adb shell 'find /sdcard/ -name "jeeves-financas-*.backup" 2>/dev/null' | tr -d '\r')"
[ -n "$backup_file" ] && [ "$(adb shell head -c 8 "$backup_file" </dev/null)" = JEEVESBK ] || fail "The backup is not where it was saved: $backup_file"
if grep -qa salary <<<"$(adb exec-out cat "$backup_file" | tr -d '\0')"; then fail "The backup can be read without the password."; fi
scroll_to '^Apagar dados de finanças$' && tap 'text="Apagar dados de finanças"' && wait_for '^Apagar todos os dados' || fail "Deleting everything did not ask first."
adb shell am force-stop "$package"
[ "$(finances)" = "$stored" ] || fail "Something was deleted without confirming."
open_app
tap 'text="Finanças"' && scroll_to '^Fazer ou restaurar backup$' && grep -q 'Está em dia' emulator/text.txt || fail "The last backup was not remembered."
tap 'text="Fazer ou restaurar backup"' && scroll_to '^Apagar dados de finanças$' && tap 'text="Apagar dados de finanças"' || fail "The Backup screen did not open again."
wait_for '^Apagar todos os dados' && tap 'text="Apagar tudo"' || fail "Deleting everything could not be confirmed."
sleep 1
if app_sh 'ls no_backup/finances.json' 2>/dev/null | grep -q .; then fail "The money records were not deleted."; fi
scroll_to '^Escolher arquivo$' && tap 'text="Escolher arquivo"' && wait_for '^jeeves-financas-.*backup$' || fail "The backup is not in Android's file picker."
picture 10-choose-backup
tap 'text="jeeves-financas-[^"]*"' && wait_for '^Abrir backup$' || fail "The backup did not ask for the password."
type_password Senha wrong-horse && tap 'text="Abrir backup"' && wait_for '^A senha não confere' || fail "A wrong password was not refused."
type_password Senha correct-horse && tap 'text="Abrir backup"' && wait_for 'com 1 lançamento, de' || fail "The backup did not open."
picture 11-restore
scroll_to '^Restaurar$' && tap 'text="Restaurar"' && wait_for '^Esconder valores$' || fail "Restoring did not go back to the list."
[ "$(finances)" = "$stored" ] || fail "What was restored is not what was stored."
echo "Backup: saved encrypted where the person chose, and restored only with the password."

scroll_to '^Salário$' && tap 'text="Salário"' && wait_for '^Editar lançamento$' || fail "The changed entry did not open."
scroll_to '^Apagar$' && tap 'text="Apagar"' && wait_for '^Apagar este lançamento' || fail "Deleting did not ask first."
picture 12-delete
tap 'text="Apagar lançamento"' && wait_for 'Nenhum lançamento neste mês' || fail "The entry was not deleted."
finances | grep -q '"entries":\[\]' || fail "The deleted entry is still stored."

# Income and a fixed bill: what is left counts both, and paying the bill makes one entry, which can be undone.
set_amount() { tap 'text="Valor por mês"' && wait_for '^Pronto$' && press "$@" && tap 'text="Pronto"' && sleep 1; }
choose_day() { tap "text=\"$1 todo dia\"" && wait_for '^Cancelar$' && tap "text=\"$2\"" && sleep 1; }
scroll_to '^Renda, contas fixas e limites$' && tap 'text="Renda, contas fixas e limites"' && wait_for '^[+] Nova conta fixa$' || fail "The plan of the month did not open."
tap 'text="Renda"' && wait_for '^[+] Nova renda$' && tap 'text="[+] Nova renda"' && wait_for '^Falta: valor, dia$' || fail "The form for the income did not open."
set_amount 5 00 00 0 && wait_for '^R.+5[.]000,00$' && choose_day Entra 5 && wait_for '^Salvar$' && tap 'text="Salvar"' && wait_for '^Dia 5$' || fail "The income was not saved."
tap 'text="Contas"' && wait_for '^[+] Nova conta fixa$' && tap 'text="[+] Nova conta fixa"' && wait_for '^Falta: valor, nome, dia$' || fail "The form for the bill did not open."
tap 'text="Nome"' && wait_for '^Pronto$' && sleep 1 && adb shell input text Aluguel && sleep 1 && hide_keyboard && tap 'text="Pronto"' && sleep 1 && wait_for '^Aluguel$' || fail "The bill could not be named."
tap 'text="Valor por mês"' && wait_for '^Pronto$' && press 1 5 00 00 || fail "The keypad of the bill did not show up."
picture 13-bill-amount
tap 'text="Pronto"' && sleep 1 && choose_day Vence 31 && wait_for '^Salvar$' || fail "The bill could not be filled in."
picture 13-bill
tap 'text="Salvar"' && wait_for '^Dia 31$' || fail "The bill was not saved."
picture 13-plan
tap 'text="Limites"' && tap 'text="[+] Novo limite"' && wait_for '^Limite em qual categoria' && tap 'text="Casa"' && wait_for '^Limite: Casa$' || fail "The form for the limit did not open."
press 1 00 00 0 && wait_for '^Até R.+1[.]000,00 por mês em Casa' && tap 'text="Salvar"' || fail "The limit could not be filled in."
wait_for '^Limites somados$' && finances | grep -q '"limits":.*"category":"home","cents":100000' || fail "The limit was not saved."
adb shell input keyevent BACK
wait_for '^R.+3[.]500,00$' || fail "What is left is not the income minus the bill."
picture 14-summary
paid() { finances | grep -o '"description":"Aluguel"' | wc -l; }
scroll_to '^Aluguel$' && tap 'text="Aluguel"' && wait_for '^Paga$' && [ "$(paid)" -eq 1 ] || fail "Paying the bill did not add one entry."
# Leaving the tab and coming back goes to its top.
tap 'text="Dia"' && tap 'text="Finanças"' && scroll_to '^Passou R.+500,00 do limite$' || fail "The screen did not say that the limit was passed."
picture 15-limit
scroll_to '^Paga: Aluguel$' && tap 'content-desc="Paga: Aluguel"' && wait_for '^Vence ' && [ "$(paid)" -eq 0 ] || fail "Paying the bill could not be undone."

# A made-up statement, through Android's file picker: shown before it is stored, never twice, and undone.
statement="$(dirname "$backup_file")/smoke.ofx"
day=$(adb shell date +%Y%m%d | tr -d '\r')
printf 'OFXHEADER:100\n<OFX><STMTRS><CURDEF>BRL<BANKACCTFROM><BANKID>999<ACCTID>00998877</BANKACCTFROM><BANKTRANLIST>
<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>%s<TRNAMT>-45.90<FITID>1<MEMO>Smoke Market</STMTTRN>
<STMTTRN><TRNTYPE>CREDIT<DTPOSTED>%s<TRNAMT>70.00<FITID>2<MEMO>ESTORNO Smoke Market</STMTTRN></BANKTRANLIST></STMTRS></OFX>' "$day" "$day" > emulator/smoke.ofx
adb push emulator/smoke.ofx "$statement" >/dev/null
adb shell content call --uri content://media --method scan_file --arg "$statement" >/dev/null || true
choose_statement() {
  scroll_to '^Escolher arquivo$' && tap 'text="Escolher arquivo"' && wait_for "^smoke[.]${1:-ofx}\$" && tap "text=\"smoke[.]${1:-ofx}\""
}
scroll_to '^Importar extrato ou fatura$' && tap 'text="Importar extrato ou fatura"' && choose_statement || fail "The statement could not be chosen."
wait_for '^Importar 2 lançamentos$' || fail "The statement was not shown."
finances | grep -q '"entries":\[\]' || fail "Something was stored before confirming."
picture 16-statement
tap 'text="Importar 2 lançamentos"' && wait_for '^2 lançamentos no app[.]$' && finances | grep -q '"cents":4590,"kind":"EXPENSE"' && finances | grep -q '"cents":7000,"kind":"INCOME","category":"other_expense"' || fail "The statement was not imported."
if finances | grep -q 998877; then fail "The number of the account was stored."; fi
choose_statement && wait_for '^Nada novo neste arquivo[.]$' && tap 'text="Fechar"' || fail "The same statement was offered twice."
scroll_to '^Desfazer$' && tap 'text="Desfazer"' && wait_for '^Desfazer esta importação' && tap 'text="Desfazer importação"' || fail "The import could not be undone."
wait_for '^Importação desfeita[.]$' && finances | grep -q '"entries":\[\]' || fail "Undoing the import left something."
echo "Statement: shown before it is stored, imported once, and undone."

# The card bill of C6, made up too: the payment is left out, and nothing of the card is stored.
card_bill="$(dirname "$backup_file")/smoke.csv"
bill_day=$(adb shell date +%d/%m/%Y | tr -d '\r')
printf '%s\n' 'Data de Compra;Nome no Cartão;Final do Cartão;Categoria;Descrição;Parcela;Valor (em US$);Cotação (em R$);Valor (em R$)' \
  "$bill_day;SMOKE HOLDER;9876;Restaurante / Lanchonete / Bar;Smoke Diner;1/3;0;0;84.50" \
  "$bill_day;SMOKE HOLDER;9876;-;PAGAMENTO RECEBIDO;Única;0;0;-500.00" > emulator/smoke.csv
adb push emulator/smoke.csv "$card_bill" >/dev/null
adb shell content call --uri content://media --method scan_file --arg "$card_bill" >/dev/null || true
choose_statement csv && wait_for '^Importar 1 lançamento$' || fail "The card bill was not shown."
picture 17-card-bill
tap 'text="Importar 1 lançamento"' && wait_for '^1 lançamento no app[.]$' && finances | grep -q '"cents":8450,"kind":"EXPENSE","category":"eating_out"' || fail "The card bill was not imported."
if finances | grep -qE 'SMOKE HOLDER|[^0-9a-f]9876[^0-9a-f]'; then fail "The card or its holder was stored."; fi
scroll_to '^Desfazer$' && tap 'text="Desfazer"' && wait_for '^Desfazer esta importação' && tap 'text="Desfazer importação"' && wait_for '^Importação desfeita[.]$' || fail "The card bill could not be undone."
echo "Card bill: purchases with their category, without the payment, and undone."
adb shell am force-stop "$package"
echo damaged | app_write no_backup/finances.json
open_app
tap 'text="Finanças"' && wait_for 'Não foi possível ler os seus dados' || fail "The damaged file was not reported."
tap 'content-desc="Novo lançamento"' && sleep 2 && read_screen || fail "The button to add is gone."
if grep -q '^Gastei ' emulator/text.txt; then fail "A new entry is offered over a damaged file."; fi
picture 18-damaged
[ "$(finances | tr -d '\r')" = damaged ] || fail "The damaged file was changed."
app_sh 'rm no_backup/finances.json'
tap 'text="Tentar de novo"' && wait_for 'Nenhum lançamento neste mês' || fail "Trying again did not read the file again."

# The lock, with a PIN on the phone.
# The app notices it when it is shown again, as after creating one in Android's settings.
adb shell input keyevent HOME
sleep 1
adb shell locksettings set-pin 1234 >/dev/null
open_app
tap 'text="Ajustes"' && scroll_to '^Proteger Finanças$' && tap 'text="Proteger Finanças"' || fail "The protection could not be turned on."
type_pin() { adb shell input text 1234 && adb shell input keyevent ENTER; }
tap 'text="Finanças"' && wait_for '^Finanças do Jeeves$' || fail "Finances opened without asking who it is."
type_pin
wait_for '^Esconder valores$' || fail "Finances did not open with the PIN."
secure_window || fail "The protected screen can be captured."
tap 'content-desc="Novo lançamento"' && wait_for '^Gastei ' && press 5 5 && wait_for '0,55' || fail "The new entry did not open under the lock."
adb shell input keyevent HOME
sleep 2
open_app
wait_for '^Finanças do Jeeves$' || fail "Coming back did not ask again."
# The first one may only close the keyboard.
for _ in 1 2 3; do
  if read_screen && grep -q '^Finanças do Jeeves$' emulator/text.txt; then adb shell input keyevent BACK; fi
  sleep 3
done
wait_for '^Desbloquear$' || fail "Refusing to confirm did not keep the tab closed."
if grep -q '0,55' emulator/text.txt; then fail "The entry shows behind the lock."; fi
tap 'text="Desbloquear"' && wait_for '^Finanças do Jeeves$' && type_pin && wait_for '0,55' || fail "What was being typed was lost."
adb shell locksettings clear --old 1234 >/dev/null
echo "Lock: opens only with the PIN, closes when leaving, and keeps what was being typed."
echo "Finances: adds, changes and deletes without Google, counts income, bills and limits, and leaves a damaged file alone."

# A bill due today, still without Google: the Day screen says how many, and nothing that the lock hides.
adb shell am force-stop "$package"
bill_day=$(adb shell date +%Y-%m-%d | tr -d '\r')
echo "{\"version\":2,\"entries\":[],\"recurring\":[{\"id\":\"b\",\"name\":\"SecretBill\",\"cents\":98765,\"day\":$((10#${bill_day:8:2})),\"kind\":\"EXPENSE\",\"category\":\"home\",\"from\":\"${bill_day:0:7}\"}]}" | app_write no_backup/finances.json
open_app
wait_for '^1 conta vence hoje$' || fail "The bill did not show up on the Day screen."
if grep -qE 'SecretBill|987,65' emulator/text.txt; then fail "The Day screen shows what the lock of Finances hides."; fi
scroll_to '^Vincular Google$' || fail "The Day screen does not offer to link Google."
# The protected window that was just closed takes a moment to leave the screen.
sleep 3
if secure_window; then fail "The Day screen cannot be captured, as if it were Finances."; fi
# This picture comes out black, as a protected window would; these tell which one it is.
adb shell dumpsys window windows > emulator/windows.txt || true
adb shell dumpsys SurfaceFlinger > emulator/surfaces.txt || true
picture 19-today-bills
echo "Bills: counted on the Day screen, without Google and without names or amounts."

# What a read of Google would have stored, with an event starting now.
adb shell am force-stop "$package"
adb shell appops set "$package" SCHEDULE_EXACT_ALARM allow
now=$(adb shell date +%s | tr -d '\r')
today=$(adb shell date +%Y-%m-%d | tr -d '\r')
python3 - "$now" "$today" <<'PY' | app_write no_backup/google.json
import datetime, json, sys
now, today = int(sys.argv[1]) * 1000, datetime.date.fromisoformat(sys.argv[2])
day = lambda n: (today + datetime.timedelta(days=n)).isoformat()
print(json.dumps({
    "readAt": now, "needsReconnect": False, "eventsUntil": day(27),
    "calendars": [{"id": "smoke", "name": "Smoke", "color": "#1565c0", "selected": True}],
    "events": [{"id": "smoke/1", "title": "EmulatorEvent", "start": now, "end": now + 1800000, "allDay": False, "calendarId": "smoke"}],
    "tasks": [{"id": "1", "title": "LateTask", "due": day(-1)}, {"id": "2", "title": "TaskToday", "due": day(0)},
              {"id": "3", "title": "TaskLater", "due": day(5)}, {"id": "4", "title": "TaskUndated", "due": None}]}))
PY
open_app
wait_for '^EmulatorEvent$' || fail "The stored event did not show up on the Day screen."
wait_for 'Mostrando a leitura de' || fail "The failed read did not say that the stored one is showing."
picture 20-today
scroll_to '^LateTask$' || fail "The overdue task did not show up on the Day screen."
scroll_to 'Mais 2 tarefas$' && tap 'text="[^"]*Mais 2 tarefas"' || fail "The other tasks did not show up."
scroll_to '^TaskLater$' || fail "The other tasks did not open."
picture 21-tasks
scroll_to '^TaskUndated$' || fail "The undated task did not show up."
tap 'text="Ajustes"' && wait_for '1 de 1 aparece no app' || fail "Settings did not count the calendar."
picture 22-settings
tap 'text="Calendários"' && wait_for '^Google vinculado\.$' && scroll_to '^Smoke$' || fail "The calendar did not show up in the list."
picture 23-google
tap 'text="Smoke"' && sleep 1
app_sh 'cat no_backup/settings.json' | grep -q '"smoke":false' || fail "Turning a calendar off was not stored."
tap 'text="Smoke"' && sleep 1
echo "The last read is on every screen, without access to the device's calendar."

# The summary, 30 to 90 seconds from now. Only set here: the screens above take long enough for it to
# go off while the calendar is turned off, or to be scheduled again for the next day.
adb shell am force-stop "$package"
summary_time=$(adb shell 'date -d "@$(($(date +%s) + 90))" +%H:%M' | tr -d '\r')
echo "{\"reminders\":{\"enabled\":true,\"morning\":\"$summary_time\",\"evening\":null}}" | app_write no_backup/settings.json
open_app
wait_for '^EmulatorEvent$' || fail "The stored event did not show up before the summary."
# With the app closed (but not force-stopped again, which undoes the alarms).
adb shell input keyevent HOME
delivered=false
for _ in $(seq 1 100); do
  notifications="$(adb shell dumpsys notification --noredact)"
  if grep -q 'Bom dia' <<<"$notifications" && grep -q EmulatorEvent <<<"$notifications"; then
    delivered=true
    break
  fi
  sleep 2
done
$delivered || fail "The $summary_time summary did not arrive with the event."
grep -q '1 conta vence hoje' <<<"$notifications" || fail "The summary did not count the bill."
if grep -qE 'SecretBill|987,65' <<<"$notifications"; then fail "The summary shows what the lock of Finances hides."; fi
# Google cannot be read here: the reminder still goes out, and says that the data is old.
grep -q 'Sem leitura nova: dados de' <<<"$notifications" || fail "The summary did not say that the data is old."
adb shell cmd statusbar expand-notifications
sleep 2
picture 24-notification
adb shell cmd statusbar collapse
alarms() { adb shell dumpsys alarm | grep -c "$package/.ReminderReceiver" || true; }
[ "$(alarms)" -gt 0 ] || fail "The next reminder was not scheduled."
echo "The $summary_time summary tried to read Google, arrived with the stored event, and the next one is scheduled."

# One that Android held back, as if its alarm had not gone off yet: opening the app does not lose it.
adb shell am force-stop "$package"
late_time=$(adb shell 'date -d "@$(($(date +%s) - 120))" +%FT%H:%M' | tr -d '\r')
echo "{\"reminders\":{\"enabled\":true,\"morning\":\"${late_time#*T}\",\"evening\":null},\"scheduled\":\"$late_time\"}" | app_write no_backup/settings.json
summaries() { adb shell dumpsys notification --noredact | grep -c 'Bom dia' || true; }
# Forcing the app to stop also takes its notification away, but not at once.
sleep 3
before=$(summaries)
open_app
late=false
# Android may take until the next minute, or some more.
for _ in $(seq 1 60); do
  if [ "$(summaries)" -gt "$before" ]; then late=true; break; fi
  sleep 2
done
$late || fail "The late summary was lost when the app was opened."
if app_sh 'cat no_backup/settings.json' | grep -q "\"scheduled\":\"$late_time"; then fail "The late summary would go out again."; fi
[ "$(alarms)" -gt 0 ] || fail "After the late summary, the next one was not scheduled."
echo "A late summary still goes out when the app is opened before it."

adb reboot
adb wait-for-device
for _ in $(seq 1 60); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
  sleep 2
done
restored=false
for _ in $(seq 1 30); do
  if [ "$(alarms)" -gt 0 ]; then restored=true; break; fi
  sleep 2
done
$restored || fail "After the restart, the reminder was not scheduled again."
adb shell wm dismiss-keyguard || true
adb shell cmd uimode night yes
open_app
wait_for '^Vincular Google$|^Dia$' || fail "The app did not open after the restart."
picture 25-dark
adb shell cmd uimode night no
echo "After a restart, the reminder is scheduled again."
if grep -q "FATAL EXCEPTION" <<<"$(adb logcat -d)"; then fail "Something crashed."; fi

# The release build: a different signature may be involved, so it is installed from scratch.
adb uninstall "$package" >/dev/null
adb install "$release_apk"
if adb shell run-as "$package" true 2>/dev/null; then fail "The release APK is debuggable."; fi
adb logcat -c
open_app
wait_for '^Vincular Google$' || fail "The first screen of the release APK did not show up."
tap 'text="Vincular Google"' || fail "Button to link Google not found in the release APK."
wait_for 'Resposta do Google: ' || fail "The release APK did not show the failure to link."
picture 26-release
if grep -q "FATAL EXCEPTION" <<<"$(adb logcat -d)"; then fail "The release APK crashed."; fi
echo "Release APK: opens, tries to link and is not debuggable."

adb logcat -d > emulator/logcat.txt || true

#!/usr/bin/env bash
# Smoke test on the emulator:
# 1. installs the APK and opens the app: the Today screen loads and offers to link Google;
# 2. linking Google on an emulator without Google services fails with a message, without
#    freezing the app (the real login can only be tested on a phone);
# 3. with a read of Google stored by the test, the Today screen shows the event, also when a new
#    read fails and after closing and reopening the app;
# 4. the app has no access to the device's calendar;
# 5. turns the reminders on and waits for the summary to arrive with the event;
# 6. with a second APK (release), installs from scratch and checks that the Today screen opens
#    and that the app is not debuggable.
# The app's interface is in Portuguese, and so are the texts expected here.
set -euo pipefail

apk="$1"
release_apk="${2:-}"
package=io.github.rya112.jeeves
mkdir -p emulator

# Dumps the screen to emulator/screen.xml; returns an error if it cannot.
# Keeps the last dump error message in emulator/dump.txt.
dump_screen() {
  adb shell rm -f /sdcard/screen.xml >/dev/null 2>&1 || true
  if adb shell uiautomator dump /sdcard/screen.xml > emulator/dump.txt 2>&1 &&
    adb shell cat /sdcard/screen.xml > emulator/screen.xml.new &&
    grep -q '<hierarchy' emulator/screen.xml.new; then
    mv emulator/screen.xml.new emulator/screen.xml
    return 0
  fi
  return 1
}

# Evaluates an expression in the page through the WebView's DevTools (debug APK) and prints the
# value; without an expression, the visible text. The uiautomator tree does not always get what
# JavaScript adds to the page.
js() {
  local pid
  pid=$(adb shell pidof "$package" | tr -d '\r') || return 1
  [ -n "$pid" ] || return 1
  adb forward tcp:9222 "localabstract:webview_devtools_remote_$pid" >/dev/null || return 1
  node "$(dirname "$0")/webview-text.mjs" 9222 "$@" 2> emulator/text-error.txt
}

# The page text in emulator/text.txt.
read_text() {
  js > emulator/text.txt
}

# Waits until the page text contains the pattern (up to ~60 s).
wait_for() {
  for _ in $(seq 1 30); do
    sleep 2
    read_text || continue
    if grep -q "$1" emulator/text.txt; then return 0; fi
  done
  return 1
}

# Taps the centre of the first element whose node contains the text; dumps the screen again
# until it is found (up to ~20 s), because the accessibility tree lags behind the page text.
tap() {
  local target="$1" bounds
  for _ in $(seq 1 10); do
    if dump_screen; then
      bounds=$(grep -o "<node[^>]*${target}[^>]*>" emulator/screen.xml | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
      # shellcheck disable=SC2086
      set -- $bounds
      if [ "$#" -eq 4 ]; then
        adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
        return 0
      fi
    fi
    sleep 2
  done
  echo "not found on screen: $target"
  return 1
}

open_app() {
  adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1 >/dev/null
}

go_to() {
  js "location.hash = \"#$1\"" >/dev/null || fail "Could not go to #$1."
}

# Scrolls the button with this text into view, so that tap can reach it.
scroll_to_button() {
  js "[...document.querySelectorAll('button')].find((b) => b.textContent.trim() === '$1').scrollIntoView({ block: 'center' })" >/dev/null || true
  sleep 1
}

fail() {
  echo "$1 See the artifacts (screen.xml, today.png, logcat.txt)."
  echo "Last dump: $(cat emulator/dump.txt 2>/dev/null)"
  echo "Page text: $(cat emulator/text.txt emulator/text-error.txt 2>/dev/null)"
  adb exec-out screencap -p > emulator/today.png || true
  adb logcat -d > emulator/logcat.txt || true
  grep -iE 'Capacitor|chromium|Console' emulator/logcat.txt | tail -50 || true
  exit 1
}

adb install -r "$apk"
adb logcat -c
open_app

wait_for 'Vincular Google' || fail "The Today screen (fresh install) did not show up."
# The emulator's screen is narrow (320 px): content wider than it pushes the tab bar off the screen.
fits=$(js 'String(document.documentElement.scrollWidth <= screen.width && document.querySelector(".tabs").getBoundingClientRect().bottom <= innerHeight)')
[ "$fits" = true ] || fail "The Today screen does not fit the width of the display."
echo "Today screen loaded."

# Google: the emulator image does not include Google Play Services.
scroll_to_button 'Vincular Google'
tap 'text="Vincular Google"' || fail "Button to link Google not found."
wait_for 'Não foi possível\|não foi concluído\|não reconheceu' || fail "Linking without Google services did not show the failure."
grep -q 'Resposta do Google: ' emulator/text.txt || fail "The failure did not show what Google answered."
grep 'Resposta do Google: ' emulator/text.txt
echo "Google: without Google services, the app says so and keeps working."

# Calendar: what a read of Google would have stored, with an event starting now.
event=EmulatorEvent
store_read='(() => {
  const now = Date.now();
  const day = new Date(now + 20 * 86400000).toISOString().slice(0, 10);
  localStorage.setItem("jeeves.google", JSON.stringify({
    readAt: new Date(now).toISOString(),
    tasks: [],
    calendars: [{ id: "smoke", name: "Smoke", color: "#1565c0", selected: true }],
    events: [{ id: "smoke/1", title: "'$event'", start: now, end: now + 1800000, allDay: false, calendarId: "smoke" }],
    eventsUntil: day,
    needsReconnect: false,
  }));
  location.reload();
})()'
if grep -q "$event" emulator/text.txt; then fail "Google is not linked but an event showed up."; fi
js "$store_read" >/dev/null || true
wait_for "$event" || fail "The stored event did not show up on the Today screen."
wait_for 'Mostrando a leitura de' || fail "The failed read did not say that the stored one is showing."
go_to google
wait_for 'Smoke' || fail "The calendar did not show up in the list."
go_to today
# Chromium writes the local storage to disk a few seconds later.
sleep 8
adb shell am force-stop "$package"
sleep 2
open_app
wait_for "$event" || fail "The event disappeared after closing and reopening the app."
if grep -qE '(READ|WRITE)_CALENDAR' <<<"$(adb shell dumpsys package "$package")"; then fail "The app asks for the device's calendar."; fi
echo "Calendar: the last read is on the Today screen, also after reopening, without access to the device's calendar."

# Reminders. Permission granted through adb (Android's prompt is a system window) and
# exact alarms allowed, so that the summary arrives on time.
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell appops set "$package" SCHEDULE_EXACT_ALARM allow
go_to reminders
wait_for 'precisa da permissão' || fail "The Reminders screen did not show up."
tap 'text="Ligar avisos"' || fail "Button to turn the reminders on not found."
wait_for 'Avisos ligados' || fail "The reminders did not turn on."

# Summary 2 minutes from now.
set_time='(() => {
  const d = new Date(Date.now() + 120000);
  const time = String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0");
  const input = document.getElementById("morning-time");
  input.value = time;
  input.dispatchEvent(new Event("input", { bubbles: true }));
  document.querySelector(".settings button[type=submit]").scrollIntoView({ block: "center" });
  return time;
})()'
summary_time=$(js "$set_time") || fail "Could not change the summary time."
tap 'text="Salvar"' || fail "Save button not found."
wait_for 'Salvo.' || fail "The summary time was not saved."
scheduled=0
for _ in $(seq 1 10); do
  scheduled=$(js 'Capacitor.Plugins.LocalNotifications.getPending().then((r) => r.notifications.filter((n) => n.id >= 1000 && n.id < 2000).length)' || echo 0)
  [ "$scheduled" -ge 14 ] && break
  sleep 2
done
[ "$scheduled" -ge 14 ] || fail "Only $scheduled reminders scheduled."
echo "Reminders on: $scheduled scheduled; summary set for $summary_time."
delivered=false
for _ in $(seq 1 120); do
  notifications="$(adb shell dumpsys notification --noredact)"
  if grep -q 'Bom dia' <<<"$notifications" && grep -q "$event" <<<"$notifications"; then
    delivered=true
    break
  fi
  sleep 2
done
$delivered || fail "The $summary_time summary did not arrive with the event."
echo "The summary arrived with the event."
# To look at the notification icon.
adb shell cmd statusbar expand-notifications
sleep 2
adb exec-out screencap -p > emulator/notification.png || true
adb shell cmd statusbar collapse
sleep 1

if [ -n "$release_apk" ]; then
  # Different signature: Android only accepts it after uninstalling.
  adb uninstall "$package" >/dev/null
  adb install "$release_apk"
  if adb shell run-as "$package" true 2>/dev/null; then fail "The release APK is debuggable."; fi
  adb logcat -c
  open_app
  # No DevTools in release: reads the screen through the accessibility tree.
  opened=false
  for _ in $(seq 1 30); do
    if dump_screen && grep -q 'Vincular Google' emulator/screen.xml; then opened=true; break; fi
    sleep 2
  done
  $opened || fail "The Today screen of the release APK did not show up."
  echo "Release APK: opens the Today screen and is not debuggable."
fi

adb exec-out screencap -p > emulator/today.png || true
adb logcat -d > emulator/logcat.txt || true

import { Capacitor } from '@capacitor/core';
import { dayInTimeZone, eventsOnDay, timeInTimeZone } from '@jeeves/core';
import { render } from 'preact';
import { useEffect, useState } from 'preact/hooks';
import { App } from './App.tsx';
import { type Tab, TabBar } from './components.tsx';
import { GoogleScreen } from './GoogleScreen.tsx';
import { deviceGoogleAccount, linkGoogle, refreshGoogle } from './google.ts';
import { RemindersScreen } from './RemindersScreen.tsx';
import * as device from './reminders/device.ts';
import { buildPlan, coalesce, reschedule } from './reminders/schedule.ts';
import { SettingsScreen } from './SettingsScreen.tsx';
import { createStorage, visibleEvents } from './storage.ts';
import { TasksScreen } from './TasksScreen.tsx';
import './styles.css';

const isNative = Capacitor.isNativePlatform();
const timeZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone;
/** Today in the device's own time zone. */
const today = () => dayInTimeZone(new Date(), timeZone());
const currentTime = () => timeInTimeZone(new Date(), timeZone());

const storage = createStorage(localStorage);
const account = deviceGoogleAccount();
const getPlan = () => buildPlan(storage, today(), new Date(), timeZone());

const notificationPermission = isNative ? { check: device.notificationPermission, request: device.requestNotificationPermission } : null;
const notifications = { permission: device.notificationPermission, schedule: device.scheduleOnDevice };
/** Redoes the reminders with what is stored; in the browser, nothing to do. */
const redoReminders = coalesce(
  async () => {
    if (isNative) await reschedule(storage, notifications, today(), new Date(), timeZone());
  },
  (e) => console.error('Could not schedule the reminders', e),
);

/** The tab each screen belongs to: the configuration ones are under Settings. */
function tabOf(route: string): Tab {
  if (route === '#tasks') return 'tasks';
  return ['#settings', '#google', '#reminders'].includes(route) ? 'settings' : 'today';
}

function Root() {
  const [route, setRoute] = useState(location.hash);
  const [day, setDay] = useState(today);
  const [time, setTime] = useState(currentTime);
  const [google, setGoogle] = useState(() => storage.google());
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  /** Shows what is stored and redoes the reminders. No network. */
  function show() {
    setDay(today());
    setTime(currentTime());
    setGoogle(storage.google());
    void redoReminders();
  }

  // One read at a time: opening, coming back to the app and "Atualizar" may coincide.
  const [refresh] = useState(() =>
    coalesce(async () => {
      setLoading(true);
      try {
        show();
        const failure = await refreshGoogle(storage, account, today());
        setError(failure?.message ?? null);
        show();
      } finally {
        setLoading(false);
      }
    }),
  );

  useEffect(() => {
    const onRouteChange = () => {
      setRoute(location.hash);
      scrollTo(0, 0);
    };
    // "In 25 minutes" follows the clock with the app open; the day may also turn.
    let shownDay = today();
    const clock = setInterval(() => {
      setTime(currentTime());
      if (today() === shownDay) return;
      shownDay = today();
      void refresh();
    }, 15_000);
    // The calendar and the tasks change outside the app: read again when coming back to it.
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') void refresh();
    };
    addEventListener('hashchange', onRouteChange);
    document.addEventListener('visibilitychange', onVisibilityChange);
    void refresh();
    return () => {
      clearInterval(clock);
      removeEventListener('hashchange', onRouteChange);
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, []);

  /** A settings screen changed something. */
  const onChange = () => {
    setError(null);
    show();
  };

  const link = async () => {
    try {
      await linkGoogle(storage, account, today());
      onChange();
    } catch (e) {
      show();
      // Linked, but the first read failed: the Today screen takes over from the button and says why.
      setError(storage.google() && e instanceof Error ? e.message : null);
      throw e;
    }
  };

  const covered = google?.eventsUntil && day <= google.eventsUntil;
  const events = covered ? eventsOnDay(visibleEvents(google, storage.calendarChoices()), day, timeZone()) : null;

  const screen = () => {
    switch (route) {
      case '#tasks':
        return <TasksScreen day={day} google={google} error={error} />;
      case '#settings':
        return <SettingsScreen storage={storage} google={google} />;
      case '#google':
        return (
          <GoogleScreen
            storage={storage}
            account={account}
            google={google}
            loading={loading}
            link={link}
            onChange={onChange}
            onRefresh={() => void refresh()}
          />
        );
      case '#reminders':
        return (
          <RemindersScreen
            storage={storage}
            notificationPermission={notificationPermission}
            today={day}
            getPlan={getPlan}
            onChange={onChange}
          />
        );
      default:
        return (
          <App
            day={day}
            time={time}
            google={google}
            events={events}
            error={error}
            loading={loading}
            link={link}
            onRefresh={() => void refresh()}
          />
        );
    }
  };
  return (
    <>
      {screen()}
      <TabBar current={tabOf(route)} />
    </>
  );
}

const root = document.getElementById('app');
if (root) render(<Root />, root);

# MedTracker

An Android app for a household to log the medications they give to the people and pets they look after, see one shared history, and get reminders for scheduled doses.

I built it for my own family. We used to keep track in a WhatsApp thread ("did anyone give the dog her pill?"). Now both of our phones see the same records within seconds, along with who gave what and when.

> MedTracker is a personal record-keeping tool. It doesn't give medical advice: it only checks doses against rules the user entered.

<p>
  <img src="docs/screenshots/today.jpg" width="19%" alt="Home: a recipient's Today and schedules">
  <img src="docs/screenshots/schedules.jpg" width="19%" alt="Schedules, filtered to one recipient">
  <img src="docs/screenshots/record.jpg" width="19%" alt="Recording a dose">
  <img src="docs/screenshots/history.jpg" width="19%" alt="Shared history">
  <img src="docs/screenshots/medication.jpg" width="19%" alt="Editing a medication and its icon">
</p>

## What it does

- **Record a dose in a few taps.** Pick who it's for and the medication. The usual dose and the current time fill in, and you can pick another time ("10 min ago", or a custom date and time).
- **Your own rules, never blocking.** Set a minimum gap between doses, a daily maximum, or rules between two medications (for example, "not within 4 hours of each other"). The app warns when a dose would break a rule you set, but recording is always allowed.
- **Schedules.** Fixed-length courses and ongoing schedules, by day part (Morning, Midday, Evening, or once a day), including "once every few days". Doses can change from a given date, and schedules can be paused and resumed.
- **Today view.** For each recipient: the whole day grouped by day part, each dose coloured by its state (due, recorded, missed, skipped), with one-tap Record buttons and a grid of the last 7 days or the whole course.
- **Day-end review.** Doses that weren't recorded are collected so they can be recorded late, skipped, or left as not recorded.
- **Notifications, all opt-in per member.** Dose reminders that stay until they're handled (with Record and Skip buttons in the notification), a last call before a window closes, the day-end review, an alert when a rule would no longer be broken, and quiet hours.
- **Shared household.** Google sign-in. Members are added by email, and every record shows who gave and who recorded it.
- **Details.** Medication icons drawn in code (shape, size and colour, like the real pill), per-recipient default doses, a filterable history with edit tracking and soft delete, and light, dark or system appearance.

## Built with

- **Kotlin** and **Jetpack Compose** (Material 3), single-activity app with Navigation Compose
- **Firebase Authentication** (Google sign-in through Android Credential Manager)
- **Cloud Firestore** for real-time sync between phones, with offline support and [security rules](firestore.rules) that only let household members read or write their household's data
- **Android notifications and alarms**: reminders planned on the phone, with action buttons handled in the background
- **JUnit** tests for the scheduling, rule-checking and notification-planning logic
- Minimum Android version: 8.0 (API 26)

## How it was made

I designed and directed the app, and wrote the code with **Claude Code** (Anthropic's AI coding assistant).

1. **The spec.** I started by writing [spec.pdf](spec.pdf): what the app should do, how it should behave, and the design principles ("warn, never block", "fast logging", "one shared truth").
2. **Versions 1.0 to 3.1.** We built the spec in three phases: recording and history (1.0), schedules (2.0), and notifications (3.0). Version 3.1 came out of a check of the app against the spec.
3. **Versions 3.2 to 3.18.** After the spec was done, my family and I used the app every day on our phones. I kept improving it based on that, beyond what the spec covered. This added, among other things:
   - medication icons
   - relationship rules between medications
   - a redesigned time picker
   - "once every few days" schedules
   - sticky reminders with a Skip button
   - per-member reminder times and day-end review choices
   - state colours on Today
   - an appearance setting

   For each change, I described what I wanted, reviewed mock-up screenshots before anything was built, and tested each release on our phones.

The in-app "What's new" list ([WhatsNew.kt](app/src/main/java/com/yuval/medtracker/ui/WhatsNew.kt)) has the full history, version by version.

## Building it yourself

The Firebase settings file isn't in this repository. To build and run your own copy:

1. Create a Firebase project and add an Android app with the package name `com.yuval.medtracker`, and add your signing key's SHA-1 (Google sign-in needs it).
2. Turn on Google sign-in under Authentication, and create a Firestore database.
3. Publish the rules in [firestore.rules](firestore.rules).
4. Download `google-services.json` into the `app/` folder.
5. Open the project in Android Studio and run it.

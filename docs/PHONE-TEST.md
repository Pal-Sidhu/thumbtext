# Phone test checklist

Do these in order, with **your own number**. Nothing here should touch real customers.
Tick each one. If a step fails, write down exactly what you saw and fix that before moving on.

Nothing in this project has been compiled or run by its author's tools before the first GitHub Actions build, so expect to find at least one small problem. That's what this list is for.

## A. Install

- [ ] The GitHub Actions build is green (Actions tab). If it is red, open the failed step and send the error text to whoever is helping you.
- [ ] Downloaded the APK to the phone and installed it (allow unknown sources when asked).
- [ ] The app opens without crashing.
- [ ] Tapped **Allow SMS and notifications** and accepted both. (If SMS is greyed out: Settings > Apps > Thumbtext > ⋮ > *Allow restricted settings*, then retry.)
- [ ] The screen shows the SMS permission as granted.

## B. Setup

- [ ] Tapped **Generate**: a 32-character topic appears.
- [ ] Tapped **Save**, switched **Listening** on. A notification appears and the status says it's connected/listening.
- [ ] Tapped **Battery settings** and set the app to unrestricted / don't optimise.

## C. Test button

- [ ] Typed **your own** mobile number and tapped **Test**. You receive a text.
- [ ] The log shows one line: time, `…` plus last 3 digits, success.
- [ ] Tapped Test again straight away: it still sends (the test button skips the 10-minute rule).

## D. Real path (from a computer or another phone)

Replace TOPIC with your topic.

- [ ] Normal message arrives as a text and appears in the log:
  `curl -d '{"phone":"YOUR-NUMBER","text":"Hello from curl"}' https://ntfy.sh/TOPIC`
- [ ] Send the **same** command again right away: **no** second text. The log says *same number within 10 minutes*.
- [ ] Text with a line break arrives with the line break:
  `curl -d '{"phone":"YOUR-NUMBER","text":"Line one\nLine two"}' https://ntfy.sh/TOPIC` (wait 10 minutes, or use a second number you own)
- [ ] Bad message is ignored and logged as skipped: `curl -d 'hello' https://ntfy.sh/TOPIC`
- [ ] Missing text is ignored: `curl -d '{"phone":"YOUR-NUMBER"}' https://ntfy.sh/TOPIC`
- [ ] A landline is rejected: `curl -d '{"phone":"0398765432","text":"hi"}' https://ntfy.sh/TOPIC`
- [ ] An overseas number is rejected: `curl -d '{"phone":"+14155552671","text":"hi"}' https://ntfy.sh/TOPIC`

## E. Staying alive

- [ ] Turn on airplane mode for 2 minutes, then off. Send a message: it arrives (the app reconnected).
- [ ] Send a message **while** airplane mode is on, then turn it off: it arrives once the phone is back online (and only once).
- [ ] Restart the phone. Don't open the app. After a minute the listening notification is back, and a curl message still arrives.
- [ ] Leave the phone idle overnight (screen off, not charging is the real test). In the morning, a curl message still arrives.
- [ ] Update the app (install a newer APK over the top): it starts listening again by itself.

## F. Limits

- [ ] After using the app a bit, the log only keeps 20 entries.
- [ ] Optional: confirm the hourly cap by sending to several different numbers you own, or trust the unit tests for this one. Don't test this on real customers.

## G. Only then: Make

Keep your existing Zapier and Make scenarios exactly as they are.

- [ ] Make a **copy** of the scenario (or a new test scenario) that posts to the topic, with **your own number** as the phone.
- [ ] Run it once. You get the text. The first name and line breaks look right.
- [ ] Try a first name with an apostrophe or quote (for example `O'Brien` or `Sam "Sammy"`): the text still arrives. If the log says *not valid JSON*, the Make body isn't escaping properly: use a JSON module or data structure instead of typing JSON by hand.
- [ ] Reply to the text from another phone: the reply goes to your normal messages app, as it should (this app doesn't read replies).
- [ ] Only after all of the above, and a few days of normal use, switch the live scenario over.

## What to send back if something fails

1. Which step (for example "D3").
2. What you saw (screenshot of the app, including the log).
3. Phone model and Android version.
4. For build failures: the red step's error text from GitHub Actions.

# Thumbtext

A small Android app that sends a text message from **your own phone number** when something tells it to.

Something (Make, Zapier, n8n, a script, `curl`) sends a short message to a private [ntfy](https://ntfy.sh) topic. The app listens to that topic and sends the SMS with your phone's normal SIM. That's all it does.

Built for one real job: a new Facebook lead comes in, and the lead gets a text from the business owner's own mobile number within seconds, not from a strange bulk-SMS number.

> **Status: early (v0.1).** Written carefully, but it has not been run on a phone yet. Treat the first week as testing. See [Testing](#testing-before-you-trust-it).

<!-- Screenshots: add them here once you have them.
![Settings screen](docs/screenshots/settings.png)
![Send log](docs/screenshots/log.png)
-->

## How it works

```
Make / Zapier / n8n / curl  --->  ntfy topic (private)  --->  this app  --->  SMS from your SIM
        (sends JSON)              (long random name)         (foreground service)
```

Your automation sends this JSON to the topic:

```json
{"phone": "0412 345 678", "text": "Hi Sam, thanks for your quote request..."}
```

Optional extra field: `"ref": "any-id-you-like"` (letters, numbers, `_ . : -`, up to 64 characters). It is ignored for now and reserved so results can be reported back in a later version. Any other fields are ignored.

## Privacy: what it can and can't do

**It can:**
- Send an SMS (`SEND_SMS` permission) when a valid message arrives.
- Connect to the internet to listen to your ntfy topic (`INTERNET`).
- Show a notification while it is listening (required by Android for a service that stays on).
- Start again after the phone restarts (`RECEIVE_BOOT_COMPLETED`).

**It can't, because it never asks for the permission:**
- Read your text messages (no `READ_SMS`, no `RECEIVE_SMS`).
- Read your contacts or your call log.
- See your location, camera, microphone or other apps.

**What it stores on the phone:** your server and topic, an optional ntfy token, and a log of the last 20 sends. The log holds only the time, the **last 3 digits** of the number, and the result. It never stores the message text or the full number. Rate-limit records use a short one-way fingerprint of each number, not the number itself. Backups are turned off for the app.

**What it sends out:** only the connection to the ntfy server you choose. There are no analytics, ads or other servers.

**Who can see the data in transit:** the message (phone number and text) passes through the ntfy server. On the free public `ntfy.sh` that is a third party. The topic name works like a password, so make it long and random (the app can generate one). If that's not good enough for you, [self-host ntfy](https://docs.ntfy.sh/install/) and put its address in the settings, or use an access token.

## Safety limits (built in)

- Messages that are not valid JSON, or are missing `phone` or `text`, are ignored (and logged as skipped).
- **Australian mobile numbers only** (`04xx xxx xxx`, `+614…`, `614…`). Landlines, 13/1300/1800 numbers and overseas numbers are rejected.
- **Maximum 1 text per number per 10 minutes**, and **maximum 30 texts per hour** in total. These survive restarts, so a loop can't spam anyone.
- The same ntfy message is never sent twice, and messages older than 2 hours are skipped.
- Text must be 1 to 612 characters (up to 5 SMS parts), with no control characters.
- Server address must be `https`.

The in-app **test button** skips the 10-minute rule only, so you can test with your own number. It still counts toward the hourly limit.

## Set up

### 1. Install the app (Android 8.0+)

1. On your phone, open this repo's **Releases** page and download the latest `thumbtext-vX.Y.Z.apk` (or a debug build from the **Actions** tab, under *Artifacts*).
2. Open the file. Android will ask you to allow installs from this source (your browser or Files app). Allow it for this install.
3. Open the app. Tap **Allow SMS and notifications** and accept both.
4. If Android 13 or newer blocks the SMS permission for a sideloaded app: go to **Settings > Apps > Thumbtext > ⋮ (top right) > Allow restricted settings**, then try again.

### 2. Pick your topic

1. In the app, tap **Generate** to make a long random topic name. Don't reuse a topic from anywhere else.
2. Leave the server as `https://ntfy.sh`, or enter your own `https://` ntfy server.
3. Tap **Save**, then switch **Listening** on.
4. Tap **Copy topic address** — you'll paste this into Make or Zapier.

### 3. Stop Android putting it to sleep

Tap **Battery settings** in the app and set Thumbtext to *Unrestricted* / *Don't optimise*. Without this, some phones stop the app after a while.

### 4. Send it a message

**With curl (a good first test):**

```bash
curl -d '{"phone":"0412345678","text":"Test from curl"}' https://ntfy.sh/YOUR-TOPIC
```

**With Make:** add an **HTTP > Make a request** module.
- URL: the topic address you copied.
- Method: `POST`.
- Body type: **Raw**, content type **JSON (application/json)**.
- Build the body with Make's JSON tools (a *Create JSON* module, or map the fields into a data structure) so that names with quotes or line breaks are escaped correctly. If the JSON is invalid, the app skips the message and logs *not valid JSON*.

**With Zapier:** use **Webhooks by Zapier > POST**, payload type **JSON**, with `phone` and `text` fields, to the topic address.

**With n8n or anything else:** send an HTTP `POST` with the JSON as the body.

### 5. Add an access token (optional)

If your topic is protected on a self-hosted server, paste the token (it starts with `tk_`) into the app. Then anyone who guesses the topic still can't use it.

## Things to know

- **"Sent" means your phone handed it to the network, not that it was delivered.** The app can't see delivery receipts without reading SMS state, which it deliberately doesn't do.
- It sends with your phone's **default SMS SIM**. Choosing a SIM would need an extra permission this app avoids.
- Android may show its own prompt if an app sends a lot of texts quickly. That is Android's protection, not a bug.
- This is not for the Google Play Store, which restricts SMS permissions heavily. Install the APK directly.
- iPhone can't do this.
- **Check the law.** Texting people who asked for a quote is normally fine, but rules about marketing messages and opt-outs (for example Australia's Spam Act) depend on what you send. This README is not legal advice.

## Testing before you trust it

A step-by-step phone checklist is in [docs/PHONE-TEST.md](docs/PHONE-TEST.md). Do it with your **own** number before connecting anything live.

## Building it yourself

You need JDK 17 and Android Studio (or just the Android SDK and the included Gradle wrapper).

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/
```

Every push also builds a debug APK in GitHub Actions.

The tests cover number and message checking, the rate limiter, the send pipeline, the ntfy line reader, duplicate detection and settings rules. They run on a normal computer without a phone.

### Making a signed release

Release APKs are built by GitHub Actions when you push a tag like `v0.1.0`. The signing key is never in the repo.

1. Make a key once, on your computer (keep the file safe and backed up; if you lose it, you can't update installed copies):

   ```bash
   keytool -genkeypair -v -keystore release.jks -alias smsrelay \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Turn it into one line of text:

   ```bash
   base64 -w0 release.jks      # on a Mac: base64 -i release.jks
   ```

3. In the GitHub repo go to **Settings > Secrets and variables > Actions** and add four secrets:
   `SIGNING_KEYSTORE_BASE64` (the line from step 2), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` (`smsrelay` above), `SIGNING_KEY_PASSWORD`.

4. Tag and push:

   ```bash
   git tag v0.1.0
   git push origin v0.1.0
   ```

   The workflow fails with a clear message if a secret is missing. The finished APK and a `.sha256` file appear under **Releases**.

Never commit `release.jks`, passwords or topic names. `.gitignore` already blocks keystore files.

## Project layout

- `app/src/main/java/.../` — the app. The core logic (numbers, messages, limits, pipeline) has no Android dependencies so it can be unit tested.
- `app/src/test/java/.../` — unit tests.
- `.github/workflows/` — build and release automation.

## Contributing

Issues and pull requests are welcome. Please don't add permissions beyond `SEND_SMS` without a strong reason and a README update.

## Licence

Apache-2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

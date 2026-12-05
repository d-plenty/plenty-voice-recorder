<p align="center">
  <img src="docs/icon.svg" width="112" alt="Plenty Voice Recorder icon">
</p>

<h1 align="center">Plenty Voice Recorder</h1>

<p align="center">
  <strong>Say it once, keep it.</strong><br>
  Free and open source, for Android. Private by design: no account, no ads, no tracking.
</p>

<p align="center">
  <a href="https://github.com/plentysoftware/plenty-voice-recorder/releases"><img alt="Testing version" src="https://img.shields.io/github/v/release/plentysoftware/plenty-voice-recorder?include_prereleases&label=testing&color=ffcd00"></a>
  <img alt="Android 8.0 or newer" src="https://img.shields.io/badge/Android-8.0%2B-0B6E4F">
  <img alt="Licence: GPL-3.0" src="https://img.shields.io/badge/licence-GPL--3.0-0F1F3A">
  <img alt="No account, no ads, no tracking" src="https://img.shields.io/badge/no%20account%20·%20no%20ads%20·%20no%20tracking-grey">
</p>

<p align="center">
  <a href="https://github.com/plentysoftware/plenty-voice-recorder/releases/latest"><img alt="Download the APK from GitHub" src="docs/badge-download-apk.svg" height="54"></a>
  <a href="https://apps.plentysoftware.org/voice-recorder/#install"><img alt="Get it on F-Droid from the Plenty Apps repo" src="docs/badge-fdroid.svg" height="54"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/plentysoftware/plenty-voice-recorder"><img alt="Get it on Obtainium" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" height="62"></a>
</p>

<p align="center">
  <a href="#install">Get it</a> ·
  <a href="#what-it-does">What it does</a> ·
  <a href="#build">Build it</a> ·
  <a href="#help">Help</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="SECURITY.md">Security</a> ·
  <a href="https://apps.plentysoftware.org/voice-recorder/">Website</a> ·
  <a href="#part-of-plenty-apps">All Plenty apps</a>
</p>


<p align="center">
  <img src="https://apps.plentysoftware.org/voice-recorder/shots/1.webp" width="200" alt="Plenty Voice Recorder: main screen">
  <img src="https://apps.plentysoftware.org/voice-recorder/shots/2.webp" width="200" alt="Plenty Voice Recorder: main screen, dark">
</p>

Plenty Voice Recorder records voice notes, meetings, lectures and ideas in the format you want, writes down what was said on the phone itself (nothing is sent anywhere), keeps recording with the screen off, and can save every recording to your own Plenty Connect server.

> **Testing.** Plenty Voice Recorder is in testing (versions 0.x; the badge above shows the newest). It works, but expect rough edges, and back up anything important. Releases marked "(testing)" may not have been tried on a phone yet.

## What it does

- **One tap to record**: from the app, a Record button on the home screen, or a Record tile in quick settings. Pause, carry on, mark a moment, then save or throw it away. It pauses for a phone call and carries on after.
- **Every format**: M4A (small, plays everywhere), WAV, FLAC (every bit kept, half WAV's size), MP3 and 3GP. Sample rates from 8 to 48 kHz, mono or stereo. Set your defaults, or change any of them for one recording just before it starts.
- **Any microphone**: the phone's own, a wired or USB microphone, or a Bluetooth headset. Background noise reduction and steady volume, if the phone has them.
- **Transcription on the phone**: what's said is written down as you record (or later, for any recording), with OpenAI's Whisper fine-tuned by FUTO and whisper.cpp. Nothing you say leaves the phone. Download English-39, English-74 (recommended) or English-244 with one tap, or import your own model. Turn it on and off while recording to write down just the part you want.
- **Transcripts you can use**: tap a time to play from there, fix a word or delete a line, copy it, share it (to Plenty Notes or any app), or save it as text or subtitles (.srt, .vtt). Search finds words inside transcripts too.
- **Details**: a description, who recorded it and on what, the format, sample rate, channels, bit rate, length, size, when, and (if you switch it on) where.
- **Play back**: a waveform with your markers, skip back and forward, speed from 0.75× to 2×, and skip silence.
- **Trim and cut**: keep just a part, or take a part out. Save it as a new recording, or replace the old one (which goes to the recycle bin for 30 days). The transcript and markers move with the sound.
- **Never lost**: If the phone fills up or the app is closed, what it has so far is saved (WAV, FLAC and MP3 keep everything up to a few seconds before).
- **Name and find**: Give recordings names and descriptions, star the ones that matter, and search them.
- **Share**: Send a recording to another app, or by QR code to a phone nearby (same Wi-Fi, encrypted, no server).
- **Move them all**: Save every recording to a folder as ordinary sound files, or add recordings from one.
- **Plenty Connect**: Every recording saved to your household server (long ones go up in pieces that carry on after a dropped connection), with its transcript and markers, shared with the household or just some people if you like, or kept on this phone only.
- **Plenty Connect**: sync and back up with your household's own server, over an encrypted link. Scan its QR code once and every Plenty app on the phone can join; an app installed later says Welcome back and joins with a tap. Syncs every 15 minutes (or as often as you pick) and a few seconds after you change something.
- **Move your data**: back up to a folder you pick, or send it to another phone by QR code over Wi-Fi.
- **Make it yours** and **Accessibility**: its own colours or the Plenty Apps family colours, any colour from a wheel, corners, spacing, date format, light, dark or true black, text size, contrast and more.
- **Privacy and security**: App lock (fingerprint, PIN or pattern) and Hide from screenshots.
- **For tinkerers**: save your settings as a readable JSON file, bring them into another phone, and see exactly what the app stores.

## Install

| | |
|---|---|
| **F-Droid** (recommended) | Add the Plenty Apps repo: on your phone, open [https://apps.plentysoftware.org/voice-recorder/](https://apps.plentysoftware.org/voice-recorder/) and tap **Add the Plenty Apps repo**, or in F-Droid go to Settings → Repositories → + and paste the link below. Then search for Plenty Voice Recorder. |
| **Obtainium** | [Add Plenty Voice Recorder to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/plentysoftware/plenty-voice-recorder), or add `https://github.com/plentysoftware/plenty-voice-recorder`. |
| **APK** | Download it from [Releases](https://github.com/plentysoftware/plenty-voice-recorder/releases/latest). |

```
https://apps.plentysoftware.org/repo?fingerprint=DA44D65827E471D60B6237021C0DF362D208F990466E1C71A360FDCD469E2A87
```

Every Plenty app is signed with the same key, so all three give you exactly the same app. To check you have the
real thing (SHA-256):

- App signing certificate: `1A:5E:1A:45:D5:A3:11:F2:80:6E:65:D2:73:CE:D9:68:AE:A7:37:F7:D7:0C:9C:5C:8E:B4:BF:E6:2A:45:D8:3B`
- F-Droid repo key: `DA:44:D6:58:27:E4:71:D6:0B:62:37:02:1C:0D:F3:62:D2:08:F9:90:46:6E:1C:71:A3:60:FD:CD:46:9E:2A:87`

## Help

### Plenty Voice Recorder

<details>
<summary><b>Does it keep recording with the screen off?</b></summary>

Yes. It also pauses for a phone call and carries on after, and if the phone fills up or the app is closed, what it has so far is saved.

</details>

<details>
<summary><b>What format are recordings, and how big?</b></summary>

M4A unless you change it (**Settings › Recording**, or for one recording on the recording screen). About a minute of mono speech takes:

| Format | Size a minute | Good for |
|---|---|---|
| M4A, high / standard | about 1 MB / 0.5 MB | almost everything; plays everywhere |
| MP3, high / standard | about 1 MB / 0.5 MB | old players and car stereos |
| FLAC | about 2.5 MB at 44.1 kHz | keeping every bit, at half WAV's size |
| WAV | about 5 MB at 44.1 kHz | editing in other software |
| 3GP | about 0.2 MB | long voice notes on a full phone (always 16 kHz mono) |

Stereo doubles WAV and FLAC and adds half to M4A and MP3. 16 kHz is plenty for speech and a third the size in WAV and FLAC.

</details>

<details>
<summary><b>How does transcription work? Is it private?</b></summary>

It runs entirely on your phone with [whisper.cpp](https://github.com/ggml-org/whisper.cpp) and one of [FUTO's Whisper models](https://keyboard.futo.tech/voice-input-models) (OpenAI's Whisper, fine-tuned to be quick on phones). What you say is never sent anywhere. The first time you record, the app asks if you'd like it; it then needs a model, downloaded once from FUTO in **Settings › Transcription** (English-74, about 80 MB, is recommended; English-39 is quicker, English-244 more accurate). You can also download any of FUTO's models (including other languages) from their site and **Import a model file**.

Words appear a few seconds after they're said. Turn **Start transcribing when recording starts** off to choose when: tap **Transcribe** on the recording screen for just the part you want. Any older recording can be transcribed from its details. If you leave the app, it carries on in the background with a notification.

</details>

<details>
<summary><b>Can I use a Bluetooth headset or another microphone?</b></summary>

Yes. Pick it in **Settings › Recording › Microphone**, or for one recording on the recording screen (choices show when it's connected). A Bluetooth headset records like a phone call: 16 kHz mono at most.

</details>

<details>
<summary><b>Where are my recordings? Can I copy them to my computer?</b></summary>

Inside the app. **Settings › Your data › Save recordings to a folder** saves every recording as an ordinary sound file to a folder you pick (the phone, an SD card, a USB stick or a cloud app), with a list of their names, descriptions, transcripts, markers and stars. You can add recordings from a folder too.

</details>

<details>
<summary><b>How do I send a recording to someone?</b></summary>

Share it to any app, or send it by QR code to a phone nearby on the same Wi-Fi (encrypted, straight from your phone).

</details>

<details>
<summary><b>Are recordings saved to my server?</b></summary>

With Plenty Connect, every recording is saved to your household server with its description, transcript and markers, kept to yourself or shared with the household or some people. Long recordings (WAV and FLAC get big) go up in pieces and carry on after a dropped connection, up to 4 GB each. Recordings from your other phones take no room on this one until you play them.

</details>

### Every Plenty app

The same in every app, so you only learn it once. Also on [the help page](https://apps.plentysoftware.org/help/).

**Getting started**

<details>
<summary><b>Is it really free? What's the catch?</b></summary>

There isn't one. Every Plenty app is free and open source (GPL-3.0): no ads, no account, no analytics, no tracking and nothing to pay for. The code is all on GitHub for anyone to read and check.

</details>

<details>
<summary><b>Do I need a server or an account?</b></summary>

No. Every app works fully on its own phone, offline. **Plenty Connect** is an optional server you can run at home so your phones and your household stay in step and backed up. Nobody needs an account anywhere.

</details>

<details>
<summary><b>Which Android do I need?</b></summary>

Android 8 or newer, on any phone or tablet. No Google Play services needed, so they run on GrapheneOS, CalyxOS, /e/OS and LineageOS too.

</details>

<details>
<summary><b>How do I get updates?</b></summary>

If you installed from the [Plenty F-Droid repo](https://apps.plentysoftware.org/), F-Droid (or Droid-ify, Neo Store) updates them for you. With Obtainium, use the **Add to Obtainium** button on each app's page. From GitHub, download the newest APK from the app's releases and open it: it installs over the old one and keeps everything.

</details>

<details>
<summary><b>Why is it called "testing"?</b></summary>

Versions starting with 0 (like 0.9.0) are testing releases: they work, and people use them every day, but expect the odd rough edge and keep a backup of anything important. Version 1.0 means the app is finished and checked on real phones.

</details>

<details>
<summary><b>Android says the app is from an unknown source, or blocks a setting</b></summary>

That's normal for apps not from the Play Store. Allow your app store (or browser) to install apps when Android asks. On Android 13 and newer, some settings (like being the default phone app, or reading notifications) are blocked for side-loaded apps until you allow them: open **Settings › Apps ›** the app, tap the three dots at the top right, then **Allow restricted settings**, and confirm with your screen lock.

</details>

<details>
<summary><b>I had the apps before December 2026, and now there are two of each</b></summary>

The apps moved to Plenty Software, so each one has a new app ID (`org.plentysoftware.…`; it was `family.plenty.…`) and Android treats it as a new app. Install the new one, bring your things across (join Plenty Connect again, or **Move your data** in the old app and bring it in on the new one), check everything is there, then uninstall the old one. If you used the F-Droid repo, remove the old repo and add the new one: the fingerprint is the same.

</details>

**Your data**

<details>
<summary><b>Where is my data kept? Is any of it sent anywhere?</b></summary>

On your phone. It only leaves when you send it: to your own Plenty Connect server, an account you added (like Nextcloud or Jellyfin), or a person you share with. There is no analytics, crash reporting or advertising ID in any Plenty app.

</details>

<details>
<summary><b>How do I back up?</b></summary>

Open **Settings › Backups and moving**. **Export everything** saves one file with all your data, settings and look, locked with a password if you like: keep it somewhere safe, like a USB stick or a cloud folder. Some apps (Notes, To Do and others) also make automatic backups to a folder you pick. With Plenty Connect, your things are on your server too, and the server backs itself up every night.

</details>

<details>
<summary><b>How do I move to a new phone?</b></summary>

**With Plenty Connect:** install the apps on the new phone and join (scan the QR code in the Plenty Connect app and tap **Join all my apps**, or answer **Use Plenty Connect?** when an app starts for the first time). Everything of yours comes straight down.

**Without a server:** on the old phone, open **Settings › Backups and moving › Move your data › Send to a phone nearby**. On the new phone, open the same app, then **Move your data › Scan another phone's code**. Both phones need the same Wi-Fi (or one phone's hotspot). It's encrypted and goes straight from phone to phone. Or save a file on the old phone and bring it in on the new one.

</details>

<details>
<summary><b>Does bringing something in replace what I have?</b></summary>

No. Bringing things in always adds: anything with the same name is kept twice rather than written over, and nothing you have is removed. With **Export everything**, you tick exactly what comes back.

</details>

<details>
<summary><b>I deleted something by mistake</b></summary>

Look in the app's **Recycle bin** (in Settings, or the app's menu): deleted things wait there for 30 days. With Plenty Connect, an admin can also put back anything deleted in the last 30 days from **Recently deleted** on the server's web page or in the Plenty Connect app, and it comes back on every phone it was on.

</details>

<details>
<summary><b>What does the backup password do? I forgot it.</b></summary>

It locks every automatic backup, so a copied backup is no use to anyone else. It's kept sealed by your phone's secure hardware. If you forget it, backups made with it can't be opened: nobody (us included) can get it back. Set a new one and make a fresh backup straight away.

</details>

**Plenty Connect (optional)**

<details>
<summary><b>How do I join my household's server?</b></summary>

Easiest: install the **Plenty Connect** app, scan the QR code from the server's web page (**Add a device**), then tap **Join all my apps**. Every Plenty app on the phone joins as you. Apps installed later ask **Use Plenty Connect?** when they start, or say **Welcome back**: one tap and they're in. You can also join one app on its own from its **Settings › Plenty Connect › Scan the QR code**.

</details>

<details>
<summary><b>How do I share something with my family?</b></summary>

Join Plenty Connect first. Then open the list, calendar, note, card or recipe and tap **Share** (**Who sees it**), and choose **Shared with family**: **Everyone in the household** or the people you pick, each able to edit or view only. (**On your account** keeps it to yourself on all your phones; **This phone only** keeps it off the server altogether.) You stay the owner: only you can change who it's shared with, or delete it. Taking a share away takes it off their phones. Without a server, you can still send one thing to a phone nearby with a QR code.

</details>

<details>
<summary><b>Something shared with me says "View only"</b></summary>

Whoever shared it chose view only. Ask them to change you to **Can edit**.

</details>

<details>
<summary><b>How do I stop syncing, or leave the server?</b></summary>

In the app's **Settings › Plenty Connect**: **Disconnect this app** stops only that app (your data stays on the server). **Leave the server** takes you off on every phone: choose to keep your data on the server, or have it deleted in 30 days. What's on your phones stays on your phones either way.

</details>

<details>
<summary><b>Is it safe? Who can see my things on the server?</b></summary>

Only you, and the people you share with. The link between phone and server is encrypted (even at home), the data is encrypted on the server's disk, and each app signs every request with its own key. Admins run the server, but each person has their own space.

</details>

<details>
<summary><b>Where do I find the full guide?</b></summary>

The [Plenty Connect guide](https://github.com/plentysoftware/plenty-connect/blob/main/docs/guide.md) covers setting the server up, people and admins, passphrases, phones, sharing, backups, updates, Home Assistant and getting to it away from home.

</details>

**Settings and privacy**

<details>
<summary><b>How do I lock the app?</b></summary>

Open **Settings › Privacy and security › App lock** and choose fingerprint or face, a PIN or a pattern, and how long it stays unlocked after you leave it. The PIN and pattern are kept on the phone as a salted hash. Turn on **Hide from screenshots** there too: it also blanks the app's preview in your recent apps.

</details>

<details>
<summary><b>Every app's settings are in the same order</b></summary>

On purpose: **Search settings**, then the app's own settings, **Make it yours** (colours, dark mode, text size), **Notifications**, **Plenty Connect**, **Backups and moving**, **Privacy and security**, and **Help and About**.

</details>

<details>
<summary><b>Can I copy my look and settings to another app or phone?</b></summary>

Yes: **Settings › Backups and moving › Save my settings to a file**, then bring the file in on the other phone. It holds settings only (colours, layout, accessibility), never your data or anything secret. **Reset settings** puts every setting back without touching your data or app lock.

</details>

<details>
<summary><b>Reminders or notifications come late, or not at all</b></summary>

Some phones close apps in the background to save battery. In the app's settings, allow **Alarms and reminders** if it asks, turn notifications on, and set the app's battery use to **Unrestricted** (**Settings › Apps ›** the app **› Battery**). [dontkillmyapp.com](https://dontkillmyapp.com/) has steps for each phone brand.

</details>

**Problems and ideas**

<details>
<summary><b>The app closed unexpectedly</b></summary>

Sorry about that. The next time you open it, it says so and offers **Copy details**. Those details stay on your phone: nothing is sent anywhere. Paste them into a GitHub issue (or **Settings › Help and About › Send feedback**) and we'll fix it.

</details>

<details>
<summary><b>How do I report a problem or suggest something?</b></summary>

Open an issue on the app's GitHub page (**Issues › New issue**): say what you did, what you expected and what happened, with your app and Android versions. Or email [support@plentysoftware.org](mailto:support@plentysoftware.org). Security problems: please follow the app's **SECURITY.md** instead of a public issue.

</details>

<details>
<summary><b>Can I help?</b></summary>

Yes: report bugs, suggest ideas, or send a pull request. Every app builds with Android Studio from its GitHub repo (see **Build** on its page).

</details>

Still stuck? [Open an issue](https://github.com/plentysoftware/plenty-voice-recorder/issues/new) or email [support@plentysoftware.org](mailto:support@plentysoftware.org).

## Build

```
git clone --recurse-submodules https://github.com/plentysoftware/plenty-voice-recorder
cd plenty-voice-recorder
./gradlew :app:assembleFossDebug
```

The native code (whisper.cpp for transcription, LAME for MP3, in `app/src/main/cpp`) builds with the Android NDK and CMake, which Android Studio installs for you. The **Native** check builds it on a computer and transcribes a test recording with each of FUTO's models.

## Credits

Built on [Fossify Commons](https://github.com/FossifyOrg/Commons) (GPL-3.0). Thank you to the Fossify team and everyone who worked on Simple Mobile Tools before them.

- [whisper.cpp](https://github.com/ggml-org/whisper.cpp) (MIT): transcription on the phone.
- [FUTO's Whisper models](https://keyboard.futo.tech/voice-input-models) (Apache-2.0, fine-tuned from OpenAI's Whisper): downloaded from FUTO only when you choose one. None comes with the app.
- [LAME](https://lame.sourceforge.io) 3.100 (LGPL-2.0): MP3 recording. Its source is in `app/src/main/cpp/lame`.
- [Media3](https://github.com/androidx/media) (Apache-2.0): playing recordings, speed and skip silence.

And the libraries in every Plenty app (Android Jetpack, Material Components, Glide, ZXing and more): [every one, with its licence](https://apps.plentysoftware.org/credits/).

## Privacy

No ads, no account, no analytics, no tracking. Your data stays on your phone, and on your own Plenty Connect server if you join one. Transcription happens on the phone: what you say is never sent anywhere. The only other thing the app ever downloads is a transcription model, from FUTO, when you tap one. Location is only saved with recordings if you switch it on, and is never sent anywhere but your own server.

## Part of Plenty Apps

<p align="center"><a href="https://apps.plentysoftware.org/"><img src="https://apps.plentysoftware.org/brand/plenty-apps-logo.svg" width="300" alt="Plenty Apps"></a></p>

<p align="center">A family of free, open-source, local-first Android apps. Private by design, open for anyone to
check, and built to keep working for years without anyone's cloud.</p>

<p align="center"><a href="https://apps.plentysoftware.org/talk/"><img src="https://apps.plentysoftware.org/brand/icons/talk.svg" width="52" alt="Plenty Talk" title="Plenty Talk"></a> <a href="https://apps.plentysoftware.org/phone/"><img src="https://apps.plentysoftware.org/brand/icons/phone.svg" width="52" alt="Plenty Phone" title="Plenty Phone"></a> <a href="https://apps.plentysoftware.org/messages/"><img src="https://apps.plentysoftware.org/brand/icons/messages.svg" width="52" alt="Plenty Messages" title="Plenty Messages"></a> <a href="https://apps.plentysoftware.org/contacts/"><img src="https://apps.plentysoftware.org/brand/icons/contacts.svg" width="52" alt="Plenty Contacts" title="Plenty Contacts"></a> <a href="https://apps.plentysoftware.org/calendar/"><img src="https://apps.plentysoftware.org/brand/icons/calendar.svg" width="52" alt="Plenty Calendar" title="Plenty Calendar"></a> <a href="https://apps.plentysoftware.org/notes/"><img src="https://apps.plentysoftware.org/brand/icons/notes.svg" width="52" alt="Plenty Notes" title="Plenty Notes"></a> <a href="https://apps.plentysoftware.org/to-do/"><img src="https://apps.plentysoftware.org/brand/icons/to-do.svg" width="52" alt="Plenty To Do" title="Plenty To Do"></a> <a href="https://apps.plentysoftware.org/clock/"><img src="https://apps.plentysoftware.org/brand/icons/clock.svg" width="52" alt="Plenty Clock" title="Plenty Clock"></a> <a href="https://apps.plentysoftware.org/calculator/"><img src="https://apps.plentysoftware.org/brand/icons/calculator.svg" width="52" alt="Plenty Calculator" title="Plenty Calculator"></a> <a href="https://apps.plentysoftware.org/wallet/"><img src="https://apps.plentysoftware.org/brand/icons/wallet.svg" width="52" alt="Plenty Wallet" title="Plenty Wallet"></a> <a href="https://apps.plentysoftware.org/music/"><img src="https://apps.plentysoftware.org/brand/icons/music.svg" width="52" alt="Plenty Music" title="Plenty Music"></a> <a href="https://apps.plentysoftware.org/recipes/"><img src="https://apps.plentysoftware.org/brand/icons/recipes.svg" width="52" alt="Plenty Recipes" title="Plenty Recipes"></a> <a href="https://apps.plentysoftware.org/files/"><img src="https://apps.plentysoftware.org/brand/icons/files.svg" width="52" alt="Plenty Files" title="Plenty Files"></a> <a href="https://apps.plentysoftware.org/weather/"><img src="https://apps.plentysoftware.org/brand/icons/weather.svg" width="52" alt="Plenty Weather" title="Plenty Weather"></a> <a href="https://apps.plentysoftware.org/warranty/"><img src="https://apps.plentysoftware.org/brand/icons/warranty.svg" width="52" alt="Plenty Warranty" title="Plenty Warranty"></a> <a href="https://apps.plentysoftware.org/gallery/"><img src="https://apps.plentysoftware.org/brand/icons/gallery.svg" width="52" alt="Plenty Gallery" title="Plenty Gallery"></a> <a href="https://apps.plentysoftware.org/mail/"><img src="https://apps.plentysoftware.org/brand/icons/mail.svg" width="52" alt="Plenty Mail" title="Plenty Mail"></a> <a href="https://apps.plentysoftware.org/maps/"><img src="https://apps.plentysoftware.org/brand/icons/maps.svg" width="52" alt="Plenty Maps" title="Plenty Maps"></a> <a href="https://apps.plentysoftware.org/plants/"><img src="https://apps.plentysoftware.org/brand/icons/plants.svg" width="52" alt="Plenty Plants" title="Plenty Plants"></a> <a href="https://apps.plentysoftware.org/connect/"><img src="https://apps.plentysoftware.org/brand/icons/connect.svg" width="52" alt="Plenty Connect" title="Plenty Connect"></a></p>

<p align="center"><a href="https://apps.plentysoftware.org/">See all the apps</a> · <a href="https://github.com/plentysoftware/plenty-apps">The shared code</a></p>

## Licence

GPL-3.0. See [LICENSE](LICENSE).

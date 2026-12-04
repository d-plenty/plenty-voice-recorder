# Household check: org.plentysoftware.recorder.debug

## Problems

None found.

## Plenty Connect app first


![Plenty Connect app: joined](shots/001-plenty-connect-app-joined.png)  
Plenty Connect app: joined

- the Plenty Connect app joined the test household


## light


![light: first open 1](shots/002-light-first-open-1.png)  
light: first open 1

![light: first open 2](shots/003-light-first-open-2.png)  
light: first open 2

![light: first open 3](shots/004-light-first-open-3.png)  
light: first open 3

![light: main screen](shots/005-light-main-screen.png)  
light: main screen

![light: tab Record](shots/006-light-tab-record.png)  
light: tab Record

![light: settings](shots/007-light-settings.png)  
light: settings

![Settings > Recording, High (about 1 MB a minute)](shots/008-settings-recording-high-about-1-mb-a-minute.png)  
Settings > Recording, High (about 1 MB a minute)

- Settings > Recording, High (about 1 MB a minute): opened a new screen or dialog

![Settings > Make it yours](shots/009-settings-make-it-yours.png)  
Settings > Make it yours

- Settings > Make it yours: opened a new screen or dialog

![Settings > Accessibility](shots/010-settings-accessibility.png)  
Settings > Accessibility

- Settings > Accessibility: opened a new screen or dialog

![Settings > Language and region](shots/011-settings-language-and-region.png)  
Settings > Language and region

- Settings > Language and region: opened a new screen or dialog

- Settings > Notification settings: opened another app (com.android.settings)

![Settings > About Notification settings](shots/012-settings-about-notification-settings.png)  
Settings > About Notification settings

- Settings > About Notification settings: opened a new screen or dialog

![Settings > Plenty Connect](shots/013-settings-plenty-connect.png)  
Settings > Plenty Connect

- Settings > Plenty Connect: opened a new screen or dialog

![Settings > Your data](shots/014-settings-your-data.png)  
Settings > Your data

- Settings > Your data: opened a new screen or dialog

- Settings > Save recordings to a folder: opened another app (com.google.android.documentsui)

![Settings > About Save recordings to a folder](shots/015-settings-about-save-recordings-to-a-folder.png)  
Settings > About Save recordings to a folder

- Settings > About Save recordings to a folder: opened a new screen or dialog

- Settings > Add recordings from a folder: opened another app (com.google.android.documentsui)

![Settings > About Add recordings from a folder](shots/016-settings-about-add-recordings-from-a-folder.png)  
Settings > About Add recordings from a folder

- Settings > About Add recordings from a folder: opened a new screen or dialog

![Settings > Recycle bin](shots/017-settings-recycle-bin.png)  
Settings > Recycle bin

- Settings > Recycle bin: opened a new screen or dialog

![Settings > About Recycle bin](shots/018-settings-about-recycle-bin.png)  
Settings > About Recycle bin

- Settings > About Recycle bin: opened a new screen or dialog

![Settings > Privacy and security](shots/019-settings-privacy-and-security.png)  
Settings > Privacy and security

- Settings > Privacy and security: opened a new screen or dialog

![Settings > Advanced](shots/020-settings-advanced.png)  
Settings > Advanced

- Settings > Advanced: opened a new screen or dialog

- Settings > Help: opened another app (com.android.chrome)

![Settings > About](shots/021-settings-about.png)  
Settings > About

- Settings > About: opened a new screen or dialog


## Scenarios (checked on the server)


- first install, after the Plenty Connect app: {"devices": [["Google sdk_gphone64_x86_64", "dev__NDVSJnG.", "on", null]], "records": {"recordings": {}}}

![reinstalled: first open 1](shots/022-reinstalled-first-open-1.png)  
reinstalled: first open 1

![reinstalled: first open 2](shots/023-reinstalled-first-open-2.png)  
reinstalled: first open 2

![reinstalled: first open 3](shots/024-reinstalled-first-open-3.png)  
reinstalled: first open 3

![reinstalled: after Use Plenty Connect](shots/025-reinstalled-after-use-plenty-connect.png)  
reinstalled: after Use Plenty Connect

- uninstalled and installed again: {"devices": [["Google sdk_gphone64_x86_64", "dev__NDVSJnG.", "removed", "dev_5IA13vv4NzdM"], ["Google sdk_gphone64_x86_64", "dev_5IA13vv4.", "on", null]], "records": {"recordings": {}}}

![reinstalled: main screen](shots/026-reinstalled-main-screen.png)  
reinstalled: main screen

![left Plenty Connect](shots/027-left-plenty-connect.png)  
left Plenty Connect

- left and joined again: {"devices": [["Google sdk_gphone64_x86_64", "dev__NDVSJnG.", "removed", "dev_5IA13vv4NzdM"], ["Google sdk_gphone64_x86_64", "dev_5IA13vv4.", "on", null]], "records": {"recordings": {}}}
# The test household

- Declan (admin): the app on the emulator joins as him.
- Sam: shares a calendar (Sam's footy), a note (Holiday ideas) and a list (Camping gear) with Declan, can edit;
  keeps a diary note and a text to himself (Declan must not see them).
- The household: Family calendar (with Dinner at Nan's), School terms (a calendar link, from the server),
  Groceries list, a Wi-Fi note (view only), Aunty May (a family contact), a library card in Wallet.
- Declan's old phone (removed from the server): one of each thing for every app, "From your old phone (…)". They must come back.
- Declan's work phone (still on the server): one of each, "From your other phone (…)". They stay that phone's.

## Server log
```
plenty-connect: not set up yet. Open the web page and use this setup code: TEST-HOUS-EHLD
Plenty Connect 0.11.0 on port 8787, data in /tmp/household-sO4LnE
```

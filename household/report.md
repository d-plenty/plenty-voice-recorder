# Household check: org.plentysoftware.recorder.debug

## Problems

- Second phone: the work phone's things were taken over, but that phone is still on the server
Screen: normal, 1080x2400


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

![light: main screen: Play From your old phone (recording)](shots/006-light-main-screen-play-from-your-old-phone-recording.png)  
light: main screen: Play From your old phone (recording)

- light: main screen: opened Play From your old phone (recording)

![light: main screen: Play From your old phone (recording) > Settings](shots/007-light-main-screen-play-from-your-old-phone-recording-setting.png)  
light: main screen: Play From your old phone (recording) > Settings

![light: main screen: Play From your old phone (recording) > Starred (changed)](shots/008-light-main-screen-play-from-your-old-phone-recording-starred.png)  
light: main screen: Play From your old phone (recording) > Starred (changed)

![light: tab Record](shots/009-light-tab-record.png)  
light: tab Record

![light: settings](shots/010-light-settings.png)  
light: settings

![Settings > Recording, High](shots/011-settings-recording-high.png)  
Settings > Recording, High

- Settings > Recording, High: opened a new screen or dialog

![Settings > Make it yours](shots/012-settings-make-it-yours.png)  
Settings > Make it yours

- Settings > Make it yours: opened a new screen or dialog

![Settings > Accessibility](shots/013-settings-accessibility.png)  
Settings > Accessibility

- Settings > Accessibility: opened a new screen or dialog

![Settings > Language and region](shots/014-settings-language-and-region.png)  
Settings > Language and region

- Settings > Language and region: opened a new screen or dialog

- Settings > Notification settings: opened another app (com.android.settings)

![Settings > About Notification settings](shots/015-settings-about-notification-settings.png)  
Settings > About Notification settings

- Settings > About Notification settings: opened a new screen or dialog

![Settings > Plenty Connect](shots/016-settings-plenty-connect.png)  
Settings > Plenty Connect

- Settings > Plenty Connect: opened a new screen or dialog

![Settings > Your data](shots/017-settings-your-data.png)  
Settings > Your data

- Settings > Your data: opened a new screen or dialog

- Settings > Save recordings to a folder: opened another app (com.google.android.documentsui)

![Settings > About Save recordings to a folder](shots/018-settings-about-save-recordings-to-a-folder.png)  
Settings > About Save recordings to a folder

- Settings > About Save recordings to a folder: opened a new screen or dialog

- Settings > Add recordings from a folder: opened another app (com.google.android.documentsui)

![Settings > About Add recordings from a folder](shots/019-settings-about-add-recordings-from-a-folder.png)  
Settings > About Add recordings from a folder

- Settings > About Add recordings from a folder: opened a new screen or dialog

![Settings > Recycle bin](shots/020-settings-recycle-bin.png)  
Settings > Recycle bin

- Settings > Recycle bin: opened a new screen or dialog

![Settings > About Recycle bin](shots/021-settings-about-recycle-bin.png)  
Settings > About Recycle bin

- Settings > About Recycle bin: opened a new screen or dialog

![Settings > Privacy and security](shots/022-settings-privacy-and-security.png)  
Settings > Privacy and security

- Settings > Privacy and security: opened a new screen or dialog

![Settings > Advanced](shots/023-settings-advanced.png)  
Settings > Advanced

- Settings > Advanced: opened a new screen or dialog

- Settings > Help: opened another app (com.android.chrome)

![Settings > About](shots/024-settings-about.png)  
Settings > About

- Settings > About: opened a new screen or dialog


## Scenarios (checked on the server)


- first install, after the Plenty Connect app: {"devices": [["Old Pixel", "dev_SAfM2PO1.", "removed", null], ["Work phone", "dev_BG2sj8SO.", "on", null], ["Google sdk_gphone64_x86_64", "dev_euQGEaFb.", "on", null]], "records": {"recordings": {"(other)": 2}}}

![reinstalled: first open 1](shots/025-reinstalled-first-open-1.png)  
reinstalled: first open 1

![reinstalled: first open 2](shots/026-reinstalled-first-open-2.png)  
reinstalled: first open 2

![reinstalled: first open 3](shots/027-reinstalled-first-open-3.png)  
reinstalled: first open 3

![reinstalled: after Use Plenty Connect](shots/028-reinstalled-after-use-plenty-connect.png)  
reinstalled: after Use Plenty Connect

- uninstalled and installed again: {"devices": [["Old Pixel", "dev_SAfM2PO1.", "removed", null], ["Work phone", "dev_BG2sj8SO.", "on", null], ["Google sdk_gphone64_x86_64", "dev_euQGEaFb.", "removed", "dev_rRBY33VPyA0f"], ["Google sdk_gphone64_x86_64", "dev_rRBY33VP.", "on", null]], "records": {"recordings": {"(other)": 2}}}

![reinstalled: main screen](shots/029-reinstalled-main-screen.png)  
reinstalled: main screen

![Plenty Connect page](shots/030-plenty-connect-page.png)  
Plenty Connect page

![left Plenty Connect](shots/031-left-plenty-connect.png)  
left Plenty Connect

- left and joined again: {"devices": [["Old Pixel", "dev_SAfM2PO1.", "removed", null], ["Work phone", "dev_BG2sj8SO.", "on", null], ["Google sdk_gphone64_x86_64", "dev_euQGEaFb.", "removed", "dev_rRBY33VPyA0f"], ["Google sdk_gphone64_x86_64", "dev_rRBY33VP.", "on", null]], "records": {"recordings": {"(other)": 2}}}
# The test household

- Declan (admin): the app on the emulator joins as him.
- Sam: shares a calendar (Sam's footy), a note (Holiday ideas) and a list (Camping gear) with Declan, can edit;
  keeps a diary note and a text to himself (Declan must not see them).
- The household: Family calendar (with Dinner at Nan's), School terms (a calendar link, from the server),
  Groceries list, a Wi-Fi note (view only), Aunty May (a family contact), a library card in Wallet.
- Declan's old phone (removed from the server): one of each thing for every app, "From your old phone (…)". They must come back.
- Declan's work phone (still on the server): one of each, "From your other phone (…)". They stay that phone's.
- Recordings (with their audio): one from the old phone, one from the work phone, and "Sam's voice memo" shared with Declan, view only.
- Recipes: a meal on the plan with each recipe. Warranty: a warranty. Plants: a home with a plant in it. Files: Declan's settings with two clouds, from the old phone.
- Talk: a contact, a call and a text from each phone (and the same for Contacts, Phone and Messages on their own).

## Server log
```
plenty-connect: not set up yet. Open the web page and use this setup code: TEST-HOUS-EHLD
Plenty Connect 0.16.0 on port 8787, data in /tmp/household-gTgqfk
```

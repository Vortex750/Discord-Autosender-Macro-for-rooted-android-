# VortexXAuto

<p align="center">
  <img src="assets/vortexxauto-icon.svg" width="180" alt="VortexXAuto premium VX app icon">
</p>

A small Android app that posts messages in Discord channels for you, on a timer. You make an instance for each channel, give it messages and a delay, and press Start. It can close Discord when everything is done.

It needs a **rooted** device. Normal phones won't work. Emulators like MuMu Player work if root is turned on in their settings.

## What it does

- One **instance** per channel, each with its own messages, delay, and repeat setting
- Add, edit, and delete instances
- Move instances up and down. The top one has the highest priority
- Turn each instance on or off with its own switch, even while it's running
- Instances are saved, so they're still there next time you open the app
- Waits until Discord is ready, then finds the message box and send button by itself
- Shows whether root is on and whether the macro is running

## How priority works

Every turned-on instance runs on its own timer. If two are due at the same moment, the one higher in the list goes first. The app opens that channel, sends the next message, and moves on. A phone can only show one channel at a time, so instances take turns.

## What you need

- A rooted Android phone, MuMu Player with root on, or a cloud phone that gives you root
- The real Discord app (`com.discord`), already logged in
- Keep the screen on and unlocked while it runs

## Download VortexXAuto

<a href="https://github.com/Vortex750/Discord-Autosender-Macro-for-rooted-android-/releases/latest/download/VortexXAuto.apk"><img src="https://img.shields.io/badge/Download-VortexXAuto.apk-7c3aed?style=for-the-badge&logo=android&logoColor=white" alt="Download VortexXAuto APK"></a>

**[Click here to download the latest APK directly](https://github.com/Vortex750/Discord-Autosender-Macro-for-rooted-android-/releases/latest/download/VortexXAuto.apk).**

Install it on a rooted Android device. This app requires root access; it will not work on a normal, non-rooted phone.

## How to use it

1. Open the app and tap **Check root**. It should say GRANTED. Allow the permission if your root manager asks.
2. Tap **+ Add instance**.
3. Fill in a name, the channel link (in Discord, long-press the channel and tap Copy Link), and your messages, one per line. Plain text only.
4. Set the delay in seconds. Minimum is 10. If you leave it empty, it waits a random 60 to 75 seconds between messages.
5. Set how many times to go through the list, or tick **Repeat forever**. Tap Save.
6. Add more instances if you want. Use Up and Down to set priority, and the switch to turn each one on or off.
7. Tap **Start**. Tap **Stop** to end it.

The run ends when every turned-on instance has finished, or when you turn them all off.

## Known limits

- Not tested on every device. Discord's layout changes, so auto-detect can miss the buttons.
- Android may stop the macro if you swipe the app away. Leave it open.
- Messages are plain text only. Emojis and symbols like `& ( ) ' "` won't type properly.

## Please read

Most servers have rules about how often you can post, and many have slowmode. Posting faster than that can get you muted or banned, and it's your account. Check the rules and set your delay to match. Automating a user account may also go against Discord's terms, so use it at your own risk.

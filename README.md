# VortexXhub

A small Android app that posts your messages in a Discord channel for you, on a timer. You paste a channel link, type your messages, set a delay, and press Start. When it's done it can close Discord.

It needs a **rooted** device. Normal phones won't work. Emulators like MuMu Player work if root is turned on in their settings.

## What it does

- Opens the channel from the link you paste
- Waits until Discord is ready, then finds the message box and send button by itself
- Types and sends each message, waiting between them
- Can repeat a set number of times, or forever until you press Stop
- Can close Discord when it finishes
- Shows whether root is on and whether the macro is running

## What you need

- A rooted Android phone, MuMu Player with root on, or a cloud phone that gives you root
- The real Discord app (`com.discord`), already logged in
- Keep the screen on and unlocked while it runs

## Get the APK

You don't need Android Studio. GitHub builds it.

1. Open the **Actions** tab on this repo.
2. Open the latest **Build APK** run (green check).
3. Scroll to **Artifacts** and download **VortexXhub-apk**.
4. Unzip it. Install `app-debug.apk` on your device.

If no run shows up, click **Build APK**, then **Run workflow**.

## How to use it

1. Open the app and tap **Check root**. It should say GRANTED. Your root manager will ask for permission the first time, so allow it.
2. Paste the channel link. In Discord, long-press the channel and tap Copy Link.
3. Type your messages, one per line. Plain text only. Emojis and symbols like `& ( ) ' "` won't type properly.
4. Set the delay in seconds. Minimum is 10. If you leave it empty, it picks a random wait between 60 and 75 seconds before each message.
5. Set how many times to go through the list, or tick **Repeat forever**.
6. Tap **Start**. Tap **Stop** to end it.

The four backup tap spots at the bottom are for when auto-detect can't find the message box or send button. Leave them empty unless the app tells you it couldn't find them. To get the numbers, turn on Developer options > Pointer location and touch each spot.

## Known limits

- Not tested on every device. Discord's layout changes, so auto-detect may need the backup tap spots.
- Android may stop the macro if you swipe the app away. Leave it open.
- Messages are plain text only.

## Please read

Most servers have rules about how often you can post, and many have slowmode. Posting faster than that can get you muted or banned, and it's your account. Check the rules and set your delay to match. Automating a user account may also go against Discord's terms, so use it at your own risk.

## Change the name or icon

- **Name:** edit `app/src/main/res/values/strings.xml`
- **Icon:** add your image under `app/src/main/res/` as the launcher icon and point to it in `AndroidManifest.xml`

Every change rebuilds the APK on its own.

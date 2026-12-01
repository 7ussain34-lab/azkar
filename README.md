# Huawei Band 9 + iPhone: prayer times and أذكار on your wrist

`iphone/AzkarBand.js` runs in **Scriptable**, a free iPhone app. It uses your
iPhone's location to work out prayer times (offline), then schedules iPhone
notifications. Huawei Health copies them to your band:

| When | On the band |
|---|---|
| 10 min before each prayer | ⏳ العصر بعد 10 د |
| At each prayer time | 🕌 حان الآن وقت صلاة العصر, plus the **next prayer** and how long until it |
| Fajr + 15 min | ☀️ أذكار الصباح in parts: part 1, then the next part every 2 minutes |
| Asr + 15 min | 🌇 أذكار المساء in parts, the same way |
| Any time | Run the script → **Send today's times to band** |

The calculation method is picked for the country you are in (Umm al-Qura in Saudi
Arabia, Dubai in the UAE, Egyptian in Egypt…). Alerts come at the exact minute,
because the iPhone itself sends them.

## Install (once, about 5 minutes)

1. Install **Scriptable** from the App Store (free, by Simon B. Støvring).
2. Open Scriptable → **+** → paste this short installer → tap **▶**:
   ```javascript
   const url = "https://raw.githubusercontent.com/7ussain34-lab/azkar/main/iphone/AzkarBand.js";
   const code = await new Request(url).loadString();
   const fm = module.filename.includes("Mobile Documents") ? FileManager.iCloud() : FileManager.local();
   fm.writeString(module.filename, code);
   const a = new Alert();
   a.title = "Installed ✅";
   a.message = "Close this script (X), open it again, and tap ▶.";
   a.addAction("OK");
   await a.present();
   ```
3. Tap **OK** → **X**. Rename the script **Azkar Band** (tap its name at the top).
4. Open it again and tap **▶**. Allow **Location** and **Notifications**.
   You will see today's times and "✅ … alerts scheduled".
5. **Huawei Health** → your band → **Notifications** → make sure it is on, and that
   **Other** is on (Scriptable is not listed by name).
6. Test: run the script → **Send today's times to band** → lock the iPhone.
   It shows on the band within a few seconds.

## Keep it updated every day (so it follows you when you travel)

iPhone apps can't schedule more than a few days ahead, so let the iPhone run the
script once a day:

1. Open **Shortcuts** → **Automation** → **+** → **Time of Day**.
2. Pick **1:00 AM**, **Daily**, and choose **Run Immediately** → **Next**.
3. **New Blank Automation** → **Add Action** → search **Scriptable** → **Run Script**.
4. Tap **Script** and choose **Azkar Band**. Tap **Show More** and turn off
   **Run In App**. Done.

Optional: add a Scriptable **widget** to your Home Screen and pick **Azkar Band**
to see the next prayer and today's times at a glance.

**Tips**
- Change the settings at the top of the script (method, reminder minutes, azkar
  timing) and run it again.
- If azkar are cut off on the band, lower `chunkChars` (for example 400) and run it again.
- The band only gets notifications while connected to the iPhone over Bluetooth.
- When you land in a new city, open the script once to update the times right away.

## Android phone (Galaxy etc.) + any HUAWEI watch or band (GT, Fit, Band)

The **Azkar Band** app in `android/` does the same on Android, with no daily
automation needed. Install the latest APK from
https://github.com/7ussain34-lab/azkar/releases/latest/download/AzkarBand.apk,
open it, allow Location and Notifications, then in **Huawei Health** → your watch →
**Notifications** turn on **Azkar Band** (or **Other**). On a Galaxy phone also set
Settings → Apps → Azkar Band → Battery → **Unrestricted**.

---

# Azkar Reminders on Telegram (أذكار الصباح والمساء)

Every day, a Telegram bot posts أذكار الصباح **15 minutes after Fajr** and
أذكار المساء **15 minutes after Asr** (Riyadh time, updated daily) to your
Telegram channel. Anyone who joins the channel gets them on Android, iPhone,
Galaxy Watch and Apple Watch.

## Part 1: Telegram (5 minutes, on your phone)

**Create the bot**
1. In Telegram, search **@BotFather** (blue check ✔) and open it.
2. Send `/newbot`.
3. Send a name, for example `Azkar Bot`.
4. Send a username ending in `bot`, for example `azkar_hussain_bot`.
5. BotFather replies with a **token** (looks like `123456789:ABCdef...`). Copy it.

**Create the channel**
1. Tap ✏️ (new message) → **New Channel** → name it, for example `أذكار الصباح والمساء`.
2. Choose **Public** and pick a link, for example `t.me/azkar_hussain`.
   (Private works too; see the end.)
3. Open the channel → tap its name → **Administrators** → **Add Admin** →
   search your bot's username → **Done** / ✓.

## Part 2: GitHub (5 minutes)

1. **Upload the new files.** In your `azkar` repository:
   - Click `send_azkar.py` → ✏️ → select all → paste the new file → **Commit changes**.
   - Open `.github/workflows/azkar.yml` → ✏️ → select all → paste the new file → **Commit changes**.
   - Same for `README.md` (optional).
2. **Make the repository public.** It has to wait before each prayer, and that
   is only free for public repositories. Your token stays hidden.
   **Settings → General** → scroll to the bottom → **Change visibility** → **Public**.
3. **Add two secrets.** **Settings → Secrets and variables → Actions → New repository secret**:
   | Name | Secret |
   |---|---|
   | `TELEGRAM_BOT_TOKEN` | the token from BotFather |
   | `TELEGRAM_CHAT` | `@` + your channel link name, for example `@azkar_hussain` |
4. Delete the old `NTFY_TOPIC` secret (🗑).

## Part 3: Test
**Actions → Azkar reminders → Run workflow → test → Run workflow.**
A "✅ تم الربط بنجاح" message should appear in your channel.
To see the full azkar now, run it again with **sabah-now** or **masa-now**.

## Part 4: Each family member
1. Open the channel link (for example `t.me/azkar_hussain`) → **Join**.
2. Make sure the channel is **not muted** (tap the channel name → 🔔 on).
3. **Galaxy Watch:** Galaxy Wearable → Notifications → turn on **Telegram** and **Show while using phone**.
4. **Apple Watch:** iPhone **Watch** app → Notifications → **Telegram** → Mirror my iPhone.
5. **iPhone at Fajr:** Settings → Focus → **Sleep** → Apps → add **Telegram**.

## Private channel instead of public
Make the bot an admin as above, then post any message in the channel.
On GitHub run the workflow with **find-chat-id**, open the run → **azkar** →
**Post azkar to Telegram**. Copy the number shown (starts with `-100`) and use
it as the `TELEGRAM_CHAT` secret instead of `@name`.

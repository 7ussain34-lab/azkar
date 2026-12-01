# Huawei Band 9: prayer times + أذكار on your wrist

The **Azkar Band** Android app (in `android/`) runs on your phone and sends
these to your band through Huawei Health:

| When | On the band |
|---|---|
| 10 min before each prayer | ⏳ العصر بعد 10 د |
| At each prayer time | 🕌 حان الآن وقت صلاة العصر, plus the **next prayer** and how long until it |
| Fajr + 15 min | ☀️ أذكار الصباح, in a few messages |
| Asr + 15 min | 🌇 أذكار المساء, in a few messages |
| Any time, from the app | Today's times (Fajr, sunrise, Dhuhr, Asr, Maghrib, Isha) + the next prayer |

Times are worked out **on the phone, offline, from your GPS location**. When you
travel, they follow you. The calculation method is picked for the country you are
in: Umm al-Qura in Saudi Arabia, Dubai in the UAE, Egyptian in Egypt, and so on.
You can change the method in the app.

## Install (once, about 5 minutes)

1. On your phone, open
   **https://github.com/7ussain34-lab/azkar/releases/latest/download/AzkarBand.apk**
   and open the downloaded file. Allow "Install unknown apps" for your browser when asked.
2. Open **Azkar Band**. Allow **Location** and **Notifications**.
   Your city and today's times appear.
3. **Huawei Health** → your **HUAWEI Band 9** → **Notifications** → turn it on, then
   turn on **Azkar Band** in the app list.
4. In Azkar Band, tap **2. Don't restrict battery** → **Allow**.
   (Samsung: also Settings → Apps → Azkar Band → Battery → **Unrestricted**.)
5. Tap **3. Allow location all the time**, so the times update when you travel without
   opening the app.
6. Test it: tap **Today's prayer times**. It should show on your band within a few seconds.

**Tips**
- If azkar are cut off on the band, lower **Azkar message size** (for example 400) and tap **Save**.
- The band lists the newest message first, so the azkar parts read top to bottom: (1/5), (2/5)…
- The band only gets notifications while it is connected to the phone over Bluetooth.
  If nothing arrives while you are using the phone, check Huawei Health's notification
  settings for the band.
- The download link works without signing in only if this repository is public.
  If it is private, sign in to GitHub in your phone's browser first.

Each change in `android/` or `azkar.json` builds a new APK automatically
(**Actions → Build band app**). Install it over the old one; your settings stay.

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

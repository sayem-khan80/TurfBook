# TurfBook — Ground Alpha turf booking app (Android)

Customers book 90-minute slots, hold them for 5 minutes, pay with bKash/Nagad/Rocket
**Send Money**, and send the TrxID to the admin on WhatsApp. The admin confirms or
cancels from inside the same app. Everything is free: Firebase **Spark (free) plan**
for the online database and GitHub Actions to build the APK.

Package name (needed in step 1.5): `com.example.turfbook`

## Slots and prices (from the Ground Alpha poster)

| Slot group | Times | Sun–Wed | Thu–Sat |
|---|---|---|---|
| Day | 6:00 AM – 3:50 PM (6 slots) | 2800 | 3300 |
| Evening | 4:00 PM – 12:10 AM (5 slots) | 4000 | 4500 |
| Late night | 12:20 AM – 5:10 AM (3 slots) | 3500 | 4000 |

Slots: 6:00–7:30, 7:40–9:10, 9:20–10:50, 11:00–12:30, 12:40–2:10, 2:20–3:50,
4:00–5:30, 5:40–7:10, 7:20–8:50, 9:00–10:30, 10:40–12:10 AM, 12:20–1:50 AM, 2:00–3:30 AM, 3:40–5:10 AM.

- After-midnight slots belong to the previous evening's booking day (the "Wed" tab shows
  Wed night's 12:20 AM slot, which physically happens early Thursday). They are priced by that day.
- Prices are editable by the admin in **Settings**. The poster shows a "25% OFF" stamp;
  the app treats the poster prices as the final price.
- Location: Hassem Road, Dhaka. The customer app has a **Directions** button (Google Maps).

---

## Setup on a laptop (about 30 minutes, once)

### 1. Free Firebase project
1. <https://console.firebase.google.com> → **Create a project** → name `turfbook` → Analytics **off**.
2. **Build → Authentication → Get started → Sign-in method → Email/Password** → enable the first toggle → Save.
3. **Build → Firestore Database → Create database** → location `asia-south1` (Mumbai) → **Production mode**.
4. Firestore → **Rules** tab → delete everything → paste the whole of `firestore.rules` → **Publish**.
   (Do not skip: this is what stops customers from cheating.)
5. Project settings (gear) → **Add app → Android** → package name `com.example.turfbook` → Register →
   **download `google-services.json`**.

### 2. Build the APK on GitHub (no installs)
1. Unzip `TurfBook.zip`. Put `google-services.json` inside the `app` folder.
2. GitHub → **New repository** → name `turfbook` → **Private** → Create.
3. Click **uploading an existing file** and drag in everything **inside** the TurfBook folder
   (`app`, `.github`, `build.gradle.kts` …, not the folder itself). Commit.
   Check that `.github/workflows/build-apk.yml` is in the repo; if it is missing
   (hidden folders are sometimes skipped), use **Add file → Create new file**, type the path
   `.github/workflows/build-apk.yml`, paste the file's text, and commit.
4. **Actions** tab → **Build APK** → wait about 5 minutes for the green tick.
5. Open the run → **Artifacts** → `turfbook-apk` → unzip → `app-debug.apk`.
6. Upload `app-debug.apk` to Google Drive (or send it to your phone) and install it.
   Android will ask to allow "Install unknown apps".

### 3. Make yourself admin
1. In the app tap **Create account** and register with the admin's phone number.
2. Firebase console → Firestore → `users` → your document → change `role` to `admin` and
   `status` to `approved`.
3. Reopen the app. Admin → **Settings**: facilities, **admin WhatsApp number** (`8801XXXXXXXXX`),
   the **bKash/Nagad number** customers pay to, and check the prices. **Save settings**.

### 4. Test it
1. Register a second account (another phone or email-style number) as a customer.
2. Admin → **Users** → Approve it.
3. Customer → **Book** → Hold a slot → countdown 5:00 → pay form → Submit (WhatsApp opens).
4. Admin → **Requests** → Confirm. Customer sees *Confirmed* and gets 5 coins.

---

## How it works
**Customers** register (name, phone, NID, password) and wait for admin approval. They see all 14
slots per day with price and status, hold one for 5 minutes, pay by send-money, enter the TrxID,
and the slot is locked as *Pending* until the admin decides. Confirmed bookings earn 5 bonus coins
(1 coin = Tk 1) usable on the next booking.

**Admin** tabs: Requests (confirm/cancel), Holds (reject fake holds), Bookings (+ income summary),
Users (approve/block, phone + NID visible), Settings.

**Income policy** (edit in `data/Models.kt`): customer pays slot price + Tk 20 service fee; the turf
company's share is reduced by Tk 20; Tk 40 per booking gross, minus Tk 5 bonus coins.

## Honest limits (good for your student report)
- Money is **not** verified automatically; the admin checks the TrxID/amount in the real
  bKash/Nagad account. That is why every booking needs admin confirmation.
- No SMS OTP: Firebase lists SMS verification as pay-as-you-go only. Approval uses phone + NID checked by a human.
- The 5-minute hold timer uses the phone's clock; the server rules still protect other customers.
- Firebase free plan limits (e.g. about 50k reads / 20k writes per day) are plenty for one turf.
- Debug-signed APK for sharing; not for Play Store.

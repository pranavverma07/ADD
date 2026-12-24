# ADD

See a doctor, get the prescription on your phone, and collect the medicines from a kiosk.

1. A patient books a visit in the app.
2. The doctor writes the prescription in the same app.
3. The patient gets a notification, checks the prescription, orders and pays (payment is simulated).
4. The app shows a QR code. The kiosk scans it and hands out the medicines, once.

Everyday medicines (fever, colds, acidity) can be bought without steps 1 and 2. Medicines that need a
prescription can only be ordered with one. The server checks this, not only the app.

| Folder | What it is |
| --- | --- |
| `app` | The Android app for patients and doctors (Kotlin, Jetpack Compose) |
| `server` | The server and its SQLite database (Kotlin, Ktor), and a kiosk screen for the browser |
| `shared` | The data types that both use |

## Run it

**1. Start the server** on a computer, from this folder (on Windows use `gradlew.bat`):

```bash
./gradlew :server:run --args=--demo
```

It prints its address, the kiosk key, the clinic code and the demo accounts. Data is kept in
`add-pharmacy.db`; delete that file to start again. Leave out `--demo` to start without demo accounts.
If port 7000 is taken, use `--args="--demo --port=7001"`.

**2. Start the app** from Android Studio. On an emulator it finds the server by itself. On a real phone, join
the same Wi-Fi, tap **Server address** on the first screen and enter the address the server printed. If it
cannot connect, allow Java through the computer's firewall.

**3. Open the kiosk screen** at <http://localhost:7000/kiosk> and enter the kiosk key once. The camera only
works on `localhost` or https; on other computers, type the pickup code.

## Show it

Two devices work best: one patient, one doctor.

1. Patient: sign in with `9000000001` / `demo1234`, then **See a doctor**, Dr. Asha Rao, choose a time, book.
2. Doctor: sign in with `DEMO-1` / `demo1234`, open the visit, **Write prescription**, send.
3. Patient: the notification arrives within seconds. Open it, order, pay.
4. Kiosk: scan the QR code and dispense. The patient's screen changes to "collected".
5. Scan the same code again: the kiosk refuses.

## For the kiosk team

A kiosk needs two calls. Both are `POST` with the header `X-Kiosk-Key` and the body `{"code": "ABCD2345"}`.
The QR code contains exactly that code, and a USB scanner that types like a keyboard works too.

| Call | What it does |
| --- | --- |
| `/api/kiosk/lookup` | Returns the order: `orderId`, `firstName`, `status` and `items` (`medicineId`, `name`, `packLabel`, `packs`) |
| `/api/kiosk/dispense` | Marks it as collected and returns it. Hand out the medicines only after this answers 200 |

Errors look like `{"error": "This order has already been collected."}` with status 401 (wrong key), 404
(unknown code) or 409 (already collected or cancelled).

## Tests

```bash
./gradlew :server:test :app:testDebugUnitTest
```

The app test needs no phone. It goes through the real screens against the real server. Add
`-Pscreenshots=/some/folder` to save a picture of every step.

## Before real patients use it

- **Payment** is simulated. A payment gateway belongs in `Clinic.order`.
- **Notifications** arrive within seconds while the app is open and for about 9 minutes after it is closed,
  then every 15 minutes or so. Instant ones need Firebase Cloud Messaging.
- **Medicine data** in `Catalogue.kt` (prices, pack sizes, what needs a prescription) is sample data. A
  pharmacist must check it.
- **Doctors** are only checked with the clinic code. Check their registration with the medical council.
- **https**: the app talks to the server over plain http, which is only acceptable on a private network.

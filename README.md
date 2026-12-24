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
| `server` | A small stand-in for the backend (Kotlin, SQLite). The app tests use it, and it works offline |
| `shared` | The data types that both use |

The backend is in its own repository: [ADD-Backend](https://github.com/pranavverma07/ADD-Backend) (Node.js,
Express, MongoDB). The stand-in answers the same requests in the same way, except for the two calls that refill the kiosk.
A change to the rules has to be made in both.

## Run it

**1. Start the backend** on a computer, in the ADD-Backend folder:

```bash
npm install
```

```bash
npm run demo
```

It prints its address, the kiosk key, the clinic code and the demo accounts. The README there explains how to
keep the data in MongoDB Atlas.

Without internet, start the stand-in from this folder instead (on Windows use `gradlew.bat`). It keeps its
data in `add-pharmacy.db`:

```bash
./gradlew :server:run --args=--demo
```

**2. Start the app** from Android Studio. On an emulator it finds the server by itself. On a real phone, join
the same Wi-Fi, tap **Server address** on the first screen and enter the address the server printed. If it
cannot connect, allow Node.js (or Java) through the computer's firewall.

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

The app test needs no phone. It goes through the real screens against the stand-in server. Add
`-Pscreenshots=/some/folder` to save a picture of every step.

To test the app with ADD-Backend, start `npm run demo` there and pass the kiosk key it prints. Restart the
demo before each run, because the test creates an account:

```bash
./gradlew :app:testDebugUnitTest -Pbackend=http://127.0.0.1:7000 -PkioskKey=KEY
```

## Before real patients use it

- **Payment** is simulated. A payment gateway belongs in `Services/orders.js` of the backend.
- **Notifications** arrive within seconds while the app is open and for about 9 minutes after it is closed,
  then every 15 minutes or so. Instant ones need Firebase Cloud Messaging.
- **Medicine data** in `Services/catalogue.js` of the backend (prices, pack sizes, what needs a prescription) is sample data. A
  pharmacist must check it.
- **Doctors** are only checked with the clinic code. Check their registration with the medical council.
- **https**: the app talks to the server over plain http, which is only acceptable on a private network.

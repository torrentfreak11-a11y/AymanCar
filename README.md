# Ayman Car (Drive Dash)

A free, open-source Android home screen for a car tablet. It turns a spare Android tablet into a dashboard for your car: music, calls, maps, prayer times and more, with an Arabic and English interface.

Built for a Samsung Galaxy Tab A7 in a Toyota Corolla with no factory screen, as a simple alternative to Android Auto.

> The public edition is called **Drive Dash** (`app.drivedash`). Everything personal (name, car, home and work, emergency contacts) is set by each driver in Settings, and nothing personal is included in this repository.

## Screenshots

All screenshots use the built-in demo mode, so they show generic names and data only.

### The status cartouche

Battery with charging, the Eye of Horus, Wi-Fi and mobile data signal in one gold cartouche.

![Status cartouche with battery, Wi-Fi and mobile data](screenshots/status_cartouche_labeled.png)

### More screens

| Messenger speed dial | Phone favourites |
|---|---|
| ![Messenger speed dial](screenshots/messenger.jpg) | ![Phone favourites](screenshots/phone.jpg) |

| Prayer times (dark) | Prayer times (light) |
|---|---|
| ![Prayer times, dark theme](screenshots/prayer_dark.jpg) | ![Prayer times, light theme](screenshots/prayer_light.jpg) |

| Weather clock | Solar clock | Calendar |
|---|---|---|
| ![Weather clock](screenshots/weather.jpg) | ![Solar clock](screenshots/clock_solar.jpg) | ![Calendar](screenshots/calendar.jpg) |

## Features

- **Home dashboard** with big tiles for music, phone, maps and Messenger, plus several clock styles (analog, solar, floating).
- **Prayer times and adhan alerts**, with the Hijri date.
- **Weather** on the home screen.
- **Messenger and phone speed dial.** A call helper (an accessibility service) starts an audio call when you tap a favorite. It only runs when you ask for a call.
- **Music control and lyrics** for whatever app is playing, with album art.
- **Movie recommendations.** Watch cards rotate popular movies for Netflix, Prime Video, Apple TV+, cinemas and coming soon. The lists and images are cached, so they still show offline.
- **Key of life (ankh) power button** in the centre of the screen: one tap turns the screen off, and three quick taps open the shut down and restart menu.
- **Status ring** with the cartouche and Horus-eye status badges.
- **Emergency screen** you fill in yourself (name, ID number, contacts), with a quick button.
- **Demo tour recording** with generic data, so you can show the app without exposing your own details.
- Arabic and English, with the Cairo font.

## Build

Requirements: Android Studio (or JDK 17 and the Android SDK), Android 8.0 (API 26) or newer on the tablet.

```
./gradlew assembleStandardDebug
```

The APK is written to `app/build/outputs/apk/standard/debug/`. On the tablet, open Drive Dash, then Settings, enable music control, and set it as the home screen.

Dependencies: [Shizuku](https://github.com/RikkaApps/Shizuku-API) (optional system features).

## Privacy

Drive Dash keeps your settings on the device. Movie lists, weather and some images are fetched from the internet and cached.

## License

The source code is released under the [MIT License](LICENSE). The Cairo font is under the SIL Open Font License (see `app/src/main/assets/Cairo-OFL.txt`).

The cartouche, Horus-eye and ankh images in `app/src/main/res/drawable-nodpi/` are the author's own artwork and branding, and are **not** covered by the MIT License. All rights reserved.

## Support

If it is useful to you, you can buy the developer a coffee. Set your own link in `coffee_url` if you fork it.

<div align="center">

# Kurasi

[![Download](https://img.shields.io/badge/DOWNLOAD-APK-d2ff00?style=for-the-badge&labelColor=111111)](https://github.com/geronimoeee/kurasi/releases/latest)

![Java 17](https://img.shields.io/badge/Java%2017-111111?style=flat-square&logo=openjdk&logoColor=d2ff00)
![Android](https://img.shields.io/badge/Android-111111?style=flat-square&logo=android&logoColor=d2ff00)
![SQLite](https://img.shields.io/badge/SQLite-111111?style=flat-square&logo=sqlite&logoColor=d2ff00)
![Material 3](https://img.shields.io/badge/Material%203-111111?style=flat-square&logo=materialdesign&logoColor=d2ff00)

**Turn anything you collect into collectible cards with rarity tiers and QR labels.**

</div>

---
Built as the final project for a Mobile Programming course. Native Android with Java and XML, a local SQLite database and no backend. The internet is used to check for and download updates from GitHub Releases, and once by Google Play services to fetch the ML Kit models. Photos are processed on the phone.

The app interface is in Indonesian.

## Screenshots

Taken from an emulator with sample data.

| Binder | Card | Showcase | Menu |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/10-binder.png" width="200" alt="Binder"> | <img src="docs/screenshots/11-card.png" width="200" alt="Card"> | <img src="docs/screenshots/12-showcase.png" width="200" alt="Showcase"> | <img src="docs/screenshots/40-menu.png" width="200" alt="Menu"> |

| QR label | Lend | Loans | Collection check |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/20-label.png" width="200" alt="QR label"> | <img src="docs/screenshots/21-loan-sheet.png" width="200" alt="Lend"> | <img src="docs/screenshots/30-loans.png" width="200" alt="Loans"> | <img src="docs/screenshots/31-audit.png" width="200" alt="Collection check"> |

| Statistics | Wishlist | Collections | PIN lock |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/23-stats.png" width="200" alt="Statistics"> | <img src="docs/screenshots/50-wishlist.png" width="200" alt="Wishlist"> | <img src="docs/screenshots/52-collections.png" width="200" alt="Collections"> | <img src="docs/screenshots/61-lock.png" width="200" alt="PIN lock"> |

| Analytics | Value changes | Sales | Loan receipt |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/32-analytics.png" width="200" alt="Analytics"> | <img src="docs/screenshots/33-analytics-detail.png" width="200" alt="Value changes"> | <img src="docs/screenshots/26-sales.png" width="200" alt="Sales"> | <img src="docs/screenshots/34-receipt.png" width="200" alt="Loan receipt"> |

| Warranties | Timeline |
|:---:|:---:|
| <img src="docs/screenshots/24-warranty.png" width="200" alt="Warranties"> | <img src="docs/screenshots/25-timeline.png" width="200" alt="Timeline"> |

## Highlights

| | Feature | What it does |
| --- | --- | --- |
| 🃏 | **Tiered cards** | Each item gets a score and a tier: Common, Rare, Epic or Legendary |
| 🏷️ | **QR labels** | Print a sticker, stick it on the real item and scan it to open its card |
| 🤝 | **Lending** | Track who borrowed what, with due dates and reminders |
| 📊 | **Statistics** | Spending, current value, monthly budget and value charts |
| ⭐ | **Wishlist** | Target prices, price history and savings |
| 🧾 | **Records** | Value history, receipts, warranties and documents |
| 🔒 | **Security** | PIN and biometric lock, hidden amounts and password-protected backups |
| 📲 | **Move phones** | Send all data to a new phone over the same Wi-Fi by scanning a QR code |

The full feature list, database schema and design notes are in [docs/FITUR.md](docs/FITUR.md) (Indonesian).

## Build

Requires Android Studio, or JDK 17+ with Android SDK 36. Minimum Android version: 7.0 (API 24).

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Release builds use `tools/release.ps1` (see `docs/PEMBARUAN.md`). To try every feature, open Menu, Settings, then load the sample data.

## Sample photos

The sample data photos in `app/src/main/assets/sample` come from Wikimedia Commons under CC0, public domain or CC BY licenses. Author, source and license of each photo are listed in `app/src/main/assets/sample/CREDITS.txt`. They keep their original licenses and are not covered by the copyright below.

## Author

**Kaka Anditya Pambayung** · [Portfolio](https://my-porto-kk.vercel.app) · [GitHub](https://github.com/geronimoeee)

## Copyright

© 2026 Kaka Anditya Pambayung. All rights reserved. The code is published to be viewed and studied; copying, modifying or redistributing it requires written permission. See [LICENSE](LICENSE).

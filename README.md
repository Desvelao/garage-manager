# App

The app's name, id and link are set in `app.properties`, the only place they are written.

Native Android app (Kotlin, Jetpack Compose, Material 3) to keep track of your vehicles, fully offline:

- vehicles, with their mileage history and photo;
- fuel log, with consumption measured between full tanks and fuel cost per km;
- maintenance schedules (by time, distance or both) and service history, with invoices attached;
- expenses, including fuel, services, insurance and ITV costs, in several currencies (never converted);
- insurance policies, ITV inspections, documents (PDFs and photos) and reminders, with due-soon notifications;
- a dashboard, a timeline per vehicle and statistics;
- backup and restore to a ZIP file (see `docs/BACKUP.md`) and CSV export.

Known limitations and design decisions are in `docs/KNOWN_LIMITATIONS.md`.

## Screenshots

<p>
  <img src="docs/screenshots/01-home.png" width="180" alt="Home">
  <img src="docs/screenshots/03-vehicle.png" width="180" alt="Vehicle">
  <img src="docs/screenshots/04-fuel.png" width="180" alt="Fuel">
  <img src="docs/screenshots/05-service.png" width="180" alt="Service">
  <img src="docs/screenshots/06-statistics.png" width="180" alt="Statistics">
</p>

Dark theme:

<p>
  <img src="docs/screenshots/07-home-dark.png" width="180" alt="Home, dark theme">
  <img src="docs/screenshots/08-fuel-dark.png" width="180" alt="Fuel, dark theme">
  <img src="docs/screenshots/09-statistics-dark.png" width="180" alt="Statistics, dark theme">
</p>

More in [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md).

## Download

Signed APKs are attached to each [GitHub Release](https://github.com/Desvelao/garage-manager/releases) with a `SHA256SUMS` file. Verify a download with
`sha256sum -c SHA256SUMS --ignore-missing`. Android asks you to allow installing from your browser or file manager.

Everything builds inside Docker; nothing but Docker (and `make`) is needed on the host.

## Commands

```bash
make image      # build the dev image (once, and after Dockerfile changes)
make check      # unit tests and lint
make release-check  # release build up to R8 shrinking (no keystore needed)
make dev        # debug APK in dist/<app>-<version>-<yyyymmddhhmm>.apk (versionName `<version>-YYYYMMDDHHmm`, versionCode `yyMMddHH`)
make install    # install on a device/emulator
make release    # signed APK and AAB (needs signing, see below)
make help       # every target
```

Without `make`: `docker compose run --rm dev ./gradlew :core:test testDebugUnitTest lint`.
CI runs the same targets with `RUN=` (no Docker wrapper).

## App parameters

The name, id and URL are build parameters. Precedence: `-P` Gradle property, then environment variable, then the
tracked `app.properties`, then the default in `app/build.gradle.kts`.

| Parameter | What it is | Default in `app/build.gradle.kts` (when `app.properties` lacks it) |
|---|---|---|
| `APP_NAME` | the name shown on the phone | `App` |
| `APP_ID` | the application id | `app.garage_manager` |
| `APP_URL` | the project link in About (blank hides it) | `https://example.com` |
| `APP_VERSION_NAME` / `APP_VERSION_CODE` | not in `app.properties`: the release workflow sets them | `0.1.0` / `1` |

```bash
APP_NAME="My App" APP_ID=com.example.myapp make dev
```

## Release signing

Create a keystore inside the container (kept out of git) and `keystore.properties`:

```bash
docker compose run --rm dev bash -c '
  PW=$(head -c 24 /dev/urandom | base64 | tr -dc A-Za-z0-9 | head -c 24)
  keytool -genkeypair -keystore release.jks -alias release -keyalg RSA -keysize 4096 -validity 10000 \
    -dname "CN=Release" -storepass "$PW" -keypass "$PW"
  printf "storeFile=release.jks\nstorePassword=%s\nkeyAlias=release\nkeyPassword=%s\n" "$PW" "$PW" > keystore.properties'
```

Or pass `SIGNING_KEYSTORE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` as environment
variables. A release build without signing details fails on purpose. Back up the keystore: losing it means you
cannot update an installed app.

## Releases

`.github/workflows/release.yml` tests, signs and builds the app on GitHub and publishes a GitHub Release.

1. Add repository secrets: `SIGNING_KEYSTORE_BASE64` (`base64 -w0 release.jks`), `SIGNING_STORE_PASSWORD`,
   `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.
2. Move the `Unreleased` entries in `CHANGELOG.md` under a new `## [x.y.z] - date` heading.
3. Tag and push: `git tag v1.2.3 && git push origin v1.2.3`. Pre-release tags (`v1.2.3-rc.1`, `-beta.N`, `-alpha.N`)
   create a GitHub pre-release.

Release tags use `versionCode = major*1000000 + minor*10000 + patch*100 + step`, where the step is `N` for
`-alpha.N`, `30+N` for `-beta.N`, `60+N` for `-rc.N` (N from 1 to 29) and `99` for the final release, so every tag has
its own code and a pre-release is always below its release. Minor and patch go up to 99. `versionName` is
`1.2.3+<sha>`. Manual runs without a tag get the code just above the latest release in `CHANGELOG.md` (or below
0.1.0 before the first one), so they never block updating to a real release.

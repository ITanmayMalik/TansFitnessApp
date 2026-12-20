# Custom Fitness App

Custom Fitness App is a privacy-first, local-only Android fitness app designed for women in perimenopause and postmenopause. It combines progressive home strength, walking/cardio, mobility, and restorative workouts with a live follow-along animated coach, gamified points and badges, step tracking from the phone sensor, a weekly plan with your chosen training days, and difficulty that adapts to how each workout felt, optional local accountability buddies, and GPS ride/walk tracking using Mapbox's **Faded** map style (`mapbox://styles/tanmaymalik/cmwn3afx4002m01sr80u4bzdl`).

## Build

Open this folder in an Android Studio release that supports Android Gradle Plugin 9.5. Set the Gradle JDK to Java 17 or later and install Android SDK Platform 37.2. The minimum device version is Android 8.0.

```powershell
.\gradlew.bat test assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Mapbox `Faded` Public Key Setup (Optional)

Workout, health, step, calorie, badge, follower, and saved GPS route data is stored locally on your phone. When a public Mapbox token (`pk.…`) is configured, the Track screen loads Mapbox scripts and maps, supplies route coordinates to the map renderer, and makes requests to Mapbox:

1. **At build time**: Add `MAPBOX_PUBLIC_TOKEN=pk.your_token_here` in gitignored `local.properties`, **or**
2. **At runtime (no rebuild needed)**: Open **Track → Mapbox key** or **Profile → Mapbox Public Token** and paste your `pk.…` token.

With an empty token, the Track tab renders a built-in `Faded`-styled vector route map locally. The verification build uses this local mode. Live maps require connectivity when a token is configured.

## On-device data

Room (`alder.db`, schema v1) stores the health profile, equipment, active workout, workout history, GPS routes, daily step logs, and optional local accountability circle under the original `com.alderrhythm.app` application ID so existing data is preserved. DataStore stores rest duration, reduced motion, rest day note, step goal, optional followers toggle, and the local Mapbox public token.

Backup export/import covers the profile, workout history, active workout sets, rest duration, GPS sessions and daily step and calorie logs. The file is unencrypted and contains route locations. If it would exceed the import size limit, the oldest route maps are left out and their totals are kept. Importing keeps existing values on the phone and fills only what is missing. Local buddies, cheers and the other settings are not included. An unsaved GPS route survives rotation and tab navigation while the app process is alive.

## Research & medical guidance

- [Women’s Health Concern / British Menopause Society — Exercise in menopause (Sept 2026)](https://www.womens-health-concern.org/wp-content/uploads/2026/09/29-NEW-WHC-FACTSHEET-Exercise-in-menopause-SEPT2026-B.pdf): recommends strength, walking/steps, and restorative movement, starting with manageable activity and progressing gradually.
- [NHS Physical activity guidelines for adults aged 19 to 64](https://www.nhs.uk/live-well/exercise/physical-activity-guidelines-for-adults-aged-19-to-64/): recommends muscle-strengthening activity on at least two days weekly and building gradually toward 150 minutes of moderate activity (or 75 minutes vigorous) per week. Custom Fitness App treats this as a gradual goal, never a mandatory starting prescription.
- [Royal Osteoporosis Society — Exercising safely for bones](https://theros.org.uk/information-and-support/exercise/how-to-exercise-safely-for-bones/)
- [St George’s University Hospitals NHS — Pelvic organ prolapse](https://www.stgeorges.nhs.uk/service/living-with-and-beyond-cancer-2/supporting-pelvic-health-abdominal-related-concerns-sparc/pelvic-organ-prolapse-saprc/)
- [American Heart Association — Activity and high blood pressure](https://www.heart.org/en/health-topics/high-blood-pressure/changes-you-can-make-to-manage-high-blood-pressure/getting-active-to-control-high-blood-pressure)

Custom Fitness App provides general fitness guidance only. Consult a clinician or pelvic-health physiotherapist for individual medical conditions, bone-density concerns, heart/BP concerns, or pelvic-floor symptoms.

## Animated coach & home catalog

All **35** curated home and historical workout movements feature bespoke sculpted vector animated coach demonstrations with play/pause, stepping, pace (`0.75×`/`1×`), target-muscle highlights, breathing cues, accessible text, and reduced-motion support. Every entry in the extended **586**-exercise home catalog (sourced from [Free Exercise DB at revision a304abf2](https://github.com/yuhonas/free-exercise-db/tree/a304abf2afcf2d2e89db658431f2a1ae52b5ebf1), Unlicense) also resolves to a live animated coach demonstration instead of static photos.

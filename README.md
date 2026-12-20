# SteadyRise

SteadyRise (formerly Alder Rhythm) is an offline Android app for planning and logging home strength, walking/cardio, mobility, and restorative workouts through perimenopause and postmenopause. It adapts structured sessions (warm-up, strength, walking/cardio, balance, mobility, and cool-down) using your local profile, equipment inventory, daily check-ins, and past sets.

## Build

Open this folder in an Android Studio release that supports Android Gradle Plugin 9.5. Set the Gradle JDK to Java 17 or later and install Android SDK Platform 37.2. The minimum device version is Android 8.0.

```powershell
.\gradlew.bat test assembleDebug
```

On macOS or Linux, use `./gradlew test assembleDebug`. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## On-device data

Room stores the health profile, equipment, active workout, and workout history (preserving existing data under the original `com.alderrhythm.app` application ID and `alder.db` database). DataStore stores the rest duration, reduced-motion preference, and rest-day note. The app has no Internet permission. Use the backup options in Profile to export a JSON file with the system file picker. That file contains sensitive information in readable form, so choose where to keep it. Import merges workout history and keeps an existing profile.

## Research & exercise guidance

- [Women’s Health Concern / British Menopause Society — Exercise in menopause (Sept 2026)](https://www.womens-health-concern.org/wp-content/uploads/2026/09/29-NEW-WHC-FACTSHEET-Exercise-in-menopause-SEPT2026-B.pdf): recommends combining strength, walking/steps, and restorative movement, starting with manageable activity and progressing gradually.
- [NHS Physical activity guidelines for adults aged 19 to 64](https://www.nhs.uk/live-well/exercise/physical-activity-guidelines-for-adults-aged-19-to-64/): recommends muscle-strengthening activity on at least two days a week and aiming for 150 minutes of moderate activity (or 75 minutes vigorous) spread across the week. SteadyRise treats this as a gradual individual goal, never a mandatory starting prescription.
- [Royal Osteoporosis Society guidance on exercising safely for bones](https://theros.org.uk/information-and-support/exercise/how-to-exercise-safely-for-bones/)
- [St George’s University Hospitals NHS guidance on pelvic organ prolapse](https://www.stgeorges.nhs.uk/service/living-with-and-beyond-cancer-2/supporting-pelvic-health-abdominal-related-concerns-sparc/pelvic-organ-prolapse-saprc/)
- [American Heart Association guidance on activity and high blood pressure](https://www.heart.org/en/health-topics/high-blood-pressure/changes-you-can-make-to-manage-high-blood-pressure/getting-active-to-control-high-blood-pressure)

SteadyRise provides general fitness guidance only. For individual restrictions, medical conditions, osteoporosis or prior fractures, heart or blood-pressure concerns, or pelvic-floor symptoms, seek advice from a qualified clinician or pelvic-health physiotherapist.

## Animated coach

Every workout movement (including all 29 home and historical definitions) includes an articulated 60 fps animated coach demonstration drawn on-device with Compose Canvas:
- Shows clear studio props (chair, wall, counter, bench, mat, stationary bike), equipment (dumbbells, kettlebell, barbell, elastic resistance band), breathing cues, and synced live form cues.
- Supports play/pause, manual step forward/back, pace toggle (`0.75×` / `1×`), accessible descriptions, written form checklists, and automatic reduced-motion mode (respecting both the in-app toggle and system animator duration scale).

## Reference library & still illustrations

The offline Library contains 586 home exercise entries selected from [Free Exercise DB at revision a304abf2](https://github.com/yuhonas/free-exercise-db/tree/a304abf2afcf2d2e89db658431f2a1ae52b5ebf1), distributed under The Unlicense. Search by name or filter by category, muscle, equipment, or illustration availability (117 of 586 have verified CC0 still illustrations from [Open Exercise Illustrations at revision 2786aefa](https://github.com/hitmanrepo/open-exercise-illustrations/tree/2786aefa4b36a08faeca8114e0d1eb0af3ef6732); unmatched entries are explicitly marked as pending). Still illustrations are AI-generated and have not been reviewed by a qualified coach.

## Dashboard artwork

[alder_training_hero.jpg](app/src/main/res/drawable-nodpi/alder_training_hero.jpg) was created with the built-in ImageGen tool for decorative editorial framing without specific exercise instruction.

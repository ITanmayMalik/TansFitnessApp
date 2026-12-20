# Alder Rhythm

Alder Rhythm is an offline Android app for planning and logging strength workouts through perimenopause and postmenopause. It uses a local profile, equipment inventory, check-ins, and past sets to build a two- or three-day routine.

## Build

Open this folder in an Android Studio release that supports Android Gradle Plugin 9.5. Set the Gradle JDK to Java 17 or later and install Android SDK Platform 37.2. The minimum device version is Android 8.0.

```powershell
.\gradlew.bat test assembleDebug
```

On macOS or Linux, use `./gradlew test assembleDebug`. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## On-device data

Room stores the health profile, equipment, active workout, and workout history. DataStore stores the rest duration. The app has no Internet permission. Use the backup options in Profile to export a JSON file with the system file picker. That file contains sensitive information in readable form, so choose where to keep it. Import merges workout history and keeps an existing profile.

## Exercise guidance

The app provides general fitness guidance. For individual restrictions, including what to do after a fracture or when managing cardiovascular or pelvic floor symptoms, check with your clinician.

- [Royal Osteoporosis Society guidance on exercising safely for bones](https://theros.org.uk/information-and-support/exercise/how-to-exercise-safely-for-bones/)
- [St George’s University Hospitals NHS guidance on pelvic organ prolapse](https://www.stgeorges.nhs.uk/service/living-with-and-beyond-cancer-2/supporting-pelvic-health-abdominal-related-concerns-sparc/pelvic-organ-prolapse-saprc/)
- [American Heart Association guidance on activity and high blood pressure](https://www.heart.org/en/health-topics/high-blood-pressure/changes-you-can-make-to-manage-high-blood-pressure/getting-active-to-control-high-blood-pressure)

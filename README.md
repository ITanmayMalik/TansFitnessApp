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

The offline Library contains home exercise entries selected from [Free Exercise DB at revision a304abf2](https://github.com/yuhonas/free-exercise-db/tree/a304abf2afcf2d2e89db658431f2a1ae52b5ebf1), distributed under The Unlicense. It includes bodyweight training, common home weights and bands, and stationary cardio equipment. Search by name or filter by category, muscle, or equipment. See [catalog attribution and selection criteria](app/src/main/assets/catalog/SOURCE.txt).

New plans and substitutions use home movements and the equipment recorded in the profile. Gym strength stations are excluded. Existing completed history is preserved, and an unfinished workout containing gym-only movements is saved as partial history with its logged sets.

The app provides general fitness guidance. For individual restrictions, including what to do after a fracture or when managing cardiovascular or pelvic floor symptoms, check with your clinician.

- [Royal Osteoporosis Society guidance on exercising safely for bones](https://theros.org.uk/information-and-support/exercise/how-to-exercise-safely-for-bones/)
- [St George’s University Hospitals NHS guidance on pelvic organ prolapse](https://www.stgeorges.nhs.uk/service/living-with-and-beyond-cancer-2/supporting-pelvic-health-abdominal-related-concerns-sparc/pelvic-organ-prolapse-saprc/)
- [American Heart Association guidance on activity and high blood pressure](https://www.heart.org/en/health-topics/high-blood-pressure/changes-you-can-make-to-manage-high-blood-pressure/getting-active-to-control-high-blood-pressure)

## Exercise illustrations

Library rows show illustration availability, and the “With illustrations” filter limits browsing to covered home exercises (117 of 586). Unmatched movements show a visible gap. The bundled media source file records the current coverage.

The bundled still images come from [Open Exercise Illustrations at revision 2786aefa](https://github.com/hitmanrepo/open-exercise-illustrations/tree/2786aefa4b36a08faeca8114e0d1eb0af3ef6732) under CC0. They are AI-generated illustrations that have not been reviewed by a qualified coach. The pose player starts paused, allows manual stepping, and can crossfade between positions. Written exercise instructions remain alongside the images. Source details and the license are bundled under `app/src/main/assets/media`.

## Dashboard artwork

[alder_training_hero.jpg](app/src/main/res/drawable-nodpi/alder_training_hero.jpg) was created with the built-in ImageGen tool.

> Use case photorealistic-natural. Create an original editorial photograph for a wide horizontal fitness dashboard card for women in midlife. A woman about 55 with silver-streaked dark hair, wearing a dusty plum athletic top, sits upright on a workout bench taking a calm rest between sets, looking to the right with relaxed confidence. Waist-up portrait and upper part of bench, subject in the right half. Left half mostly empty dark aubergine studio wall for app text added later. Diffuse morning sidelight in a modern simple studio, blush highlights, rich deep burgundy and purple palette, realistic skin texture and ordinary healthy body. Wide 3:2 frame intended to crop to 2:1, keep head and torso comfortably within central height. No text, logo, watermark or lettering. This is decorative editorial imagery without specific exercise instruction.

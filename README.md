# Krishna Atelier

**A native Android wardrobe with offline virtual try-on.** The fitting room runs a six-model ONNX pipeline on the phone. Paired wardrobe sync and live weather can use the network independently.

[**Open the interactive demo ↗**](https://saikrishna070304.github.io/krishna-atelier/) &nbsp; · &nbsp; [Download the Android preview](https://github.com/saikrishna070304/krishna-atelier/releases/tag/v5.13.29) &nbsp; · &nbsp; [Read the engineering notes](STUDIO29.md)

[![Krishna Atelier comparison with a blue tee on the left and a leather jacket on the right. Open the interactive fitting room.](docs/assets/cover.jpg)](https://saikrishna070304.github.io/krishna-atelier/)

**Try it in a browser.** Switch between the leather jacket, polo and black shirt. Drag the divider or use the arrow keys to see changes at the collar, cuffs and hem. The site displays recorded desktop runs with a fictional subject. The Android app performs local inference.

## The engineering problem

A virtual fitting has to preserve the person while changing the garment. Running multiple diffusion candidates on a phone adds two more constraints. The app needs to cope with memory pressure, and a long fitting needs a way to recover if Android stops it.

| Decision | Implementation |
| --- | --- |
| Keep fitting inputs local | [StudioPhoto](app/src/main/java/com/example/StudioPhoto.kt) prepares pose and garment inputs. [StudioEngine](app/src/main/java/com/example/StudioEngine.kt) encodes, fits and scores three candidates. |
| Avoid repeating work | [ONNX graph rewrites](tools/attention29.py) share keys and values across attention heads. A [bounded cache](app/src/main/java/com/example/StudioDevice.kt) reuses results only when the inputs match. |
| Choose a runtime on the device | [StudioBackend](app/src/main/java/com/example/StudioBackend.kt) evaluates each main model independently. A driver-enabled test must beat CPU time by more than 10% and match the output bytes before the app selects it. |
| Recover from interruptions | [StudioState](app/src/main/java/com/example/StudioState.kt) stores a completed step in private cache. Fingerprints bind it to the fitting inputs. Incomplete checkpoints are rejected. |
| Keep network behavior explicit | [RelayJob](app/src/main/java/com/example/RelayJob.kt) transfers encrypted garment data between paired phones. [Weather](app/src/main/java/com/example/context/ContextSyncService.kt) uses a typed city or permitted location. The fitting gallery stays outside the wardrobe transfer. |

## Evidence from build 29

| Check | Result | Scope |
| --- | --- | --- |
| Targeted Android and Kotlin tests | **22 passed** | Includes a simulated relay, loopback transfer, scheduling, weather, offline controls, image blending, memory profiles and recovery |
| Graph parity | **25 of 25 tensors identical** | 24 garment outputs and one conditional fit on a desktop CPU |
| CPU probe | **41.32 s → 38.11 s** | Single four-thread run per version on a Ryzen 7 260, excluding model loading |
| Image regression | **4 of 4 decoded images identical** | Separate desktop reference set, 28 steps per candidate |

The CPU probe covers part of a single step. Desktop GPU timings did not consistently improve. Full phone latency and physical two-device synchronization remain unverified. This is an experimental release. CPU rendering may take hours, and a simulated fit cannot predict exact sizing.

## Run the app

1. Download the [72 MB portfolio APK](https://github.com/saikrishna070304/krishna-atelier/releases/download/v5.13.29/Krishna-Atelier-Portfolio.apk). Explore the wardrobe, outfit planning and lightweight previews on Android 7 or newer.
2. For offline AI, download the [1.63 GB model ZIP](https://github.com/saikrishna070304/krishna-atelier/releases/download/v5.13.29/Mobile-VTON-Accelerated29.zip). Leave it zipped. Allow about 2 GB of additional free storage for setup.
3. Choose one top or jacket. Open **Portraits → Fitting room → Offline AI**, import the pack and select a full-body portrait. The heavy path requires a 64-bit process, 7,000 MiB total RAM, 5,200 MiB available and a 192 MiB app heap.

The public package installs separately and contains no owner enrollment credential or preconfigured relay. See the [setup and privacy notes](STUDIO29.md) before pairing devices.

## Build from source

Use JDK 21, Android SDK 36.1 and Build Tools 36.0.0. The Gradle wrapper builds an APK with a local model importer.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest --tests '*ConnectedStudioTest' --tests '*StudioEngineTest.tuning' --tests '*StudioEngineTest.encodedPoseCache' --tests '*StudioEngineTest.checkpoint' --tests '*StudioEngineTest.recentFittingsRespectMemoryAndUsage'
```

On Windows use `gradlew.bat`. These focused tests need no private images. The larger regression suite uses local fixtures. [Build and benchmark details](STUDIO29.md) explain the scope of each measurement.

## Credits and licenses

Krishna Atelier integrates and optimizes [Mobile-VTON](https://github.com/tmllab/2026_CVPR_Mobile-VTON) by Wan et al. The Android integration, ONNX conversion tools and engineering tests are included here. Mobile-VTON and its adaptations are shared under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) for noncommercial use. See [third-party notices](NOTICES.md) for model, runtime, font and demo credits.


# Krishna Atelier 5.13 · Accelerated Studio · build 29

## Android portfolio edition

The [GitHub release](https://github.com/saikrishna070304/krishna-atelier/releases/tag/v5.13.29) includes **Krishna-Atelier-Portfolio.apk** and the optional **Mobile-VTON-Accelerated29.zip**. The public app ID is `io.github.saikrishna070304.atelier`. It has separate storage and installs alongside personal editions. Check the release hashes and signer before installation.

Open Home or Studio, select one upper garment, then open Portraits → Fitting room → Offline AI. Choose a full-body portrait and tap Import Mobile-VTON-Accelerated29.zip. Select the build 29 ZIP with the Android file picker. Setup verifies the six weights before replacing the older model files. Set the garment type if needed, then tap Generate offline. Keep the app open and the phone cool. Stop takes effect between model calls. Choose identical inputs and style to resume a cached, interrupted fitting.

## What uses a network

* Try-on runs locally with no web fallback or API key. The app blocks Gemini image generation, hides cloud portrait controls and ignores old Gemini keys. No server participates in fitting. Manual export or sharing remains a separate user action.
* An unpaired installation does not send a wardrobe. Explicitly paired and unpaused phones can transfer garments when Atelier opens. Paired devices exchange garment thumbnails and wardrobe information, including titles, categories, wear counts and laundry status. Pose files and the fitting gallery are outside this transfer. The same garment you use in a fitting can still be part of your synchronized wardrobe.
* The public APK has no owner enrollment digest or hosted relay. For a self-hosted build, use your own local owner setup. Set the Gradle property `atelierOwnerDigest` to the lowercase SHA-256 digest of a private, randomly generated 32-byte owner file. Keep the file private. Import it only on the primary device, then use Settings → Dev Mode and authenticate. On a regular device use Home → Privacy → Connected Devices. Review the connection, pause it or disconnect there. Pairing requires the existing owner setup and pairing code. Wi-Fi mode needs both apps open on the same network. Internet mode needs a configured, working relay and internet access. The periodic Android job requests a 15-minute interval. Battery restrictions, force-stop, metered network settings and the operating system can delay work. No relay was deployed or changed for this update.
* Home → weather and plans → City for live weather → Check city weather uses Open-Meteo. A typed city does not require a location permission. A location-based request uses coarse location with permission. Preset conditions remain available offline.

## Speed and quality

Build 29 shares keys and values across identical heads in 19 garment and 24 fitting self-attention blocks. It retains the existing projection weights, text inputs, 768 × 1024 generation resolution, 28 steps, both guidance branches and three candidates. A 1536 × 64 FP16 tensor takes 192 KiB per head. Keeping one such tensor instead of 14 avoids 13 repeated copies for that operation. This does not eliminate the cost of computing attention scores.

The device profile reads processor information, available cores and frequencies where visible, RAM and heap limits. Full generation requires a 64-bit app process, at least 7000 MiB total RAM, 5200 MiB currently available, and a 192 MiB heap. On Android 10 or later, NNAPI can be tested when the runtime exposes it, total RAM is at least 10500 MiB and available memory is at least 5500 MiB. The app selects a driver-enabled session for each main model only if a measured test call beats the CPU call by more than 10% and the output matches byte for byte. NNAPI can still assign operations to the CPU. This does not guarantee GPU or NPU execution. CPU fallback and thermal pauses remain available.

The fitting room retains up to four selected model results and three encoder outputs in memory, subject to current memory limits. Returning to an exact match skips generation and repeats the finishing pass over the original image. Changing a photo, garment or style prevents a false hit. Clear fittings from memory removes this cache. Temporary recovery checkpoints are separate. The app labels reused results separately from new fittings. Cached runs do not establish the time for a new outfit.

## Verification scope

Twenty-two targeted Android and Kotlin tests passed, including encrypted wardrobe transfer over loopback, a simulated relay, background scheduling, pairing controls, weather parsing, blocking cloud try-on, model installation, checkpoint recovery and exact replay of four fitting results. A separate desktop check retrieved live geocoding and forecast responses from Open-Meteo. Two physical phones and a deployed relay were not used.

On a Ryzen 7 260 laptop, one four-thread ONNX Runtime CPU probe of the two changed models took 41.32 seconds in build 28 and 38.11 seconds in build 29. All 24 garment outputs and the conditional fitting tensor matched exactly. The probe excludes session creation and covers just one garment pass and one conditional fit. It does not cover the other guidance branch, all three candidates, 28 steps or an end-to-end phone run. Apart from the normal variability of one measurement, other build activity on the laptop can affect results. Run tools/benchmark29.py with the reference folder containing fast28, shared29 and the private probe.npz to reproduce this check.

The 28-step desktop comparison used the four original detail fixtures with seed 1634 on a laptop RTX 5050. All four decoded outputs matched their previous raw references exactly. These are single-candidate desktop tests. The black shirt and brown jacket were first in separate processes, taking 57.4 and 46.8 seconds in the diffusion loop. The green polo and white T-shirt took 22.3 and 23.7 seconds. Earlier build 28 runs for green and white took 21.8 and 21.9 seconds. Concurrent builds and initialization affected these timings. There was no consistent GPU speed advantage in this sample. The desktop regression fixtures are private. The website uses an independent synthetic portrait.

The app has not been benchmarked on a physical phone. Under ten minutes for a new fitting is unverified, and CPU generation can still take hours. Skin, garment edges, logos, wrists and sleeve texture can vary. Identical desktop fixtures do not guarantee matching results for every photo or accelerator.

## Building from source

Use JDK 21, Android SDK 36.1, Build Tools 36.0.0 and the included Gradle project. Set KEYSTORE_PATH, STORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD through your own local signing configuration. Run :app:assembleRelease to build the Import edition. The signing key is private. To embed the models, use Python 3.11+ to run tools/embed_models.py with the import APK, Mobile-VTON-Accelerated29.zip and a new unsigned APK path. Align the unsigned output using zipalign -f -P 16 4 and sign with apksigner using signature scheme v2. Verify signature and alignment after signing.

The packaged Android prompt, routing, initial noise and schedule assets are ready to use. To reproduce the model conversions, install NumPy and ONNX, unpack the original compact pack and run the following from the project root. Substitute local paths as needed.

```
python tools/accelerate.py original fast28
python tools/attention29.py fast28 shared29
python tools/pack_accelerated.py original shared29 Mobile-VTON-Accelerated29.zip
```

The last step writes the signed app's model manifest before the Gradle build. The four unchanged weights come from the original folder. For localChain testing, place all six new models under shared29. The benchmark scripts require the desktop reference environment, including the external detail runner and private probe and image fixtures. Only the Android app and model optimization tools are included in this repository. Private test images, probe data, local signing credentials, compiled build caches and model weights are excluded from the source archive. The build 29 model ZIP supplies the weights.

Mobile-VTON by Wan et al. and these adaptations use CC BY-NC-SA 4.0. Noncommercial use only. Preserve attribution and share adaptations under those terms. See app/src/main/assets/vton/NOTICE.txt and [NOTICES.md](NOTICES.md). Other components retain their own licenses.

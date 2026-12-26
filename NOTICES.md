# Attribution and distribution

## Virtual fitting

[Mobile-VTON](https://github.com/tmllab/2026_CVPR_Mobile-VTON/tree/57410f20ac0e1703af795702e10473565feaa711) by Zhenchen Wan, Ce Chen, Runqi Lin, Jiaxin Huang, Tianxi Chen, Yanwu Xu and Tongliang Liu. [Original weights](https://huggingface.co/AndrewChoyCS/Mobile-VTON) and [bundled notice](app/src/main/assets/vton/NOTICE.txt).

The release uses converted ONNX graphs. Changes include static inputs, sequential guidance, removal of unused outputs and query rows, and shared attention tensors. The Mobile-VTON adaptations, model pack, conditioning assets and related inference code are shared under [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-nc-sa/4.0/). Noncommercial use only. Preserve credit and identify changes when redistributing. No endorsement by the authors is implied.

## Bundled components

* [U²-Net](https://github.com/xuebinqin/U-2-Net) by Xuebin Qin et al. [Apache 2.0](app/src/main/assets/U2-LICENSE). See [model notice](app/src/main/assets/Scan-notices.txt).
* OpenCV Zoo MediaPipe pose estimation model. [Apache 2.0](app/src/main/assets/POSE-LICENSE). [Source and checksum](app/src/main/assets/Edition55-notices.txt).
* Microsoft ONNX Runtime 1.22.0. [MIT](app/src/main/assets/ORT-LICENSE).
* ZXing Core 3.5.3. [Apache 2.0](app/src/main/assets/ZXING-LICENSE). [Source and checksum](app/src/main/assets/Edition55-notices.txt).
* Playfair Display and Plus Jakarta Sans. [Playfair Display OFL](licenses/playfairdisplay.txt) and [Plus Jakarta Sans OFL](licenses/plusjakartasans.txt).
* Weather data and geocoding by [Open-Meteo](https://open-meteo.com/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The app maps weather codes to outfit conditions and summarizes forecast rain probability.
* AndroidX, Jetpack Compose, Gradle and other dependencies retain their own licenses. See [build configuration](app/build.gradle.kts) and [dependency catalog](gradle/libs.versions.toml).

## Demo provenance

The web comparison begins with an AI-generated fictional adult model in a blue T-shirt. Each garment result comes from running the build 29 graphs in the desktop reference pipeline, using three 28-step candidates, local scoring and portrait restoration. The selected outputs were encoded as WebP for the browser. The comparison is a recorded example, so visitors do not submit photos or run the models in the browser. The Android home screen is a test capture using an illustrated sample wardrobe. The engineering regression set and owner files are separate and are not distributed.

No blanket license is granted here for unrelated app code, brand assets or third-party works.

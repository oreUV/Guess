# Waymark 2.0 • Free offline Android screen guide

Android 10 or newer. No account, subscription, API key or model download. The APK contains the models, city data and Android inference libraries. Waymark does not request internet, GPS or microphone permission. GeoGuessr still needs its own connection.

[Download Waymark Free for Android](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-Free.apk) · [View the app screen](preview.png)

APK SHA-256 `f965104d1ed80d74817ea500a9524cb74cd41454c37855cea9660cb3641f4dc2`

## Use

1. Install **Waymark-Free.apk**. It uses the original Waymark package and signing certificate, so Android can install it over version 1.0. On first launch, version 2 removes any saved credential from Waymark preferences.
2. Open a GeoGuessr round. In Waymark, leave **Spoken guesses** on and turn up media volume. Install an offline English voice in Android's text-to-speech settings if needed. Android's chosen speech service handles spoken text under its own settings.
3. Tap **Start sharing**, allow notifications and approve Android screen capture. Share only GeoGuessr where offered. Full-screen sharing can include other apps, so stop before switching away. Protected windows may appear blank.
4. Return to the panorama. Landscape orientation works best. Hold a wide view steady for a couple of seconds. The first scan loads the models. Automatic mode checks changed scenes no more than once every 15 seconds.
5. Expand the silent notification for the latest estimate, **Scan** and **Stop**. To read a sign, center it, zoom until the letters are clear and tap **Scan**. Close the shade within three seconds. Manual scans bypass the automatic interval. For manual-only use, turn off automatic scans before sharing.
6. Tap **Stop** when finished. Turning the screen off also ends sharing. Waymark processes frames in memory. Android may retain results in notification history.

## What the estimate means

The image classifier has [55 possible country labels](app/src/main/assets/labels.txt). Outside that set it can guess the wrong country, including for US scenes. A separate Latin-script sign reader can identify additional places. A sign may point to a different town. The local index has 30,605 city and country pairs, plus 189 landmark entries. **City landmark** names a reference in that city. **Sign mentions** means Waymark recognized the landmark name in text. Neither proves the distance to the camera. No street-level coordinates are inferred.

The converted visual classifier's first choice matched 245 of 400 labeled test images (61.25%) in the [source dataset's test split](https://huggingface.co/datasets/moondream/geoguessr-countries-finetune). This desktop model-only benchmark uses full images resized to 384 × 224 with bilinear filtering, ImageNet normalization and no sign lookup. Gameplay overlays, portrait cropping, unfamiliar countries and device performance can affect results. The benchmark does not measure city or landmark accuracy.

## Build and verification

The bundled Android project uses AGP 8.7.3. With Android SDK 35, JDK 17 and Gradle 8.9 installed, run `gradle :app:assembleDebug :app:testDebugUnitTest`. Tests use JUnit and Robolectric. The alternative standalone Linux build needs SDK Platform 35, Build Tools 35.0.0, JDK 17, zip and unzip. Set ANDROID_HOME and run `./build-apk.sh`. The result is build/Waymark.apk. The script generates a development key in ~/.android. Source builds use a different certificate and cannot update a prebuilt APK in place.

The optional desktop smoke test uses the Java desktop ONNX Runtime 1.22.0 jar. Set ORT_JAR to its path, then run from the project root in Bash.

```bash
mkdir -p build/test
javac -cp "$ORT_JAR" -d build/test app/src/main/java/app/waymark/{Estimate,Frame,Gazetteer,Vision}.java tools/CheckModels.java
java -cp "build/test:$ORT_JAR" app.waymark.CheckModels app/src/main/assets
```

Pass optional image filenames after the asset directory. The test draws an English landmark sign and runs the actual detector, recognizer, classifier and place lookup. The SDK build, desktop tests and simulations do not replace a physical phone test of live capture and voice.

## Credits

This build is for noncommercial use. [Attributions and licenses](app/src/main/assets/licenses/NOTICE.txt) are also inside the APK. Key sources include the [ConvNeXt V2 Tiny country model](https://huggingface.co/Mario12345678/geoguessr-country-classifier-convnextv2), [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), [RapidOCR](https://github.com/RapidAI/RapidOCR), [GeoNames](https://www.geonames.org/) and [ONNX Runtime](https://github.com/microsoft/onnxruntime).

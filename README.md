# Waymark 3.0 • Free offline Android screen guide

Android 10 or newer. No account, subscription, API key or model download. The APK contains the models, city data and Android inference libraries. Waymark does not request internet, GPS or microphone permission. GeoGuessr still needs its own connection.

[Download Waymark Free for Android](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-Free.apk) · [View the app screen](preview.png)

APK SHA-256 `2344dc9fdd57a31bca76d041319bacac323d3f6e5177e12e0546783d2e544566`

## Use

1. Install **Waymark-Free.apk**. It uses the original Waymark package and signing certificate, so Android can install it over the earlier 1.0 or 2.0 APK. Waymark clears any old API key from its preferences on launch.
2. Open a GeoGuessr round. In Waymark, leave **Spoken guesses** on and turn up media volume. Install an offline English voice in Android's text-to-speech settings if needed. Android's chosen speech service handles spoken text under its own settings.
3. Tap **Start sharing**, allow notifications and approve Android screen capture. Share only GeoGuessr where offered. Full-screen sharing can include other apps, so stop before switching away. Protected windows may appear blank.
4. Return to the panorama. Landscape orientation works best. Hold a wide view steady for a couple of seconds. The first scan loads the models. Automatic mode checks changed scenes no more than once every 15 seconds.
5. Expand the silent notification for the latest estimate, **Scan** and **Stop**. To read a sign, center it, zoom until the letters are clear and tap **Scan**. Close the shade within three seconds. Manual scans bypass the automatic interval. For manual-only use, turn off automatic scans before sharing.
6. Tap **Stop** when finished. Turning the screen off also ends sharing. Waymark processes frames in memory. Android may retain results in notification history.

## What the estimate means

Waymark reads two views of the scene and scans for Latin-script text. It combines the [original street-view classifier](app/src/main/assets/labels.txt) with a [TinyCLIP](https://huggingface.co/wkcn/TinyCLIP-ViT-40M-32-Text-19M-LAION400M) model that compares the scene to descriptions of [237 countries and territories](app/src/main/assets/world.tsv). The original classifier has training labels for 55 countries. The wider list supplies candidates whose accuracy can vary substantially. A distinctive sign can change the result even when the original classifier gives another country a high score.

- The [visual clue list](app/src/main/assets/visual-clues.tsv) includes 26 animal categories, 10 road features, 14 landscape and plant descriptions, plus ordinary scenes used to filter weak matches. Center an animal, warning sign or distinctive terrain in the view. Wildlife ranges overlap and captive animals can appear anywhere.
- [Sign rules](app/src/main/assets/signs.tsv) use wording, route numbers, international dialing prefixes and country domains. They work best with clear text. Partial or distant letters can be misread. Shared phrases such as “give way” carry less weight than distinctive evidence. The notification shows a supporting clue when available.
- The offline index covers 30,605 city and country pairs and 189 landmark entries. **City landmark** is a reference for a city. **Sign mentions** means the landmark name appeared in recognized text. A sign can point to another town. No distance or specific street address is inferred.

## Checks

The two visual models together picked the labeled country first for 250 of 400 images (62.5%) in a desktop comparison, versus 245 (61.25%) for the original classifier. This was a development check on the [original dataset's test split](https://huggingface.co/datasets/moondream/geoguessr-countries-finetune), which covers only the original 55 labels. The same images informed the thresholds. This is not an independent evaluation or an estimate of worldwide accuracy. The comparison used full frames and center crops with no sign text, location lookup or gameplay overlays.

The desktop smoke test recognized a synthetic Interstate 95 sign as a US route and resolved an Eiffel Tower sign to Paris, France. A separate [zebra photograph](https://upload.wikimedia.org/wikipedia/commons/e/e3/Plains_Zebra_Equus_quagga.jpg) triggered the zebra clue. That tests recognition of one visible animal, not the country of capture.

## Build and verification

The bundled Android project uses AGP 8.7.3. With Android SDK 35, JDK 17 and Gradle 8.9 installed, run `gradle :app:assembleDebug :app:testDebugUnitTest`. Tests use JUnit and Robolectric. The alternative standalone Linux build needs SDK Platform 35, Build Tools 35.0.0, JDK 17, zip and unzip. Set ANDROID_HOME and run `./build-apk.sh`. The result is build/Waymark.apk. The script generates a development key in ~/.android. Source builds use a different certificate and cannot update a prebuilt APK in place.

The optional desktop smoke test uses the Java desktop ONNX Runtime 1.22.0 jar. Set ORT_JAR to its path, then run from the project root in Bash.

```bash
mkdir -p build/test
javac -cp "$ORT_JAR" -d build/test app/src/main/java/app/waymark/{Estimate,Frame,Gazetteer,Vision,World}.java tools/CheckModels.java
java -cp "build/test:$ORT_JAR" app.waymark.CheckModels app/src/main/assets
```

Pass optional image filenames after the asset directory. The test draws a landmark sign and a US highway sign. It runs all four packaged models and the location rules. The SDK build, desktop tests and simulations do not replace a physical phone test of live capture and voice.

## Rebuilding the visual clue vectors

All files needed at runtime are packaged. To change visual prompts, edit visual-clues.tsv and rebuild vectors.bin. Using Python with ONNX 1.18.0, ONNX Runtime 1.22.0, numpy and tokenizers 0.23.3, run tools/split.py from a working directory containing the [quantized TinyCLIP model](https://huggingface.co/onnx-community/TinyCLIP-ViT-40M-32-Text-19M-LAION400M-ONNX/tree/737108a175dc6c043d9e64cf738baa91a272f7cb) as all.onnx. Put tokenizer.json from the same revision and [GeoNames countryInfo.txt](https://download.geonames.org/export/dump/countryInfo.txt) in that directory. Run tools/prepare.py with the absolute app/src/main/assets directory as its argument. Copy visual.onnx into the same assets directory. Keep the order of the world table, visual prompts and generated vectors in sync. Only the visual encoder and the precomputed vectors ship on the phone.

## Credits

This build is for noncommercial use. [Attributions and licenses](app/src/main/assets/licenses/NOTICE.txt) are also inside the APK. Key sources include the [ConvNeXt V2 Tiny country model](https://huggingface.co/Mario12345678/geoguessr-country-classifier-convnextv2), [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), [RapidOCR](https://github.com/RapidAI/RapidOCR), [GeoNames](https://www.geonames.org/) and [ONNX Runtime](https://github.com/microsoft/onnxruntime).

# Waymark 4.0 • Free offline Android screen guide

Android 10 or newer. No account, subscription, API key or model download. The APK contains the models, city data and Android inference libraries. Waymark does not request internet, GPS or microphone permission. GeoGuessr still needs its own connection.

[Download Waymark Free for Android](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-Free.apk) · [View the app screen](preview.png)

APK SHA-256 `720ddda53eff5feae84ca64ba97b4bda5a086b4c9093edea7e29975a5e2f1a5a`

## Use

1. Install **Waymark-Free.apk**. It uses the original Waymark package and signing certificate, so Android can install it over the earlier 1.0, 2.0 or 3.0 APK. Waymark clears any old API key from its preferences on launch.
2. Open a GeoGuessr round. In Waymark, leave **Spoken guesses** on and turn up media volume. Install an offline English voice in Android's text-to-speech settings if needed. Android's chosen speech service handles spoken text under its own settings.
3. Tap **Start sharing**, allow notifications and approve Android screen capture. Share only GeoGuessr where offered. Full-screen sharing can include other apps, so stop before switching away. Protected windows may appear blank.
4. Return to the panorama. Landscape orientation works best. Hold a wide view steady. Models start loading as soon as sharing begins. The first automatic capture can start after 2.5 seconds. It takes a changed view and about one second of stillness to trigger a scan. Automatic scans start at least five seconds apart. Blank and repeated views are skipped.
5. Expand the silent notification for the latest estimate, **Scan** and **Stop**. To read a sign, center it, zoom until the letters are clear and tap **Scan**. Close the shade immediately. Capture starts about two seconds after the tap to give you time to get back to the game. Manual scans bypass the automatic interval. For manual-only use, turn off automatic scans before sharing.
6. Tap **Stop** when finished. Turning the screen off also ends sharing. Waymark processes frames in memory. Android may retain results in notification history.

## What the estimate means

Waymark compares a wide view and a center crop. It reads Latin text and checks prominent or uncertain signs with a second reader for Cyrillic. Other scripts can provide visual hints, but the app cannot transcribe them. It combines the [original street-view classifier](app/src/main/assets/labels.txt) with a [TinyCLIP](https://huggingface.co/wkcn/TinyCLIP-ViT-40M-32-Text-19M-LAION400M) model that compares the scene to descriptions of [237 countries and territories](app/src/main/assets/world.tsv). The original classifier has training labels for 55 countries. The wider list supplies candidates whose accuracy can vary substantially. A distinctive sign can change the result even when the original classifier gives another country a high score.

- The [visual clue list](app/src/main/assets/visual-clues.tsv) has 155 entries. These include 26 animal categories, 22 road features, 43 terrain and plant descriptions, 16 architectural clues, plates, poles, roadside posts, vehicles, scripts and 15 ordinary views used to filter weak matches. TinyCLIP compares the image with descriptions. Fine markings and objects such as bollards are weak hints and the app cannot reliably count stripes or determine traffic direction. Center an animal, warning sign or distinctive terrain in the view. Wildlife ranges overlap and captive animals can appear anywhere.
- [Sign rules](app/src/main/assets/signs.tsv) use wording, route numbers, international dialing prefixes and country domains. They work best with clear text. Partial or distant letters can be misread. Shared phrases such as “give way” carry less weight than distinctive evidence. The notification shows a supporting clue when available.
- The [31 regional profiles](app/src/main/assets/regions.tsv) cover six areas each in Mexico, Argentina and Indonesia, plus 13 in Russia. Place names on signs can identify a region. A terrain-only estimate requires country support, agreement between both views and a clear lead over other regions. A terrain match cannot supply a city. The profiles are approximate geographic groupings.
- The offline index covers 30,605 city and country pairs and 189 landmark entries. **City landmark** is a reference for a city. **Sign mentions** means the landmark name appeared in recognized text. A sign can point to another town. No distance or specific street address is inferred.

## Timing

The seconds in the notification measure time from submitting the captured frame to preparing the result, including any remaining model loading. The time excludes waiting for a stable scene, the manual countdown, notification rendering and speech playback. Phone speed, heat and sign density all affect it.

With the models extracted from this APK, a cloud CPU (AMD EPYC 7763, two inference threads) took 1.65 seconds to load, 0.83 seconds to process the first 1536 × 662 frame and a median 0.53 seconds for the next 23 frames. The 90th percentile was 0.60 seconds. These are Java desktop measurements of the vision and lookup code. Live Android capture, speech and device latency have not been measured on a physical phone.

## Checks

The two visual models together picked the labeled country first for 253 of 400 images (63.25%) in a desktop comparison, versus 245 (61.25%) for the original classifier. This was a development check on the [original dataset's test split](https://huggingface.co/datasets/moondream/geoguessr-countries-finetune), which covers only the original 55 labels. The same images informed the thresholds. This is not an independent evaluation or an estimate of worldwide accuracy. The comparison used full frames and center crops with no sign text, location lookup or gameplay overlays.

The desktop smoke test recognized a synthetic Interstate 95 sign as a US route and resolved an Eiffel Tower sign to Paris, France. Five synthetic city signs also resolved to the expected regions for Mendoza, Cancún, Surabaya, Иркутск and Казань. A separate [zebra photograph](https://upload.wikimedia.org/wikipedia/commons/e/e3/Plains_Zebra_Equus_quagga.jpg) triggered the zebra clue. That tests recognition of one visible animal, not the country of capture.

## Build and verification

The bundled Android project uses AGP 8.7.3. With Android SDK 35, JDK 17 and Gradle 8.9 installed, run `gradle :app:assembleDebug :app:testDebugUnitTest`. Tests use JUnit and Robolectric. The alternative standalone Linux build needs SDK Platform 35, Build Tools 35.0.0, JDK 17, zip and unzip. Set ANDROID_HOME and run `./build-apk.sh`. The result is build/Waymark.apk. The script generates a development key in ~/.android. Source builds use a different certificate and cannot update a prebuilt APK in place.

The optional desktop smoke test uses the Java desktop ONNX Runtime 1.22.0 jar. Set ORT_JAR to its path, then run from the project root in Bash.

```bash
mkdir -p build/test
javac -cp "$ORT_JAR" -d build/test app/src/main/java/app/waymark/{Estimate,Frame,Gazetteer,Regions,Vision,World}.java tools/{CheckModels,Benchmark}.java
java -cp "build/test:$ORT_JAR" app.waymark.CheckModels app/src/main/assets
```

Pass optional image filenames after the asset directory. The test draws seven signs. It runs all five packaged models and the location rules. To time your own images, use the same Java command with app.waymark.Benchmark and pass at least two image paths after the assets directory. The first is timed separately. The SDK build, desktop tests and simulations do not replace a physical phone test of live capture and voice.

## Rebuilding the visual clue vectors

All files needed at runtime are packaged. To change visual prompts, edit visual-clues.tsv or regions.tsv and rebuild vectors.bin and regions.bin. Using Python with ONNX 1.18.0, ONNX Runtime 1.22.0, numpy and tokenizers 0.23.3, run tools/split.py from a working directory containing the [quantized TinyCLIP model](https://huggingface.co/onnx-community/TinyCLIP-ViT-40M-32-Text-19M-LAION400M-ONNX/tree/737108a175dc6c043d9e64cf738baa91a272f7cb) as all.onnx. Put tokenizer.json from the same revision and [GeoNames countryInfo.txt](https://download.geonames.org/export/dump/countryInfo.txt) in that directory. Run tools/prepare.py with the absolute app/src/main/assets directory as its argument. Copy visual.onnx into the same assets directory. Keep the order of the world table, visual prompts and generated vectors in sync. Only the visual encoder and the precomputed vectors ship on the phone.

The [Cyrillic reader](https://www.modelscope.cn/models/RapidAI/RapidOCR/resolve/v3.10.0/onnx/PP-OCRv5/rec/cyrillic_PP-OCRv5_rec_mobile.onnx) was repacked using `python tools/compact_reader.py cyrillic_PP-OCRv5_rec_mobile.onnx app/src/main/assets`. The script checks the input hash, stores large weights in half precision and preserves float32 computation.

## Credits

This build is for noncommercial use. [Attributions and licenses](app/src/main/assets/licenses/NOTICE.txt) are also inside the APK. Key sources include the [ConvNeXt V2 Tiny country model](https://huggingface.co/Mario12345678/geoguessr-country-classifier-convnextv2), [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), [RapidOCR](https://github.com/RapidAI/RapidOCR), [GeoNames](https://www.geonames.org/) and [ONNX Runtime](https://github.com/microsoft/onnxruntime).

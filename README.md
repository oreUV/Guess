# Waymark 5.3 • Free offline Android screen guide

Android 10 or newer. No account, subscription, API key or model download. The APK contains the models, city data and Android inference libraries. Waymark does not request internet, GPS or microphone permission. GeoGuessr still needs its own connection.

[Download for ARM64 Android phones](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-5.3-arm64-v8a.apk) · [32-bit ARM download](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-5.3-armeabi-v7a.apk) · [Preview](preview.png)

Choose ARM64 for most recent phones. The two signed builds have identical code and model data. They differ in their native Android libraries. The build script can produce a universal APK that includes x86 and x86_64 too.

| APK | SHA-256 |
|---|---|
| ARM64 | `ac6268c4022a691e6ec1bdd79e61d6f042041c4e82132e2116cd5682eda265bf` |
| ARM32 | `eb47ac218be0ab3d347be109932a15e6075ed60879e013b299887146cd19161b` |
| Universal | `b4b411d2fdfa4e989603f2bb536a2615abef61b7debab5ccb56eeb5597e0a1d6` |

## Use

1. Install the downloaded APK. It uses the original Waymark package and signing certificate, so Android can install it over the earlier 1.0 through 5.2 APK. Waymark clears any old API key from its preferences on launch.
2. Open a GeoGuessr round. In Waymark, enable **Spoken guesses** and **Automatic scans**, then turn up media volume. **Strong matches only** defaults to on. Check that it is enabled after updating, since Waymark respects an earlier explicit choice. This setting silences tentative countries and terrain-only directions. When the country is strong, this setting keeps supported place names and directions from signs. When an automatic result is tentative, the notification prompts you to turn or zoom in. A manual scan can still show the tentative guess. Turn the filter off to hear more guesses. Install an offline English voice in Android's text-to-speech settings if needed. Android's chosen speech service handles spoken text under its own settings.
3. Tap **Start sharing**, allow notifications and approve Android screen capture. Share only GeoGuessr where offered. To test a saved screenshot, share the gallery app and open the picture full-screen with controls hidden. Only the app selected in the Android picker is visible in single-app sharing mode. Full-screen sharing can include other apps, so stop before switching away. Protected windows may appear blank.
4. Return to the panorama. Landscape orientation works best. The first nonblank frame starts a scan immediately. Speech starts as soon as a qualifying result and Android voice are ready. Waymark scans an unchanged panorama every 15 seconds. With the strong filter on, a different angle held steady for one second can trigger a fresh check as soon as five seconds after the last scan. Each check starts a new scan interval. If the view changes substantially during analysis, the app discards the old result and retries automatically. A major change before delayed speech also cancels that announcement. Hold still briefly after turning. Hidden screens, weak clues and recognized round summaries can leave a gap.
5. Expand the silent notification for the latest estimate, **Scan** and **Stop**. To read a sign, center it, zoom until the letters are clear and tap **Scan**. Close the shade immediately. Capture starts about two seconds after the tap to give you time to get back to the game. Manual scans bypass and restart the 15-second timer. For manual-only use, turn off automatic scans before sharing.
6. To improve an estimate in the same round, tap **Add view** in the notification **before** turning. Close the shade and turn to a different direction, then hold still for a second. The app waits up to about 14 seconds for the angle to change and settle. You can combine up to four angles. The button expires 45 seconds after each result. Both **Scan** and a new automatic scan begin a fresh estimate.
7. Tap the notification after a result to see the main crop used for country recognition. A small copy of the last completed crop stays in memory during sharing. The sign reader can use more of the image. If the crop shows a menu, return to the panorama and tap **Scan**.
8. Tap **Stop** when finished. Turning the screen off also ends sharing. Waymark clears the preview and keeps no screenshot files. Android may retain results in notification history.

## What the estimate means

The [DINOv3 ConvNeXt-Small country classifier](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384) evaluates a 384 × 384 view after trimming flat neutral borders and centering the street on tall screens. When the leading score is 0.95 or lower, a second 384 × 320 pass looks inside the edges. The two score arrays are averaged before evaluating other clues. Both passes use the same captured frame. It has [55 country labels](app/src/main/assets/labels.txt). Waymark reads Latin text and checks prominent or uncertain signs with a second reader for Cyrillic. Other scripts can provide visual hints, but the app cannot transcribe them. It also uses a [TinyCLIP](https://huggingface.co/wkcn/TinyCLIP-ViT-40M-32-Text-19M-LAION400M) model that compares a wide view and a center crop to descriptions of [237 countries and territories](app/src/main/assets/world.tsv). The wider list supplies candidates whose accuracy can vary substantially. A distinctive sign can change the result even when the classifier gives another country a high score.

**Strong country match** requires a classifier score of at least 0.80 for the final country, agreement with the location lookup and adequate support after combining clues. This threshold is a decision rule. It does not guarantee any particular accuracy or establish a city or landmark. A country outside the classifier’s 55 labels can appear as a tentative guess.

**Spoken directions** describe where the place lies inside the country. They do not indicate which way the camera faces. A city or regional sign takes priority, as in “Possibly Marseille, in southern France.” The offline city table includes approximate areas for 30,372 entries in 155 countries and territories. A few long US Interstate routes give broad directional hints. If a country is strong but no sign locates it, the app compares two crops with [terrain descriptions](app/src/main/assets/directions.tsv). On a square image the center crop spans three quarters of each side. Unless both views favor the same area with a clear lead, the app sticks to the country. A country lock does not imply a reliable region.

**Add view** averages log country scores across the linked angles, averages scene features and merges distinct sign readings. The app combines model features and recognized text. The preview shows only the last angle. Combining views of different rounds can spoil the result. The app cannot detect round boundaries reliably.

- The [visual clue list](app/src/main/assets/visual-clues.tsv) has 155 entries. These include 26 animal categories, 22 road features, 43 terrain and plant descriptions, 16 architectural clues, plates, poles, roadside posts, vehicles, scripts and 15 ordinary views used to filter weak matches. TinyCLIP compares the image with descriptions. Fine markings and objects such as bollards are weak hints and the app cannot reliably count stripes or determine traffic direction. Center an animal, warning sign or distinctive terrain in the view. Wildlife ranges overlap and captive animals can appear anywhere.
- [Sign rules](app/src/main/assets/signs.tsv) use wording, route numbers, international dialing prefixes and country domains. They work best with clear text. Partial or distant letters can be misread. Shared phrases such as “give way” carry less weight than distinctive evidence. The notification shows a supporting clue when available.
- The [31 regional profiles](app/src/main/assets/regions.tsv) cover six areas each in Mexico, Argentina and Indonesia, plus 13 in Russia. Place names on signs can identify a region. A terrain-only estimate requires country support, agreement between both views and a clear lead over other regions. A terrain match cannot supply a city. The profiles are approximate geographic groupings.
- The offline index covers 30,605 city and country pairs and 189 landmark entries. **City landmark** is a reference for a city. **Sign mentions** means the landmark name appeared in recognized text. A sign can point to another town. No distance or specific street address is inferred.

## Timing

Automatic announcements are at least 15 seconds apart. A strong result found early waits for the next audio slot while the scene stays current. If nothing qualifies, the app stays silent. A slow scan or speech engine can delay playback. Only the newest pending guess is kept. **Stop** cancels queued speech. **Add view** pauses the regular timer while waiting for a different, steady angle.

The seconds in the notification measure time from submitting the captured frame to preparing the result, including any remaining model loading. The time excludes waiting for a stable scene, the manual countdown, notification rendering and speech playback. Phone speed, heat and sign density all affect it.

With two CPU threads on the development machine, version 5.2 loaded in 1.430 seconds and processed the first image in 1.810 seconds. Across the next 15 images, median analysis time was 1.396 seconds and the 90th percentile was 1.752 seconds. These were the first 16 images in the single-view sample. Android speed will vary.

## Checks

Version 5.3 changes capture scheduling and the default filter. It retains the 5.2 models, scoring rules and confidence threshold. The accuracy results below are from 5.2.

The desktop checks use the Android project's Java code and packaged ONNX weights. A wrong or missing country counts as a miss. Strong results are a subset, so their accuracy and coverage must be read together. These tests do not measure live capture or speech on a physical phone.

### Single-view country accuracy

The [GeoGuessr test split](https://huggingface.co/datasets/marcelomoreno26/geoguessr) is associated with the fine-tuned classifier and has an uneven country distribution. The 400-image set covers 45 countries and informed the crop choice. For the replay, unchanged model outputs were cached and the new inset pass was run on the original images. The additional 100 images were processed from pixels separately after choosing the crop.

| Sample | Correct overall | Correct among strong results | Share with strong matches |
|---|---|---|---|
| 5.1 original 400 | 279/400 (69.75%) | 236/281 (84.0%) | 70.25% |
| 5.2 original 400 | 289/400 (72.25%) | 243/284 (85.56%) | 71.0% |
| 5.2 extra 100 | 77/100 (77.00%) | 65/73 (89.04%) | 73.0% |

These checks do not establish 80% overall accuracy. They measure only the country.

### Multiple angles

All four rows use the same 50 [World StreetView 500k](https://huggingface.co/datasets/josefbednar/world-streetview-500k) locations in 22 countries. This harder sample shows why the results on the first dataset may not transfer to a particular phone or game mode.

| Angles combined | Correct overall | Correct among strong results | Share with strong matches |
|---|---|---|---|
| 1 | 22/50 (44.00%) | 14/30 (46.67%) | 60.0% |
| 2 | 22/50 (44.00%) | 13/17 (76.47%) | 34.0% |
| 3 | 24/50 (48.00%) | 15/20 (75.00%) | 40.0% |
| 4 | 23/50 (46.00%) | 13/16 (81.25%) | 32.0% |

With the strong filter off on the first angle, 18 of the 50 estimates included a direction. Of those, 9 had the right country and 3 matched both country and compass area. The reference area uses the panorama coordinates and the coarse sectors in [cities.py](tools/cities.py). This small check is a reminder to treat terrain directions as rough hints. A readable place name is more useful.

The desktop smoke test checks eight synthetic signs, including Interstate 95, the Eiffel Tower, Marseille, Mendoza, Cancún, Surabaya, Иркутск and Казань. Three sample landscape photos produced identical guesses and speech when tested with and without black margins in a simulated portrait layout.

## Build and verification

The bundled Android project uses AGP 8.7.3. With Android SDK 35, JDK 17 and Gradle 8.9 installed, run `gradle :app:assembleDebug :app:testDebugUnitTest`. Tests use JUnit and Robolectric. The alternative standalone Linux build needs SDK Platform 35, Build Tools 35.0.0, JDK 17, zip and unzip. Set ANDROID_HOME and run `./build-apk.sh`. The result is build/Waymark.apk. The script generates a development key in ~/.android. Source builds use a different certificate and cannot update a prebuilt APK in place.

The optional desktop smoke test uses the Java desktop ONNX Runtime 1.22.0 jar. Set ORT_JAR to its path, then run from the project root in Bash.

```bash
mkdir -p build/test
javac -cp "$ORT_JAR" -d build/test app/src/main/java/app/waymark/{Directions,Estimate,Frame,Gazetteer,Regions,Vision,World}.java tools/{CheckModels,Benchmark,Evaluate}.java
java -cp "build/test:$ORT_JAR" app.waymark.CheckModels app/src/main/assets
```

Pass optional image filenames after the asset directory. The test draws eight signs. It runs all five packaged models and the location rules. To time your own images, use the same Java command with app.waymark.Benchmark and pass at least two image paths after the assets directory. The first is timed separately. The SDK build, desktop tests and simulations do not replace a physical phone test of live capture and voice.

### Reproducing the accuracy checks

Use Python with DuckDB and Pillow. Run [evaluation_sample.py](tools/evaluation_sample.py) with an output directory, a quoted glob for the six old [development test shards](https://huggingface.co/datasets/moondream/geoguessr-countries-finetune), the two [GeoGuessr test shards](https://huggingface.co/datasets/marcelomoreno26/geoguessr/tree/3c63d72aca01fb4cf940505c15c258a5c06ff144/data) in numerical order, then [World StreetView 500k](https://huggingface.co/datasets/josefbednar/world-streetview-500k/tree/1231a68deb33dd457d58192a8790de1f5238cbb3/data) train shard 00000. Use the datasets under their respective terms. The latter is for noncommercial research. No photographs ship with Waymark.

```bash
python tools/evaluation_sample.py /tmp/waymark-eval 'old/*.parquet' test-00000-of-00002.parquet test-00001-of-00002.parquet train-00000-of-00393.parquet
for split in single extra multi; do
    java -cp "build/test:$ORT_JAR" app.waymark.Evaluate app/src/main/assets "/tmp/waymark-eval/$split/truth.tsv"
done
```

For the compass-area check, save the default spoken guesses from the four-heading run. The scorer reads the reference coordinates separately. Its output columns are the number of angles, the number of spoken directions, the number of those with a correct country and the number with both the correct country and area.

```bash
java -cp "build/test:$ORT_JAR" app.waymark.Evaluate app/src/main/assets /tmp/waymark-eval/multi/truth.tsv /tmp/waymark-eval/guesses.tsv
python tools/score_areas.py train-00000-of-00393.parquet /tmp/waymark-eval/guesses.tsv
```

The single-view sample takes 200 images in SHA-256 order per test shard, excluding exact RGB duplicates of the 400 prior development images. The extra sample takes the next 50 per test shard. The multi-view sample takes the first 50 four-heading panoramas ordered by hashed panorama ID within the classifier’s label set. Angles are ordered by image ID. The evaluator passes only image pixels to the app. The test country and panorama metadata are used for grouping and scoring.

### Rebuilding the country classifier

The [export script](tools/export.py) takes [model.safetensors](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384/tree/fecb63224a4b91b931ab0bac1a4baa4682e206bf) from the current directory, validates its hash and emits country.onnx. Install numpy, safetensors and ONNX 1.18.0. Run the script from the weights directory and copy country.onnx into app/src/main/assets. The app bundles the [DINOv3 License](app/src/main/assets/licenses/DINOv3-License.md).

## Rebuilding the visual clue vectors

All files needed at runtime are packaged. To change visual prompts, edit visual-clues.tsv, regions.tsv or directions.tsv and rebuild vectors.bin, regions.bin and directions.bin. Using Python with ONNX 1.18.0, ONNX Runtime 1.22.0, numpy and tokenizers 0.23.3, run tools/split.py from a working directory containing the [quantized TinyCLIP model](https://huggingface.co/onnx-community/TinyCLIP-ViT-40M-32-Text-19M-LAION400M-ONNX/tree/737108a175dc6c043d9e64cf738baa91a272f7cb) as all.onnx. Put tokenizer.json from the same revision and [GeoNames countryInfo.txt](https://download.geonames.org/export/dump/countryInfo.txt) in that directory. Run tools/prepare.py with the absolute app/src/main/assets directory as its argument. Copy visual.onnx into the same assets directory. Keep the order of the world table, visual prompts and generated vectors in sync. Only the visual encoder and the precomputed vectors ship on the phone.

Rebuild the city index using matching GeoNames data with `python tools/cities.py cities15000.zip countryInfo.txt > app/src/main/assets/cities.tsv`. City coordinates are reduced to broad compass areas during generation. The app never needs the phone’s coordinates.

The [Cyrillic reader](https://www.modelscope.cn/models/RapidAI/RapidOCR/resolve/v3.10.0/onnx/PP-OCRv5/rec/cyrillic_PP-OCRv5_rec_mobile.onnx) was repacked using `python tools/compact_reader.py cyrillic_PP-OCRv5_rec_mobile.onnx app/src/main/assets`. The script checks the input hash, stores large weights in half precision and preserves float32 computation.

## Credits

[Attributions and licenses](app/src/main/assets/licenses/NOTICE.txt) are also inside the APK. Key sources include the [DINOv3 country model](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384), [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), [RapidOCR](https://github.com/RapidAI/RapidOCR), [GeoNames](https://www.geonames.org/) and [ONNX Runtime](https://github.com/microsoft/onnxruntime).

# Waymark 5.1 • Free offline Android screen guide

Android 10 or newer. No account, subscription, API key or model download. The APK contains the models, city data and Android inference libraries. Waymark does not request internet, GPS or microphone permission. GeoGuessr still needs its own connection.

[Download for ARM64 Android phones](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-5.1-arm64-v8a.apk) · [32-bit ARM download](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-5.1-armeabi-v7a.apk) · [Preview](preview.png)

Choose ARM64 for most recent phones. The two signed builds have identical code and model data. They differ in their native Android libraries. The build script can produce a universal APK that includes x86 and x86_64 too.

| APK | SHA-256 |
|---|---|
| ARM64 | `df90ecbf758dd5d849b107253066a5b72eed4b34781a989800f5f5e222486a89` |
| ARM32 | `6ab540f673e9fb4e6438877b934da1b0c710697751259ecb5dc614cfe4ecc094` |
| Universal | `c136a91d5bab79efaf157de2411495178251d81cdd20b616cd72b0f819d5fe4b` |

## Use

1. Install the downloaded APK. It uses the original Waymark package and signing certificate, so Android can install it over the earlier 1.0 through 5.0 APK. Waymark clears any old API key from its preferences on launch.
2. Open a GeoGuessr round. In Waymark, enable **Spoken guesses** and **Automatic scans**, leave **Strong matches only** off and turn up media volume. Version 5.1 includes tentative guesses by default. If you explicitly enabled the filter earlier, switch it off for regular announcements. Install an offline English voice in Android's text-to-speech settings if needed. Android's chosen speech service handles spoken text under its own settings.
3. Tap **Start sharing**, allow notifications and approve Android screen capture. Share only GeoGuessr where offered. Full-screen sharing can include other apps, so stop before switching away. Protected windows may appear blank.
4. Return to the panorama. Landscape orientation works best. The first nonblank frame starts a scan immediately. Speech starts as soon as the result and Android voice are ready. Automatic scans repeat every 10 seconds, even when the view stays the same or moves. Blank or hidden screens and recognized round summaries can leave a gap.
5. Expand the silent notification for the latest estimate, **Scan** and **Stop**. To read a sign, center it, zoom until the letters are clear and tap **Scan**. Close the shade immediately. Capture starts about two seconds after the tap to give you time to get back to the game. Manual scans bypass and restart the 10-second timer. For manual-only use, turn off automatic scans before sharing.
6. To improve an estimate in the same round, tap **Add view** in the notification **before** turning. Close the shade and turn to a different direction, then hold still for a second. The app waits up to about 14 seconds for the angle to change and settle. You can combine up to four angles. The button expires 45 seconds after each result. Both **Scan** and a new automatic scan begin a fresh estimate.
7. Tap **Stop** when finished. Turning the screen off also ends sharing. Waymark processes frames in memory. Android may retain results in notification history.

## What the estimate means

The [DINOv3 ConvNeXt-Small country classifier](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384) evaluates a 384 × 384 view. It has [55 country labels](app/src/main/assets/labels.txt). Waymark reads Latin text and checks prominent or uncertain signs with a second reader for Cyrillic. Other scripts can provide visual hints, but the app cannot transcribe them. It also uses a [TinyCLIP](https://huggingface.co/wkcn/TinyCLIP-ViT-40M-32-Text-19M-LAION400M) model that compares a wide view and a center crop to descriptions of [237 countries and territories](app/src/main/assets/world.tsv). The wider list supplies candidates whose accuracy can vary substantially. A distinctive sign can change the result even when the classifier gives another country a high score.

**Strong country match** requires a classifier score of at least 0.80 for the final country, agreement with the location lookup and adequate support after combining clues. This threshold is a decision rule. It does not guarantee any particular accuracy or establish a city or landmark. A country outside the classifier’s 55 labels can appear as a tentative guess.

**Add view** averages log country scores across the linked angles, averages scene features and merges distinct sign readings. Only the features and recognized text are needed after a scan. Combining views of different rounds can spoil the result. The app cannot detect round boundaries reliably.

- The [visual clue list](app/src/main/assets/visual-clues.tsv) has 155 entries. These include 26 animal categories, 22 road features, 43 terrain and plant descriptions, 16 architectural clues, plates, poles, roadside posts, vehicles, scripts and 15 ordinary views used to filter weak matches. TinyCLIP compares the image with descriptions. Fine markings and objects such as bollards are weak hints and the app cannot reliably count stripes or determine traffic direction. Center an animal, warning sign or distinctive terrain in the view. Wildlife ranges overlap and captive animals can appear anywhere.
- [Sign rules](app/src/main/assets/signs.tsv) use wording, route numbers, international dialing prefixes and country domains. They work best with clear text. Partial or distant letters can be misread. Shared phrases such as “give way” carry less weight than distinctive evidence. The notification shows a supporting clue when available.
- The [31 regional profiles](app/src/main/assets/regions.tsv) cover six areas each in Mexico, Argentina and Indonesia, plus 13 in Russia. Place names on signs can identify a region. A terrain-only estimate requires country support, agreement between both views and a clear lead over other regions. A terrain match cannot supply a city. The profiles are approximate geographic groupings.
- The offline index covers 30,605 city and country pairs and 189 landmark entries. **City landmark** is a reference for a city. **Sign mentions** means the landmark name appeared in recognized text. A sign can point to another town. No distance or specific street address is inferred.

## Timing

Automatic speech is spaced 10 seconds apart. A slow scan or speech engine can delay playback. Only the newest pending guess is kept. **Stop** cancels queued speech. **Add view** pauses the regular timer while waiting for a different, steady angle.

The seconds in the notification measure time from submitting the captured frame to preparing the result, including any remaining model loading. The time excludes waiting for a stable scene, the manual countdown, notification rendering and speech playback. Phone speed, heat and sign density all affect it.

A version 5.0 cloud CPU test using the same model files took 1.30 seconds to load and 1.38 seconds to process the first frame. The next 23 frames had a median of 0.86 seconds and a 90th percentile of 1.21 seconds. These measurements cover inference and lookup on 1536 × 662 images, using two CPU threads. Actual Android performance depends on the phone.

## Checks

Version 5.1 changes scheduling and speech filtering. The recognition models and the following version 5.0 scores are unchanged. The desktop test measures the first country in the final result after sign reading, visual clues and place lookup. Missing and wrong countries count as misses. The strong subset measures which estimates qualify for speech with both switches on. Neither measure tests Android capture or voice playback on a physical phone.

### Single-view country accuracy

The [GeoGuessr test split](https://huggingface.co/datasets/marcelomoreno26/geoguessr) sample contained 400 distinct images across 45 countries. The optional **Strong matches only** filter qualified 281 guesses and kept 119 silent. All written guesses count toward overall accuracy.

| Measure | Correct | Accuracy |
|---|---:|---:|
| All final results | 279/400 | 69.75% |
| Strong results only (70.25% coverage) | 236/281 | 83.99% |
| DINOv3 classifier alone | 281/400 | 70.25% |

The sample is unevenly distributed and comes from the test split associated with the fine-tuned model. It excludes exact duplicates of Waymark’s earlier development sample. Version 4’s 63.25% figure used different images and excluded sign and location lookup, so the scores cannot establish the size of the change. The app does not have verified 80% overall accuracy. These results concern the country only, with no accuracy claim for cities, regions or landmarks.

### Multiple angles

On 50 separate [World StreetView 500k](https://huggingface.co/datasets/josefbednar/world-streetview-500k) locations across 22 countries, the first angle was substantially harder. This is a small sample. The same 50 locations were used in all four rows.

| Angles combined | Correct overall | Correct among strong results | Share with strong matches |
|---|---|---|---|
| 1 | 22/50 (44%) | 14/29 (48.3%) | 58% |
| 2 | 23/50 (46%) | 14/17 (82.4%) | 34% |
| 3 | 25/50 (50%) | 15/18 (83.3%) | 36% |
| 4 | 24/50 (48%) | 14/16 (87.5%) | 32% |

The desktop smoke test recognized a synthetic Interstate 95 sign as a US route and resolved an Eiffel Tower sign to Paris, France. Five synthetic city signs also resolved to the expected regions for Mendoza, Cancún, Surabaya, Иркутск and Казань. A separate [zebra photograph](https://upload.wikimedia.org/wikipedia/commons/e/e3/Plains_Zebra_Equus_quagga.jpg) triggered the zebra clue. That tests recognition of one visible animal, not the country of capture.

## Build and verification

The bundled Android project uses AGP 8.7.3. With Android SDK 35, JDK 17 and Gradle 8.9 installed, run `gradle :app:assembleDebug :app:testDebugUnitTest`. Tests use JUnit and Robolectric. The alternative standalone Linux build needs SDK Platform 35, Build Tools 35.0.0, JDK 17, zip and unzip. Set ANDROID_HOME and run `./build-apk.sh`. The result is build/Waymark.apk. The script generates a development key in ~/.android. Source builds use a different certificate and cannot update a prebuilt APK in place.

The optional desktop smoke test uses the Java desktop ONNX Runtime 1.22.0 jar. Set ORT_JAR to its path, then run from the project root in Bash.

```bash
mkdir -p build/test
javac -cp "$ORT_JAR" -d build/test app/src/main/java/app/waymark/{Estimate,Frame,Gazetteer,Regions,Vision,World}.java tools/{CheckModels,Benchmark,Evaluate}.java
java -cp "build/test:$ORT_JAR" app.waymark.CheckModels app/src/main/assets
```

Pass optional image filenames after the asset directory. The test draws seven signs. It runs all five packaged models and the location rules. To time your own images, use the same Java command with app.waymark.Benchmark and pass at least two image paths after the assets directory. The first is timed separately. The SDK build, desktop tests and simulations do not replace a physical phone test of live capture and voice.

### Reproducing the accuracy checks

Use Python with DuckDB and Pillow. Run [evaluation_sample.py](tools/evaluation_sample.py) with an output directory, a quoted glob for the six old [development test shards](https://huggingface.co/datasets/moondream/geoguessr-countries-finetune), the two [GeoGuessr test shards](https://huggingface.co/datasets/marcelomoreno26/geoguessr/tree/3c63d72aca01fb4cf940505c15c258a5c06ff144/data) in numerical order, then [World StreetView 500k](https://huggingface.co/datasets/josefbednar/world-streetview-500k/tree/1231a68deb33dd457d58192a8790de1f5238cbb3/data) train shard 00000. Use the datasets under their respective terms. The latter is for noncommercial research. No photographs ship with Waymark.

```bash
python tools/evaluation_sample.py /tmp/waymark-eval 'old/*.parquet' test-00000-of-00002.parquet test-00001-of-00002.parquet train-00000-of-00393.parquet
for split in single multi; do
    java -cp "build/test:$ORT_JAR" app.waymark.Evaluate app/src/main/assets "/tmp/waymark-eval/$split/truth.tsv"
done
```

The single-view sample takes 200 images in SHA-256 order per test shard, excluding exact RGB duplicates of the 400 prior development images. The multi-view sample takes the first 50 four-heading panoramas ordered by hashed panorama ID within the classifier’s label set. Angles are ordered by image ID. The evaluator passes only image pixels to the app. The test country and panorama metadata are used for grouping and scoring.

### Rebuilding the country classifier

The [export script](tools/export.py) takes [model.safetensors](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384/tree/fecb63224a4b91b931ab0bac1a4baa4682e206bf) from the current directory, validates its hash and emits country.onnx. Install numpy, safetensors and ONNX 1.18.0. Run the script from the weights directory and copy country.onnx into app/src/main/assets. The app bundles the [DINOv3 License](app/src/main/assets/licenses/DINOv3-License.md).

## Rebuilding the visual clue vectors

All files needed at runtime are packaged. To change visual prompts, edit visual-clues.tsv or regions.tsv and rebuild vectors.bin and regions.bin. Using Python with ONNX 1.18.0, ONNX Runtime 1.22.0, numpy and tokenizers 0.23.3, run tools/split.py from a working directory containing the [quantized TinyCLIP model](https://huggingface.co/onnx-community/TinyCLIP-ViT-40M-32-Text-19M-LAION400M-ONNX/tree/737108a175dc6c043d9e64cf738baa91a272f7cb) as all.onnx. Put tokenizer.json from the same revision and [GeoNames countryInfo.txt](https://download.geonames.org/export/dump/countryInfo.txt) in that directory. Run tools/prepare.py with the absolute app/src/main/assets directory as its argument. Copy visual.onnx into the same assets directory. Keep the order of the world table, visual prompts and generated vectors in sync. Only the visual encoder and the precomputed vectors ship on the phone.

The [Cyrillic reader](https://www.modelscope.cn/models/RapidAI/RapidOCR/resolve/v3.10.0/onnx/PP-OCRv5/rec/cyrillic_PP-OCRv5_rec_mobile.onnx) was repacked using `python tools/compact_reader.py cyrillic_PP-OCRv5_rec_mobile.onnx app/src/main/assets`. The script checks the input hash, stores large weights in half precision and preserves float32 computation.

## Credits

[Attributions and licenses](app/src/main/assets/licenses/NOTICE.txt) are also inside the APK. Key sources include the [DINOv3 country model](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384), [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), [RapidOCR](https://github.com/RapidAI/RapidOCR), [GeoNames](https://www.geonames.org/) and [ONNX Runtime](https://github.com/microsoft/onnxruntime).

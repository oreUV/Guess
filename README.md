# Waymark 5.4 • Free offline Android screen guide

Android 10 or newer. No account, subscription, API key or model download. The APK contains the models, city data and Android inference libraries. Waymark does not request internet, GPS or microphone permission. GeoGuessr still needs its own connection.

[Download for ARM64 Android phones](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-5.4-arm64-v8a.apk) · [32-bit ARM download](https://github.com/oreUV/Guess/raw/refs/heads/main/downloads/Waymark-5.4-armeabi-v7a.apk) · [Preview](preview.png)

Choose ARM64 for most recent phones. The two signed builds have identical code and model data. They differ in their native Android libraries. The build script can produce a universal APK that includes x86 and x86_64 too.

| APK | SHA-256 |
|---|---|
| ARM64 | `397139dbacf429e45b4579e342c3abd9814cce4aacf5a8884fa69004ddb7a772` |
| ARM32 | `60c6e88be1e9418e39ff7796d01f2c01732899c83ede8268c6a6fa3e9dbf126d` |
| Universal | `978c181ad8bd0fee7c71caded1b134bd65b91e47b49bae3bde522441e0fc6554` |

## Use

1. Install over Waymark 5.3 or earlier. The package and signing certificate are unchanged.
2. Enable **Automatic scans** and **Spoken guesses**. Leave **Strong matches only** off to hear the best available estimate every cycle, including tentative states and directions. Version 5.4 resets this filter to off on upgrade. With the filter on, weak guesses stay silent and speech drops terrain-only regions. Use media volume and an English Android text-to-speech voice. Install an offline voice if needed.
3. Tap **Start sharing**, grant notifications and approve screen capture. Select only GeoGuessr where Android offers the choice. Full-screen sharing may capture other apps. For a saved image, share the gallery instead and hide the controls. Protected windows may appear blank.
4. Hold the street view for one or two seconds, turn, then pause again. Try to include a road sign or recognizable feature. Waymark combines up to four distinct angles. Panning within a round leaves the timer running. Landscape orientation works best.
5. Expand the silent notification for the estimate. Tap **Scan** when a new round begins to clear the previous views and request a single immediate check. Close the shade and hold steady. Capture starts about two seconds after the tap. This restarts the automatic timer. The app cannot reliably identify every round transition.
6. **Add view** lets you manually extend a result with fewer than four angles. Tap it before turning, then turn and hold still within about 14 seconds. This pauses the automatic cycle. The button expires after 45 seconds. For manual use only, turn off automatic scans before sharing.
7. Tap the notification to see the last analyzed street crop. The sign reader can use a wider area. Tap **Stop** when finished. Turning off the screen also ends sharing. The preview stays in memory only. Android may keep notification history.

## What the estimate means

The [DINOv3 ConvNeXt-Small country classifier](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384) evaluates a 384 × 384 view after trimming flat neutral borders and centering the street on tall screens. When the leading score is 0.95 or lower, a second 384 × 320 pass looks inside the edges. The two score arrays are averaged before evaluating other clues. Both passes use the same captured frame. It has [55 country labels](app/src/main/assets/labels.txt). Waymark reads Latin text and checks prominent or uncertain signs with a second reader for Cyrillic. Other scripts can provide visual hints, but the app cannot transcribe them. It also uses a [TinyCLIP](https://huggingface.co/wkcn/TinyCLIP-ViT-40M-32-Text-19M-LAION400M) model that compares a wide view and a center crop to descriptions of [237 countries and territories](app/src/main/assets/world.tsv). The wider list supplies candidates whose accuracy can vary substantially. A distinctive sign can change the result even when the classifier gives another country a high score.

**Strong country match** requires a classifier score of at least 0.80 for the final country, agreement with the location lookup and adequate support after combining clues. This threshold is a decision rule. It does not guarantee any particular accuracy or establish a city or landmark. A country outside the classifier’s 55 labels can appear as a tentative guess.

**Spoken directions** refer to where the place lies within the country, independent of camera heading. All 237 profiles have compass estimates. The app uses sign and city evidence first, then [57 terrain profiles](app/src/main/assets/directions.tsv) or broad directional descriptions for the other 180 countries and territories. Some descriptions have only a compass word and country name. A direction can be a very weak estimate.

**States and provinces** are available for all 50 US states and DC, 13 Canadian provinces and territories, 36 Indian states and union territories and 83 Russian regions in the GeoNames table. The [subdivision index](app/src/main/assets/areas.tsv) links to [8,124 city entries](app/src/main/assets/state-cities.tsv). The app looks for place names, Cyrillic aliases and US or Canadian postal addresses. For example, a legible Bengaluru sign can produce “Possibly Bengaluru, Karnataka, in southern India.” Without a clear sign, the app ranks local scenery descriptions and says “Rough guess.” A strong country score cannot establish a state.

The 55-label classifier omits the US. Waymark also compares road and neighborhood descriptions with both crops and checks US and Indian scenery profiles against the country scores. US results remain tentative, so enable tentative audio to hear them. Some long US Interstates give a broad direction.

**Combining angles** averages log country scores and image features and merges distinct sign readings. This works automatically and with **Add view**. The preview shows only the last contributing angle. Combining different rounds can spoil a result.

- The [visual clue list](app/src/main/assets/visual-clues.tsv) has 155 entries. These include 26 animal categories, 22 road features, 43 terrain and plant descriptions, 16 architectural clues, plates, poles, roadside posts, vehicles, scripts and 15 ordinary views used to filter weak matches. TinyCLIP compares the image with descriptions. Fine markings and objects such as bollards are weak hints and the app cannot reliably count stripes or determine traffic direction. Center an animal, warning sign or distinctive terrain in the view. Wildlife ranges overlap and captive animals can appear anywhere.
- [Sign rules](app/src/main/assets/signs.tsv) use wording, route numbers, international dialing prefixes and country domains. They work best with clear text. Partial or distant letters can be misread. Shared phrases such as “give way” carry less weight than distinctive evidence. The notification shows a supporting clue when available.
- The [31 regional profiles](app/src/main/assets/regions.tsv) cover six areas each in Mexico, Argentina and Indonesia, plus 13 in Russia. Place names on signs can identify a region. A terrain-only estimate requires country support, agreement between both views and a clear lead over other regions. A terrain match cannot supply a city. The profiles are approximate geographic groupings.
- The offline index covers 30,605 city and country pairs and 189 landmark entries. **City landmark** is a reference for a city. **Sign mentions** means the landmark name appeared in recognized text. A sign can point to another town. No distance or specific street address is inferred.

## Timing

The first automatic result is scheduled about **18 seconds** after a nonblank view becomes visible. The next deadlines are 20 seconds apart. A view normally needs 650 milliseconds of stability. If you move continuously, the app tries one frame after 3.5 seconds. Captures are at least two seconds apart and new analysis stops starting 2.5 seconds before a deadline. The latest completed estimate is used even if a later angle is still processing.

Blank or hidden capture and recognized menus reset collection. If no frame has finished, the result can arrive late. Android voice startup, slow phones and heat can also delay audio. The notification time is processing time for the last frame, excluding the collection window and speech. **Stop** cancels queued speech.

## Checks

Desktop checks use the Android Java scoring code and bundled ONNX weights. Version 5.4 replays cached per-frame model outputs through the updated scoring rules. Missing or wrong countries count as misses. These checks do not measure live Android capture or speaker latency.

### Single-view country accuracy

The [GeoGuessr test split](https://huggingface.co/datasets/marcelomoreno26/geoguessr) is associated with the fine-tuned classifier and has an uneven country distribution. The 400-image set covers 45 countries and informed the crop choice. For the replay, unchanged model outputs were cached and the new inset pass was run on the original images. The additional 100 images were processed from pixels separately after choosing the crop.

| Sample | Correct overall | Correct among strong results | Share with strong matches |
|---|---|---|---|
| 5.4 original 400 | 289/400 (72.25%) | 243/283 (85.87%) | 70.75% |
| 5.4 extra 100 | 77/100 (77.00%) | 65/73 (89.04%) | 73.0% |

These checks do not establish 80% overall accuracy. The strong filter excludes many results and cannot ensure a spoken answer each cycle.

### Multiple angles

The same 50 [World StreetView 500k](https://huggingface.co/datasets/josefbednar/world-streetview-500k) panoramas in 22 countries are used in each row. This development sample helped tune the Indian road comparison. The reference area comes from panorama coordinates and the coarse sectors in [cities.py](tools/cities.py). Each row produced 50 spoken directions with the strong filter off.

| Angles combined | Country correct | Country correct among strong results | Country and compass area both correct |
|---|---|---|---|
| 1 | 28/50 | 14/24 | 8/50 |
| 2 | 29/50 | 13/16 | 5/50 |
| 3 | 31/50 | 15/19 | 6/50 |
| 4 | 28/50 | 13/16 | 6/50 |

### Large countries

A small additional check took the first image per distinct panorama for each country within the first 1,017 rows of the same StreetView shard. After using the first 24 US and 10 Indian locations for development, country results on the next locations were 12/24 for the US and 4/10 for India. The first available Canadian and Russian samples scored 7/9 and 6/8 respectively. Only 3/24 US locations matched the correct state using [state boundary polygons](https://github.com/PublicaMundi/MappingAPI/blob/master/data/geojson/us-states.json). Repeated guesses for the same region occurred on visually similar roads. These small samples are uneven and may overlap the multiple-angle dataset.

The desktop smoke test checks 12 synthetic signs including Seattle, Texas, Toronto, Bengaluru, Иркутск and Казань. These are clean text checks. Real signs can be blurry, unreadable or point away from the current location.

## Build and verification

The bundled Android project uses AGP 8.7.3. With Android SDK 35, JDK 17 and Gradle 8.9 installed, run `gradle :app:assembleDebug :app:testDebugUnitTest`. Tests use JUnit and Robolectric. The alternative standalone Linux build needs SDK Platform 35, Build Tools 35.0.0, JDK 17, zip and unzip. Set ANDROID_HOME and run `./build-apk.sh`. The result is build/Waymark.apk. The script generates a development key in ~/.android. Source builds use a different certificate and cannot update a prebuilt APK in place.

The optional desktop smoke test uses the Java desktop ONNX Runtime 1.22.0 jar. Set ORT_JAR to its path, then run from the project root in Bash.

```bash
mkdir -p build/test
javac -cp "$ORT_JAR" -d build/test app/src/main/java/app/waymark/{Areas,Directions,Estimate,Frame,Gazetteer,Regions,Vision,World}.java tools/{CheckModels,Benchmark,Evaluate}.java
java -cp "build/test:$ORT_JAR" app.waymark.CheckModels app/src/main/assets
```

Pass optional image filenames after the asset directory. The test draws twelve signs. It runs all five packaged models and the location rules. To time your own images, use the same Java command with app.waymark.Benchmark and pass at least two image paths after the assets directory. The first is timed separately. The SDK build, desktop tests and simulations do not replace a physical phone test of live capture and voice.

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

From the same TinyCLIP working directory with text.onnx and tokenizer.json, run `python /path/to/tools/subdivisions.py /absolute/path/to/app/src/main/assets cities15000.zip admin1CodesASCII.txt` using the [GeoNames administrative divisions](https://download.geonames.org/export/dump/admin1CodesASCII.txt). This writes areas.tsv, areas.bin, roads.bin and state-cities.tsv. Keep the order of labels.txt and roads.bin in sync.

The [Cyrillic reader](https://www.modelscope.cn/models/RapidAI/RapidOCR/resolve/v3.10.0/onnx/PP-OCRv5/rec/cyrillic_PP-OCRv5_rec_mobile.onnx) was repacked using `python tools/compact_reader.py cyrillic_PP-OCRv5_rec_mobile.onnx app/src/main/assets`. The script checks the input hash, stores large weights in half precision and preserves float32 computation.

## Credits

[Attributions and licenses](app/src/main/assets/licenses/NOTICE.txt) are also inside the APK. Key sources include the [DINOv3 country model](https://huggingface.co/Simon-Kotchou/dinov3-convnext-small-geoguessr-25k-384), [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), [RapidOCR](https://github.com/RapidAI/RapidOCR), [GeoNames](https://www.geonames.org/) and [ONNX Runtime](https://github.com/microsoft/onnxruntime).

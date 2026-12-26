![Open a book, I'll read it](store/en-US/images/featureGraphic.png)

# Voltapagina

Reads a printed book aloud. Hold your phone over the page: the app finds it, reads it, and when you turn the page it
goes on with the next one. No photos to take, nothing to tap. The name is Italian: *volta pagina* means "turn the page".

[Privacy Policy](https://giuliohome.github.io/privacyVoltapagina)

<p>
  <img src="store/en-US/images/phoneScreenshots/1.png" width="24%" alt="The page reprinted in the app's colors: the word you hear is lit up">
  <img src="store/en-US/images/phoneScreenshots/2.png" width="24%" alt="The book in a window, with what to do next written below">
  <img src="store/en-US/images/phoneScreenshots/3.png" width="24%" alt="The same words in large letters">
  <img src="store/en-US/images/phoneScreenshots/4.png" width="24%" alt="The voice settings">
</p>

- Finds the page by itself, even when it is crooked, curved near the spine, or has a strip of the facing page next to it.
  If it can't see well it tells you what to do: closer, farther away, more light.
- Starts reading after a moment, and finishes looking in the meantime. If you turn the page during the last lines, it goes
  on to the next one without a pause.
- Skips what a person reading aloud would skip: page numbers, running heads, footnotes. And it puts broken words back
  together, even across two pages.
- Shows the page reprinted, clean, with the word you hear lit up. Tap another word to go on from there. If you like, you
  can see the words in large letters.
- Can tell by itself whether the book is in Italian, English, French, German, Spanish or Portuguese.
- Has no permission to use the internet, and never saves the pages.

The app is in English and Italian, has a dark theme, and also works in landscape, on tablets, with TalkBack and with the
buttons on your headphones.

## Building it

You need the Android SDK, with its folder in `ANDROID_HOME`, and a JDK from 17 to 26 in `JAVA_HOME`: Android Studio 2026.2
comes with both. The versions are in `gradle/libs.versions.toml`.

```powershell
.\gradlew.bat :app:testDebugUnitTest   # no phone needed
.\gradlew.bat :app:installDebug
```

For Google Play, *Build > Generate Signed App Bundle / APK* in Android Studio: the key is not in the repository. Texts,
icon and screenshots of the listing are in [`store/`](store).

To try it without a book, the emulator can use a video as its camera:
`emulator -avd <name> -camera-back videofile:<file.mp4>`.

## How it is made

A single module, in Kotlin with Jetpack Compose.

- `eye/`: from the photo to the strokes, which are stretches of a printed line, and from the strokes to the letters. The
  neural networks are behind the `Net` interface, and the camera is behind `Camera`.
- `page/`: from the strokes to the text. The order of the lines, the columns, the paragraphs, what to skip, how to
  pronounce it. It knows nothing about Android.
- `speech/`: the voice. `Narrator` holds the tape of sentences, and behind two interfaces are Android's speech engine and
  audio.
- `data/`: the saved settings.
- `ui/`: one file for each screen, with the shared pieces next to them.
- At the root: `Reader`, which looks, reads and waits for the next page, the ViewModel, and `VoltapaginaApp`, which puts
  everything together.

Almost everything can be tested without a phone: the networks and the voice are fakes, and the pages in
`app/src/test/resources/pages` are what the real networks found in test photos. `ManifestTest` checks that no library
brings in extra permissions, and `VoicesTest` that no voice that needs the network ever speaks.

**The color tells you what the app is doing.** In the dark it is looking: there is the window on the book, and nothing
around it. On paper it is reading, and vermilion is the voice: the word you hear, the bookmark that moves down with it, the
button that stops it. The reasons are in `ui/Theme.kt`.

### How it reads

1. `Watcher` looks at a small copy of the picture and waits until nothing moves: a page being turned, a hand.
2. The first network says where there are lines. `Finder` turns them into strokes, each with its own curve: near the spine
   of a book the lines are not straight, and cutting out rectangles would mix each one with those above and below.
3. If the whole page is there, and it is a new one, the app takes the full-size photo. If it comes out
   blurred, it takes another.
4. `Layout` puts the strokes in order: columns, lines, what belongs to the facing page.
5. The second network reads one line at a time, straightened along its curve. `PageBuilder` joins the lines, and as soon as
   there is a whole sentence the voice begins.

### The networks

They are two [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) models, PP-OCRv6 tiny, converted to ONNX: 4 MB in all.
The one that reads knew almost seven thousand characters: `tools/alfabeto.py` kept only those of the European languages,
with the same results.

**ONNX Runtime stays at 1.27.0.**

- From 1.29 on, it collects usage data and asks for permission to use the internet. If a new version brings something into
  the manifest, `ManifestTest` fails.
- Before 1.27, and again in 1.28, it goes wrong when the phone has switched off some of its cores to save power: it writes
  outside its own memory, and the app closes as soon as it opens
  ([issue 24092](https://github.com/microsoft/onnxruntime/issues/24092)). It also happens in an emulator with six cores,
  if you give it the version for phones: `adb install --abi arm64-v8a`. Before updating it, open the app that way about
  fifty times.

**No ML Kit**, which would be the shortest way: it sends usage data to Google, and it does so through Google Play Services,
so even from an app that has no permission to use the internet.

### What Android does with the voice

- **Only voices that speak offline are used.** The others would send the text of the book to a server.
- **The engine is not always the one Android names.** Since One UI 7 Samsung keeps its own for itself and gives other apps
  Google's, but the settings, and on some phones `TextToSpeech.getDefaultEngine()` too, still say Samsung's. A missing voice
  has to be downloaded for the engine the app was given: `engineOf` tells which one it is from its voices.
- **The speech engine can shut down while it is speaking, and it tells no one.** `Narrator` checks every now and then, and
  if needed it opens another one and goes on from the word it had reached.
- **The headphone buttons go to the last app that played a sound**, but the voice is played by its engine, which is another
  app: that is why `Headset` plays a moment of silence too.

### Google Play's rules

The app uses the camera only to read the page. Pictures and text stay in memory: of what it has read it keeps the last
three pages, plus those you have yet to hear. Only the settings are saved. If any of this changes, the privacy policy and
the data safety section in the Play Console have to change too.

The text goes to the phone's speech engine, which is another app. For Google Play this is an on-device transfer: it does
not have to be declared as sharing, as long as the person using the app asks for it and expects it, but the privacy policy
has to mention it.

## License

The code is under the [MIT license](LICENSE). The PaddleOCR models are under the Apache License 2.0, ONNX Runtime is under
the MIT license. The fonts, Big Shoulders and National Park, are under the SIL Open Font License. The full texts are in
`app/src/main/res/raw/`, together with the notices of the libraries inside ONNX Runtime and CameraX, and you can read them
in the app too. The Gradle wrapper is under the Apache License 2.0.

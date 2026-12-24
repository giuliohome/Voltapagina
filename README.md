![Apri un libro, lo leggo io](store/it-IT/images/featureGraphic.png)

# Voltapagina

Legge ad alta voce un libro di carta. Si tiene il telefono sopra la pagina: la trova da sola, la legge, e quando si volta
legge quella dopo. Niente foto da scattare e niente da toccare.

[Privacy Policy](https://giuliohome.github.io/privacyVoltapagina)

<p>
  <img src="store/it-IT/images/phoneScreenshots/1.png" width="24%" alt="La pagina ristampata nei colori dell'app: la parola che si sente è in luce">
  <img src="store/it-IT/images/phoneScreenshots/2.png" width="24%" alt="La finestra sul libro, con scritto che cosa fare">
  <img src="store/it-IT/images/phoneScreenshots/3.png" width="24%" alt="Le stesse parole in grande">
  <img src="store/it-IT/images/phoneScreenshots/4.png" width="24%" alt="Le impostazioni della voce">
</p>

- Trova la pagina da sola, anche storta, curva vicino alla piega o con un pezzo di quella accanto. Se non la vede bene dice
  che cosa fare: più vicino, più lontano, più luce.
- Comincia a leggere dopo un attimo, e intanto finisce di guardare. Se si volta pagina mentre dice le ultime righe, passa a
  quella dopo senza fermarsi.
- Salta quello che chi legge ad alta voce salterebbe: i numeri di pagina, i titoli correnti, le note. E ricuce le parole
  spezzate, anche fra una pagina e l'altra.
- La pagina si vede ristampata, pulita, con in luce la parola che si sente. Toccandone un'altra riparte da lì. Chi vuole può
  vedere le parole in grande.
- Riconosce da sola se il libro è in italiano, inglese, francese, tedesco, spagnolo o portoghese.
- L'app non ha il permesso di usare internet, e le pagine non vengono salvate.

È in italiano e in inglese, con il tema scuro, e funziona anche di traverso, sui tablet, con TalkBack e con i tasti delle
cuffie.

## Compilarla

Servono l'SDK di Android, con la sua cartella in `ANDROID_HOME`, e un JDK dal 17 al 26 in `JAVA_HOME`: Android Studio 2026.2 li
porta tutti e due. Le versioni sono in `gradle/libs.versions.toml`.

```powershell
.\gradlew.bat :app:testDebugUnitTest   # senza telefono
.\gradlew.bat :app:installDebug
.\gradlew.bat :app:assembleTrial       # come quella vera, ma con la firma di prova: si installa accanto
```

Per Google Play si usa *Build > Generate Signed App Bundle / APK* di Android Studio: la chiave non è nel repository. I
testi, l'icona e gli screenshot della scheda sono in [`store/`](store).

Per provarla senza un libro, l'emulatore accetta un video al posto della fotocamera:
`emulator -avd <nome> -camera-back videofile:<file.mp4>`.

## Com'è fatta

Un solo modulo, in Kotlin con Jetpack Compose.

- `eye/`: dalla foto ai tratti, e dai tratti alle lettere. Le reti neurali stanno dietro l'interfaccia `Net`, e la
  fotocamera dietro `Camera`.
- `page/`: dai tratti al testo. L'ordine delle righe, le colonne, i capoversi, che cosa si salta, come si pronuncia. Non sa
  niente di Android.
- `speech/`: la voce. `Narrator` tiene il nastro delle frasi, e dietro due interfacce ci sono il motore vocale e l'audio di
  Android.
- `data/`: le scelte salvate.
- `ui/`: una schermata per file, con accanto i pezzi in comune.
- Nella radice: `Reader`, che guarda, legge e aspetta la pagina dopo, il ViewModel, e `VoltapaginaApp`, che monta il tutto.

Quasi tutto si prova senza telefono: le reti e la voce sono finte, e le pagine in `app/src/test/resources/pages` sono quello
che le reti vere hanno trovato in fotografie di prova. `ManifestTest` controlla che nessuna libreria porti dentro permessi in
più, e `VoicesTest` che non parli mai una voce che usa la rete.

**Il colore dice che cosa sta facendo.** Al buio guarda: c'è la finestra sul libro, e intorno niente. Sulla carta legge, e il
vermiglio è la voce: la parola che si sente, il segnalibro che scende con lei, il tasto per fermarla. I motivi sono in
`ui/Theme.kt`.

### Come legge

1. `Watcher` guarda l'immagine rimpicciolita e aspetta che non si muova più niente: una pagina che si volta, una mano.
2. La prima rete dice dove ci sono righe. `Finder` ne ricava dei tratti, ognuno con la sua curva: vicino alla piega di un
   libro le righe non sono diritte, e ritagliare rettangoli mescolerebbe quella sopra con quella sotto.
3. Se la pagina c'è tutta ed è nuova si fa la foto grande. Se viene mossa se ne fa un'altra.
4. `Layout` mette in ordine i tratti: colonne, righe, che cosa appartiene alla pagina accanto.
5. La seconda rete legge una riga alla volta, raddrizzata lungo la sua curva. `PageBuilder` attacca le righe, e appena c'è una
   frase intera la voce comincia.

### Le reti

Sono due modelli di [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), PP-OCRv6 tiny, convertiti in ONNX: 4 MB in
tutto. Quello che legge conosceva quasi settemila caratteri: `tools/alfabeto.py` ha tenuto solo quelli delle lingue europee,
con gli stessi risultati.

**ONNX Runtime resta alla 1.27.0.**

- Dalla 1.29 raccoglie dati sull'uso e chiede il permesso di usare internet. Se una versione nuova porta qualcosa nel manifesto,
  `ManifestTest` si ferma.
- Prima della 1.27, e di nuovo nella 1.28, sbaglia se il telefono ha spento una parte dei processori per consumare meno: scrive
  fuori dalla sua memoria, e l'app si chiude appena aperta ([issue 24092](https://github.com/microsoft/onnxruntime/issues/24092)).
  Succede anche in un emulatore con sei processori, se gli si dà la versione per i telefoni: `adb install --abi arm64-v8a`. Prima
  di aggiornarla va aperta così una cinquantina di volte.

**Niente ML Kit**, che sarebbe la strada più corta: manda a Google dati sull'uso, e lo fa attraverso i Google Play Services,
quindi anche da un'app senza il permesso di usare internet.

### Che cosa fa Android con la voce

- **Si usano solo voci che parlano senza rete.** Le altre manderebbero il testo del libro a un server.
- **Il motore vocale si può chiudere mentre parla, e non avvisa nessuno.** `Narrator` controlla ogni tanto, e se serve ne apre
  un altro e riprende dalla parola a cui era.
- **I tasti delle cuffie vanno all'ultima app che ha suonato**, ma la voce la suona il suo motore, che è un'altra app: per
  questo `Headset` suona anche lui un attimo di silenzio.

### Le regole di Google Play

L'app usa la fotocamera, e la usa solo per leggere la pagina. Le immagini e il testo restano in memoria: di quello che ha
letto tiene le ultime tre pagine, e quelle ancora da sentire. Su disco vanno solo le scelte. Se cambia una di queste cose,
vanno cambiate anche la privacy policy e la sezione sulla sicurezza dei dati nella Play Console.

Il testo passa al motore vocale del telefono, che è un'altra app. Per Google Play è un trasferimento sul dispositivo: non è una
condivisione da dichiarare finché lo chiede chi usa l'app e se lo aspetta, ma la privacy policy lo deve dire.

## Licenza

Il codice ha la [licenza MIT](LICENSE). I modelli di PaddleOCR hanno la licenza Apache 2.0, ONNX Runtime la licenza MIT. I
caratteri, Big Shoulders e National Park, hanno la SIL Open Font License. I testi sono in `app/src/main/res/raw/`, insieme alle
note delle librerie che ONNX Runtime e CameraX hanno dentro, e si leggono anche nell'app. Il wrapper di Gradle ha la licenza
Apache 2.0.

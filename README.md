# InstantSpoofer

Cámara virtual para las instantáneas de Instagram. App Android + módulo Xposed (API clásica, compatible con **Vector / LSPosed**) que sustituye la cámara de Instagram por una foto o un vídeo elegido por ti.

<p align="center">
  <img src="docs/onboarding.png" width="240" alt="Bienvenida" />
  <img src="docs/main.png" width="240" alt="Pantalla principal" />
</p>

## Qué hace

- **Onboarding a pantalla completa** con estética modo oscuro de Instagram y selector de **idioma ES / EN** (por defecto español): bienvenida → root → dependencias (Vector / Zygisk / módulo) → app objetivo.
- **Vista previa en formato instantánea**: cuadrado 1:1 con esquinas muy redondeadas y anillo degradado.
- **Zoom y encuadre con los dedos**: pellizca para hacer zoom, arrastra para recolocar y doble toque para restablecer. Lo que ves es exactamente lo que se transmite.
- **Sin botón extra**: toca el cuadrado para abrir el selector de fotos y vídeos del sistema (se ve un `+` y el aviso cuando está vacío). También puedes **compartir** una foto o vídeo desde la galería con InstantSpoofer y se carga directamente.
- **Recorte automático a 1 minuto** en vídeos; las imágenes se convierten en un mp4 H.264 en bucle.
- **Botón circular degradado** de play / stop.
- **Notificación persistente minimalista** ("InstantSpoofer · Activo en Instagram") con el icono vectorial de la app y acción **Detener**.
- **Al detener se recupera la cámara real**: se cierra Instagram y, la próxima vez que lo abras, los hooks no tocan la cámara y funciona la cámara normal.
- **Ajustes**: idioma, app objetivo mediante catálogo de aplicaciones, abrir la app automáticamente al iniciar, repetir el tutorial y créditos.

## Requisitos

- Root con `su` (KernelSU o Magisk).
- Zygisk (NeoZygisk, Zygisk Next…) + **Vector** o LSPosed con soporte del API clásico de Xposed (`de.robv.android.xposed`).
- Android 10 o superior (minSdk 29).
- Probado en Samsung Galaxy S23 Ultra (SM-S918U1, One UI 9 / Android 17) con KernelSU + NeoZygisk + Vector 2.2.

## Instalación

1. Descarga el APK desde [Releases](../../releases).
2. Instálalo y ábrelo: el onboarding te pedirá root y activará el módulo en Vector automáticamente.
3. Concede root a InstantSpoofer en KernelSU/Magisk cuando lo pida.
4. Toca el cuadrado para elegir una foto o vídeo, ajusta el encuadre y pulsa el botón de play.

## Compilar

No usa Gradle: el build es `aapt2 → javac → d8 → zipalign → apksigner` con el SDK de Android.

```bash
./build.sh
```

- Salida: `dist/InstantSpoofer-1.1.5.apk`.
- Necesita JDK 11+ y Android SDK (build-tools y platform; se autodetectan en `ANDROID_HOME` / `ANDROID_SDK_ROOT`, o en `/tools/codex/android-sdk`).
- La firma usa un keystore de debug local en `.signing/` (ignorado por git).

## Cómo funciona

1. Al elegir un archivo, la app guarda el original como `spoofer_source` y muestra la vista previa (imagen con orientación EXIF corregida o fotograma del vídeo).
2. Al pulsar play, **MediaProcessor** genera `spoofer_media.mp4` a 1080×1440 (3:4), el tamaño de la superficie de previsualización que usa Instagram en Instantáneas:
   - **Imagen**: renderiza el fotograma 3:4 completo con `BitmapShader`, de modo que el cuadrado 1:1 elegido (866×866) queda centrado en el centro de la ventana visible de Instagram (990×866) y el resto continúa la imagen; lo codifica con `MediaCodec` + `MediaMuxer`.
   - **Vídeo**: `VideoTranscoder` decodifica con `MediaCodec` a una `SurfaceTexture`, dibuja en OpenGL ES el fotograma 3:4 completo usando la matriz de la textura (el cuadrado central 866×866 es el encuadre 1:1), codifica en H.264 y le copia el audio AAC; corta a 60 s si hace falta. (Antes se exportaba 720×1280 y MediaPlayer lo estiraba a 1080×1440, aplastando la imagen en vertical.)
3. **SpooferConfig** ejecuta con `su` un script que escribe `media.mp4` + `config.json` (`{"active":true,"media":"..."}`) en `/data/data/<app objetivo>/files/instantspoofer/` con propietario y contexto SELinux de la app objetivo, habilita el módulo y fija su scope en Vector con su CLI y hace `am force-stop` de la app.
4. **Hook Camera2** (`hook/HookMain`, `Camera2Hook`, `HookState`): `CameraManager.openCamera`, `CameraDeviceImpl.createCaptureSession*`, `CaptureRequest.Builder.addTarget/removeTarget/build`, `ImageReader.newInstance`. Sólo actúa cuando `config.json` está activo: sustituye las salidas de la cámara por un `Surface` dummy y reproduce el medio en las superficies reales de la app (`MediaPlayer` para la preview y un `FeedThread` con `MediaCodec` para readers). El visor de Instantáneas de Instagram recorta el cuadrado central del feed, donde va el encuadre 1:1, sin bandas ni degradados.
5. Al detener (botón o notificación) se escribe `{"active":false}` y se hace `am force-stop` de la app objetivo; la próxima vez que se abra, los hooks están desactivados y la cámara real funciona con normalidad.

## Estructura

```
app/src/main/java/com/samilososami/instantspoofer/
├── MainActivity.java        pantalla principal (cuadrado + gestos + play)
├── OnboardingActivity.java  tutorial de 4 pantallas
├── SettingsActivity.java    idioma, app objetivo, opciones y créditos
├── AppPickerActivity.java   catálogo de aplicaciones
├── SpooferService.java      notificación persistente + detener
├── hook/                    módulo Xposed (HookMain, Camera2Hook, HookState, FeedThread)
├── ui/                      InstantPreviewView, PlayButton, GradientTextView, Ui
└── util/                    Prefs, Lang, Root, Deps, SpooferConfig, MediaProcessor, VideoTranscoder, Transform
```

## Limitaciones

- Solo engancha la API **Camera2** (no Camera1).
- Los `ImageReader` en formato JPEG no se alimentan; sí las superficies de preview y los readers YUV/PRIVATE.
- Al detener la transmisión se cierra la app objetivo para restaurar la cámara real.
- Si reinstalas la app y KernelSU le asigna otro UID, tendrás que volver a concederle root en KernelSU.
- Proyecto personal/educativo, sin garantías.

## Créditos

Creado por **Sami González Kamel** ([@samilososami](https://github.com/samilososami)).

La técnica de hook de cámara virtual está inspirada en [Yaahua/vcam](https://github.com/Yaahua/vcam) (MIT, Copyright (c) 2021 w2016561536).

## Licencia

MIT — consulta [LICENSE](LICENSE).

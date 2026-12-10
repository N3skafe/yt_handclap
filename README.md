# Sena Cue (project sena)

Hands-free playback control for the YouTube app already installed on the phone. Say **HI SENA**, then hold one hand shape. Speech and vision stay on the device.

Android 8.0+ · Kotlin · version 1.1.0 · [MIT](LICENSE)

## Screen

The screen you open is the controller. The power button starts and stops listening, the four cards name the hand shapes, and the gear at the top opens language and appearance.

<p align="center">
  <img src="docs/after_Sena%20Cue.png" width="230" alt="Sena Cue in Korean. Status is stopped, four gesture cards are shown, and the setup list is collapsed.">
  <img src="docs/afterEn1_Sena%20Cue.png" width="230" alt="Sena Cue in English. Status is Stopped, and the setup list is open through notification access.">
</p>
<p align="center"><sub>Korean, setup collapsed · English, setup open</sub></p>

Setup is the first-launch checklist. Camera, microphone, and notifications are phone permissions. Notification access lets the app see YouTube's media session. Shorts accessibility is separate, and these shots still show it as needed. Display over other apps is optional. The lines under the rows repeat that state in text.

<p align="center">
  <img src="docs/aftersettings_Sena%20Cue.png" width="230" alt="Korean setup list expanded. Shorts accessibility is marked needed, with status text and an app settings link below the rows.">
  <img src="docs/afterEnsetting_Sena%20Cue.png" width="230" alt="English setup list scrolled through Shorts accessibility, display over apps, status lines, and Latest result.">
</p>
<p align="center"><sub>Korean setup · English setup</sub></p>

The earlier screen put language, appearance, permissions, and start on separate buttons. The current screen keeps those actions and puts the gesture names next to the power button.

<p align="center">
  <img src="docs/before_Sena%20Cue.png" width="230" alt="Earlier Korean Sena Cue screen. Language and appearance selectors sit above a vertical list of permission, settings, and start buttons.">
</p>
<p align="center"><sub>Earlier screen, Korean</sub></p>

## Highlights

- On-device wake word (`sherpa-onnx`) and hand gestures (`MediaPipe`). No account and no API key.
- One wake, one command: open palm pauses, thumbs-up plays, thumb down skips next, closed fist skips previous.
- Regular videos use YouTube's media session. Shorts fall back to an accessibility tap or swipe only while YouTube is in front.
- The camera stays closed until the wake word, then closes again after one gesture or about ten seconds.
- The merged manifest has no `INTERNET` permission. On Android 12 and later the listener's default is to receive no notification types.
- UI in English, Korean, Simplified Chinese, and Japanese, with system, light, or dark appearance.

## Intent and delivery

The goal was a hands-free YouTube controller that does not keep the camera open and does not send audio or frames off the phone. The current code is a wake-gated command loop with a narrow privilege boundary. It is not a store release.

| Intent | What the code does | Tradeoff |
|---|---|---|
| Control YouTube with a hand, without touching the screen | Wake word **HI SENA**, then one of four gestures | The camera opens only after the wake word, for about ten seconds |
| Keep speech and video on the device | Recognition runs locally. MediaPipe's merged `INTERNET` permission is removed | Those SDK stats cannot be uploaded. A non-sensitive queue may remain on the device and is excluded from backup |
| Cover both regular videos and Shorts | Media session first. Accessibility tap or swipe only if the session does not offer the action, YouTube is in front, and the screen is unlocked | Shorts need a separate, narrower path because the session often does not advertise those actions |
| A controller that is ready whenever YouTube is open | Control starts only from the visible app screen. It does not start on boot and does not restart after process death | The user stays in control. Background camera and microphone restarts were rejected |
| A screen that explains itself | Power button, gesture cards, and a setup checklist. Language and appearance sit in a settings sheet | The control rules are unchanged. The old stacked-button screen was the development UI |
| Usable beyond one language | Four locales and light, dark, or system appearance | The wake phrase itself stays English: **HI SENA** |

## How it is built

```mermaid
flowchart LR
    MIC["Microphone"] --> KWS["Wake word\nsherpa-onnx"]
    KWS -->|"HI SENA"| CAM["Front camera\nabout 10 seconds"]
    CAM --> HAND["Gesture\nMediaPipe"]
    HAND --> CMD["One command\npause, play, next, previous"]
    CMD --> SESSION["YouTube media session"]
    CMD --> AX["Accessibility gesture\nShorts only"]
```

`ControlService` owns the microphone, the camera, and the command. The activity only requests permissions and starts or stops that service. A small state machine allows one stage at a time: waiting, opening the camera, recognizing, dispatching, cleaning up. A second wake word during a session is ignored.

The YouTube package is the only media target. YouTube Music and other players are not controlled.

## Decisions that mattered

- **Wake word before camera.** An always-on camera would drain the battery and widen the privacy surface. The microphone listens for one phrase. Frames are copied in memory, classified, and discarded.
- **Media session before accessibility.** A regular video can be paused or skipped through Android's media session. Shorts often do not expose that action, so the app sends a fixed tap or vertical swipe, and only while YouTube is the foreground app and the screen is unlocked.
- **No network permission.** The app does not upload audio or frames. A dependency still merged `INTERNET` for its own stats, so the manifest removes that permission at merge time. See [Security review](#security-review).
- **Start only from a visible screen.** Android's foreground-service rules and the product rule match: the user taps the power button while Sena Cue is on screen. There is no boot receiver.

## Use it

You need Android 8.0 or later, a front camera, a microphone, and the YouTube app. The steps below are the screen in [Screen](#screen). The gear is Settings, and the checklist is Setup.

1. Install and open **Sena Cue**.
2. Open **Settings** at the top to choose the language and the appearance.
3. In **Setup**, allow the camera, the microphone, and notifications on Android 13 or later.
4. Open notification access and turn this app on, then come back. Android shows other apps' media sessions only to apps with this access. Sena Cue uses that list to find YouTube.
5. Optional: allow display over other apps. When **HI SENA** is heard, a banner appears briefly over YouTube and the phone vibrates. The banner does not take touches.
6. For Shorts, also turn on the Sena Cue accessibility service. Regular videos do not need it.
7. While this screen is visible, tap the large power button. Control does not start on boot.
8. Switch to YouTube and play a video. While Sena Cue is waiting, the camera stays closed.
9. Say **HI SENA**, pause, then hold one shape toward the front camera for about a quarter of a second:
    - Open palm: pause
    - Thumbs-up: play
    - Thumb down: next
    - Closed fist: previous
10. Tap the power button again, or **Stop control** in the status notification.

If ten seconds pass with no confirmed gesture, no command is sent. If YouTube has no active session, the status says so.

Sena Cue does not play, embed, or download video. It does not seek, change the volume, or close YouTube. It does not like, comment, share, or subscribe. Ads and live streams are outside this control.

## Privacy

This app does not collect an account, a profile, or analytics of its own. Microphone audio is used only to judge the wake word. Camera frames are used only to classify the hand. Neither is saved or uploaded. The accessibility service reads the foreground package name, not the words on screen. The notification listener exists to list media sessions. On Android 12 and later its default filter accepts no notification types, so message bodies are not delivered unless the user later changes that filter. On Android 11 and below the platform still delivers notifications; the app does not read or store them. Logs keep whether a title or media id exists, not the title or id itself. Package names can still appear in logs because they identify the target app, not the video. App data is excluded from cloud backup and device-to-device transfer.

## Security review

The sensitive part of this project is not a new network feature. It is a process that can see the camera, the microphone, notification access, and an accessibility service. The review asked whether that process collects more than the four playback commands need.

The pass covered the Kotlin sources, the manifest, resources, and Gradle settings, plus permissions and components merged in from dependencies. MediaPipe's stats logger was checked in bytecode. Android's notification-type filter and media-session permission check were checked against AOSP. The question was data leaving the phone, not a generic checklist.

No finding was rated high. Six items were fixed, and one was left for a later store build:

| Item | What was wrong | What changed |
|---|---|---|
| Media titles and ids in logcat | Debug logs wrote titles and media ids for every active session, including apps other than YouTube | Logs now record only that a title or id exists, and whether the identity changed |
| Merged `INTERNET` | MediaPipe pulled in a stats uploader. The app itself never asked for the network | The merge removes `INTERNET`, so the upload cannot run |
| Notification listener scope | The listener was only there to list media sessions, but the process received every notification | On Android 12 and later the default type filter is empty |
| Accessibility gestures | A tap or swipe could be dispatched when the reported foreground app was YouTube, including on a locked or dark screen | Gestures also require an interactive, unlocked screen. If that check cannot be made, nothing is sent |
| Task hijacking on Android 8–10 | Another app could attach a screen to this app's task and imitate the permission guide | `taskAffinity` is empty. Raising minSdk to 30 would close the remaining gap and drop Android 8–10 |
| JitPack | Any missing dependency could have been resolved from JitPack | Only the sherpa-onnx group is allowed |
| Debug signing on release | The public debug key cannot be a store upload key | Left as-is so a debug install can be updated in place. Not for Play or wide distribution |

The same pass ruled out several collection paths because the code for them is absent: no WebView, no HTML rendering, no QR decoder, no OCR or language model on camera frames, and no parser for image files. A frame is pixels for the hand classifier. The classifier output is one of four gesture names or nothing. Models are read from the APK assets, not downloaded at runtime. `<queries>` names the YouTube package only.

Some defenses were reviewed and not taken. `ACCESS_NETWORK_STATE` stays because it grants no data access and the stats library uses it. Checksums for dependencies were not added. A liveness check for a photo of a hand was skipped because a false rejection costs more than the playback command it would block. Obfuscation was skipped because the source is already public.

The later UI redesign was reviewed again with the same rule: do not collect data. It added no logging, storage, network, or permission. The full write-up, including residual risk, is [docs/SECURITY_REVIEW.md](docs/SECURITY_REVIEW.md).

## Build

- JDK 17 or later
- Android SDK, with `sdk.dir` in `local.properties`
- Compile SDK 37.2, target SDK 37, minimum SDK 26

```
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

## License

Source code in this repository is under the [MIT License](LICENSE). Copyright (c) 2026 neskafe3112.

Bundled models and third-party libraries keep their own upstream licenses. That includes the sherpa-onnx keyword model, the MediaPipe gesture model, Pretendard (SIL Open Font License, see `app/src/main/assets/licenses/Pretendard-OFL.txt`), and the Android, ONNX Runtime, sherpa-onnx, and MediaPipe dependencies. The MIT grant covers this app's own source code.

<details>
<summary>한국어</summary>

Sena Cue는 폰에 설치된 유튜브 앱의 재생을 제어합니다. 영어로 **HI SENA**라고 말한 뒤, 손바닥은 일시정지, 엄지 올림은 재생, 엄지 내림은 다음, 주먹은 이전입니다. 음성과 손 인식은 폰 안에서 이루어집니다. 위쪽 [Screen](#screen) 캡처가 지금 화면(한국어, 영어)과 이전 버튼 화면입니다.

목표는 화면을 건드리지 않고 유튜브를 제어하되, 카메라와 마이크를 상시로 열어 두지 않는 것이었습니다. 지금 코드는 호출어 한 번에 명령 한 번인 짧은 루프입니다. 스토어 배포본은 아닙니다.

| 의도 | 실제 | 선택 |
|---|---|---|
| 손만으로 제어 | **HI SENA** 뒤에만 카메라를 약 10초 염 | 대기 중에는 카메라를 닫아 둠 |
| 음성·영상을 기기 안에 둠 | 인식은 로컬. MediaPipe가 넣은 `INTERNET`은 병합 단계에서 제거 | 사용 통계는 올리지 못함. 민감하지 않은 대기열이 기기에 남을 수 있고, 백업에서는 제외됨 |
| 일반 영상과 Shorts | 미디어 세션이 우선. 동작이 없고 유튜브가 앞이며 화면이 잠금 해제일 때만 접근성 탭·스와이프 | Shorts는 세션이 동작을 알리지 않는 경우가 많음 |
| 유튜브만 켜져 있어도 대기 | 앱 화면이 보일 때만 시작. 부팅 자동 시작과 프로세스 사망 후 재시작 없음 | 사용자가 시작과 종료를 직접 함 |
| 설명이 되는 화면 | 전원 버튼, 제스처 카드, 준비 체크리스트. 언어와 화면 모드는 설정 시트 | 제어 규칙은 그대로 두고 개발용 버튼 나열만 바꿈 |
| 한 언어만 쓰지 않음 | 영어, 한국어, 중국어 간체, 일본어. 라이트, 다크, 시스템 | 호출어는 영어 **HI SENA** 그대로 |

설정에서 언어와 화면 모드를 고릅니다. 준비 카드에서 카메라, 마이크, Android 13 이상이면 알림, 그리고 알림 접근을 켭니다. Shorts는 접근성 서비스가 추가로 필요합니다. 다른 앱 위 표시는 선택입니다. 허용하면 호출어가 들릴 때 짧은 배너가 뜨고, 그 배너는 터치를 받지 않습니다.

이 화면이 보이는 동안 큰 전원 버튼을 누른 뒤 유튜브로 돌아갑니다. **HI SENA**라고 말하고, 약 10초 안에 같은 손 모양을 0.25초 정도 유지합니다. 끝나면 전원 버튼이나 알림의 **제어 중지**를 누릅니다.

영상을 재생·내장·다운로드하지 않습니다. 유튜브 뮤직과 다른 앱, 탐색, 음량, 좋아요, 댓글, 공유, 구독, 광고, 라이브는 제어하지 않습니다.

계정, 프로필, 자체 통계는 모으지 않습니다. 마이크는 호출어 판정에만, 카메라는 손 모양 판정에만 씁니다. 둘 다 저장하거나 올리지 않습니다. 접근성은 화면 글자가 아니라 앞에 있는 앱의 패키지 이름만 읽습니다. 알림 접근은 미디어 세션 목록용입니다. Android 12 이상은 기본으로 알림 유형을 받지 않습니다. Android 11 이하는 알림이 프로세스에 들어오지만, 앱은 읽거나 저장하지 않습니다. 로그에는 제목과 미디어 ID 원문 대신 있는지 여부만 남깁니다.

보안 점검은 이 권한이 네 가지 재생 명령에 필요한 것보다 많은 데이터를 가져가는지를 봤습니다. 소스, 병합 매니페스트, 의존성 권한, MediaPipe 통계 로거의 바이트코드, 알림 필터와 미디어 세션 권한의 AOSP 동작을 확인했습니다. 높음 등급은 없었습니다. 로그의 제목·ID, 병합된 `INTERNET`, 알림 수신 범위, 잠금 화면 제스처, 작업 친화성, JitPack 범위를 고쳤습니다. release를 debug 키로 서명하는 것은 개발용 폰에 덮어 설치하려고 남겨 두었고, 스토어 배포 키는 아닙니다. 카메라 입력은 QR, 글자 인식, 언어 모델로 해석하지 않습니다. 결과는 손 모양 네 가지 아니면 없음입니다. 이후 UI 변경도 같은 기준으로 다시 봤고, 수집·로그·네트워크·권한 추가는 없었습니다. 전체 기록은 [docs/SECURITY_REVIEW.md](docs/SECURITY_REVIEW.md)입니다.

</details>

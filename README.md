# myRemoteCon

개인용 Android TV / Google TV / LG webOS 리모컨 앱입니다. Kotlin + Jetpack Compose(Material 3)로 작성했으며, 어두운 배경의 물리 리모컨 형태 UI와 한국어 문구를 사용합니다.

지원 연결 방식은 세 가지입니다.

1. **Android TV (Wi-Fi)** — Android TV Remote Protocol v2
2. **LG webOS (Wi-Fi)** — LG Smart TV 및 webOS 스마트 모니터(MyView 등)
3. **블루투스 (HID)** — 휴대전화를 키보드/미디어/마우스 HID 장치로 등록

상단 연결 바에서 모드와 기기를 바꿀 수 있습니다.

## 요구 사항

- Android Studio Ladybug 이상 권장
- JDK 17 이상
- Android SDK Platform 35, Build-Tools 35
- 실제 기기: minSdk 28 (Android 9) 이상  
  Bluetooth HID(`BluetoothHidDevice`)는 API 28부터 제공됩니다.

에뮬레이터에서는 Wi-Fi 검색, TLS 페어링, Bluetooth HID가 실제 TV와 다르게 동작하거나 지원되지 않을 수 있습니다. 가능하면 실제 휴대전화와 TV로 확인하세요.

## 빌드 및 설치

### Android Studio

1. 이 저장소를 엽니다.
2. Gradle Sync가 끝나면 휴대전화를 USB 디버깅으로 연결합니다.
3. `app` 구성을 선택하고 Run 합니다.

### 명령줄

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

디버그 APK는 `app/build/outputs/apk/debug/app-debug.apk`에 생성됩니다.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions CI는 단위 테스트, lint, 디버그 APK 빌드를 수행합니다.

## Android TV / Google TV (Wi-Fi) 연결

1. 휴대전화와 TV를 **같은 Wi-Fi**에 연결합니다.
2. 앱 상단 바에서 **Android TV** 모드를 고릅니다.
3. **주변 기기 검색**을 누릅니다. 앱은 mDNS `_androidtvremote2._tcp.` 서비스를 찾습니다.
4. 목록에 없으면 TV의 IP 주소를 직접 입력합니다.
5. 처음 연결하면 TV 화면에 **6자리 16진수 코드**가 나타납니다. 앱에 그대로 입력합니다.
6. 앱은 자체 서명 클라이언트 인증서를 기기에 저장하고, 이후에는 포트 6466으로 다시 연결합니다.

지원 동작:

- 방향키, 확인, 뒤로, 홈, 메뉴
- 음량/음소거, 전원, 재생/일시정지, 되감기, 빨리감기, 채널
- 외부입력(`KEYCODE_TV_INPUT`)과 HDMI 1–4 / TV 직접 전환
- 텍스트 입력(IME), YouTube/Netflix 등 앱 딥링크
- ping/keepalive 및 자동 재연결
- MAC 주소를 저장한 경우 Wake-on-LAN

페어링은 포트 6467, 리모컨 채널은 포트 6466을 사용합니다. 둘 다 TLS이며 메시지는 varint 길이 접두 protobuf입니다.

## LG webOS (Wi-Fi) 연결

LG TV와 webOS 스마트 모니터(MyView 등)를 대상으로 합니다.

1. 휴대전화와 TV/모니터를 같은 네트워크에 둡니다.
2. 상단 바에서 **LG webOS** 모드를 고릅니다.
3. **주변 기기 검색**을 누릅니다. SSDP로 `urn:lge-com:service:webos-second-screen:1`을 찾습니다.
4. 검색이 안 되면 IP를 직접 입력합니다.
5. 앱은 먼저 `wss://<ip>:3001`에 연결하고, 실패하면 `ws://<ip>:3000`으로 재시도합니다.
6. 첫 연결 시 TV 화면에 **연결 허용** 창이 뜹니다. 기존 리모컨으로 허용하세요.
7. TV가 돌려준 `client-key`는 기기별로 저장되며, 다음 연결부터는 다시 묻지 않습니다.

지원 동작:

- 포인터 입력 소켓(`ssap://com.webos.service.networkinput/getPointerInputSocket`)으로 `UP`/`DOWN`/`LEFT`/`RIGHT`/`ENTER`/`BACK`/`HOME`/`MENU`/`EXIT` 및 터치패드 이동/클릭
- 음량/음소거 SSAP (`audio/volumeUp`, `audio/volumeDown`, `audio/setMute`)
- 외부입력 `ssap://tv/getExternalInputList` / `ssap://tv/switchInput`, 실패 시 `INPUT_HUB`
- 전원 끄기 `ssap://system/turnOff`
- 텍스트 입력 `insertText` / `sendEnterKey` / `deleteCharacters`
- 앱 실행 `ssap://system.launcher/launch`
- MAC 주소가 있으면 Wake-on-LAN으로 전원 켜기

### LG 페어링 참고

- TV 설정에서 모바일 원격 접속 관련 옵션이 꺼져 있으면 연결이 거절될 수 있습니다. 메뉴 이름은 모델·연식마다 다릅니다.
- 허용 창을 놓치면 TV의 연결 관리 화면에서 등록된 기기를 지운 뒤 다시 시도하세요.
- 일부 최신 webOS는 3001 포트의 자체 서명 인증서를 사용합니다. 앱은 로컬 네트워크에서 해당 인증서를 신뢰하도록 처리합니다.
- 사운드바가 HDMI ARC 등으로 연결된 경우 절대 음량 설정이 무시될 수 있습니다. 앱은 상대 음량 업/다운을 사용합니다.
- YouTube처럼 자체 화상 키보드를 그리는 앱에서는 `insertText`가 성공해도 글자가 들어가지 않을 수 있습니다.

## 블루투스 HID 연결

1. 상단 바에서 **블루투스** 모드를 고릅니다.
2. Android 12 이상에서는 `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE` 권한을 허용합니다. Android 9–11에서는 위치 권한이 필요할 수 있습니다.
3. **이 휴대전화를 검색 가능하게 만들기**를 누른 뒤, TV 블루투스 설정에서 휴대전화를 페어링합니다.
4. 앱의 본딩 목록에서 TV를 선택해 연결/해제합니다.

앱은 키보드(방향키, Enter, Esc, Backspace, ASCII 입력), Consumer Control(홈, 뒤로, 음량, 전원, 미디어), 마우스(터치패드)를 하나의 HID 디스크립터로 등록합니다.

블루투스가 꺼져 있거나 제조사 펌웨어가 `BluetoothHidDevice`를 지원하지 않으면 한국어 안내 메시지를 표시합니다.

## 제한 사항

- **절전 해제**: Wake-on-LAN은 TV가 네트워크 대기(network standby) 상태일 때 동작할 가능성이 큽니다. 완전 전원 차단이나 깊은 절전(deep sleep)에서는 무선랜이 꺼져 매직 패킷을 받지 못할 수 있습니다. MAC 주소는 TV 네트워크 설정에서 확인하세요.
- **검색**: mDNS/SSDP는 같은 L2 네트워크, AP 격리 해제, 멀티캐스트 허용이 필요합니다. 게스트 Wi-Fi나 VLAN이 나뉘면 IP 직접 입력을 사용하세요.
- **Android TV 프로토콜**: Google이 공식 공개한 SDK가 아니며, TV 소프트웨어 업데이트에 따라 일부 키나 앱 링크가 달라질 수 있습니다.
- **LG webOS**: 모델·연식·국가별 펌웨어에 따라 포인터 소켓, 앱 ID, 전원 관련 API가 다를 수 있습니다. 스마트 모니터는 TV 입력/채널 키가 동작하지 않을 수 있습니다.
- **블루투스 HID**: 모든 제조사가 HID Device 프로필을 열어 두지 않습니다. 일부 TV는 휴대전화를 키보드/마우스로만 인식하고 홈/뒤로 같은 Consumer 키를 무시할 수 있습니다. 블루투스 텍스트 입력은 ASCII만 지원하며 한글은 Wi-Fi 모드를 사용하세요. 외부입력 버튼은 Consumer Media Select를 보내고, HDMI 직접 전환은 Wi-Fi 모드가 필요합니다.
- **앱 바로가기**: Android TV는 딥링크, LG는 앱 ID를 사용합니다. 설치되지 않은 앱은 실행되지 않습니다.
- 이 앱은 Google 또는 LG의 공식 앱이 아닙니다.

## 프로젝트 구조

- `protocol/` — Android TV 프레이밍/protobuf/페어링 시크릿, HID 리포트, webOS SSAP/포인터/SSDP
- `transport/` — Wi-Fi Android TV, LG webOS, Bluetooth HID 구현
- `session/` — 모드 전환과 연결 상태
- `ui/` — Compose 리모컨 화면

단위 테스트는 프레이밍, 페어링 시크릿, HID 리포트, SSAP/포인터 인코딩, 연결 상태 전환을 검증합니다.

# RPG Server Portfolio

Minecraft Paper 기반 RPG 서버 플러그인과 캐시 충전 자동화 Android 앱의 포트폴리오 공개용 소스 스냅샷입니다.

## 공개 범위

- src/main/java/org/y0x79min/rPG_Server: 서버 플러그인 공개용 소스입니다.
- android-sms-forwarder: 입금 문자를 Cashweb API로 전달하는 Android 앱입니다.
- 원본 프로젝트의 운영 설정과 운영 데이터는 포함하지 않습니다.
- 캐시 충전 화면의 계좌 안내 문구는 운영 설정의 `cash.deposit-account-display`에서 읽습니다.
- DB 접속정보, 운영 서버 주소와 웹 접근 토큰은 공개용 플레이스홀더로 치환했습니다.
- 서버 플러그인은 의존성과 리소스가 제외되어 독립 빌드되지 않으며, Android 앱은 별도 Gradle 프로젝트로 포함합니다.

## 기술 스택

- Java 25
- Paper 26.2
- HikariCP
- MariaDB Connector/J
- Kotlin
- Android SDK 36
- Jetpack Compose

## 코드 구성

- 전투, 스킬, 장비 및 아이템
- 파티와 파티 퀘스트
- 생활 스킬과 월드 이동
- 상점, 캐시, 업적 및 운영 기능
- MariaDB 연동과 비동기 데이터 처리
- SMS 수신 감지, 로컬 큐와 Cashweb API 전송

## 캐시 충전 자동화

1. 플레이어 접속 시 고유 캐시닉을 생성합니다.
2. 게임 다이얼로그에서 캐시닉을 입금자명으로 안내합니다.
3. Android 앱이 은행 입금 문자를 감지해 Cashweb API로 전송합니다.
4. 서버가 중복 문자와 사용자 코드를 검증한 뒤 온라인 또는 오프라인 사용자에게 캐시를 지급합니다.
5. 입금자명 오입력 시 실패 기록을 자동 검색해 복구합니다.

Android 구현과 실행 설정은 [android-sms-forwarder/README.md](android-sms-forwarder/README.md)에서 확인할 수 있습니다.

## 참고

이 저장소는 코드 리뷰와 포트폴리오 열람을 위한 공개본입니다. 실제 운영 환경의 설정값은 의도적으로 제외했습니다.

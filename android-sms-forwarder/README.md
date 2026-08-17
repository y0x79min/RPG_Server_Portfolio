# Android SMS Forwarder

입금 문자를 감지해 Minecraft RPG 서버 플러그인의 Cashweb API로 전달하는 Android 앱의 공개용 소스입니다. 실제 운영 주소와 인증 토큰은 제거했습니다.

## 담당 역할

- Android 앱 기획과 전체 코드 구현
- SMS 수신 감지 및 문자 DB 재조회
- 대상 은행 문자와 입금 금액 형식 필터링
- 전송 대기열, 재시도와 중복 처리 기록
- 포그라운드 서비스 및 부팅 후 자동 재시작
- Cashweb HTTP API 연동과 상태 확인 UI

## 처리 흐름

1. 은행 입금 문자를 수신합니다.
2. SmsReceiver가 이벤트를 감지하고 3초 뒤 스캔을 예약합니다.
3. SmsScanner가 Android 문자 DB에서 마지막 처리 ID 이후의 문자를 조회합니다.
4. 문자 ID, 수신 시각과 원문을 로컬 큐에 저장합니다.
5. QueueSender가 Cashweb의 /sms API로 UTF-8 POST 요청을 보냅니다.
6. 성공한 항목은 처리 완료 기록으로 이동하고, 실패한 항목은 횟수와 원인을 남겨 재시도합니다.

수신 이벤트의 PDU만 바로 사용하는 대신 문자 DB를 다시 조회합니다. 서버의 중복 지급 방지 키로 사용할 수 있도록 Android 문자 DB ID와 실제 수신 시각을 본문에 함께 넣습니다.

## 주요 파일

- SmsReceiver.kt: SMS 수신 이벤트를 감지하고 지연 스캔을 예약합니다.
- SmsScanner.kt: 마지막 처리 ID 이후의 문자만 조회하고 대상 문자를 큐에 추가합니다.
- SmsStore.kt: 큐, 처리 완료 목록, 커서와 로그를 UTF-8 JSON으로 보존합니다.
- QueueSender.kt: 큐의 첫 항목을 Cashweb API로 전송하고 결과를 기록합니다.
- SmsForwardService.kt: 1분 주기 보완 스캔과 5초 주기 재전송을 수행합니다.
- BootReceiver.kt: 기기 재부팅 후 포그라운드 서비스를 다시 시작합니다.
- MainActivity.kt: 권한, 큐와 처리 로그를 확인하는 Compose 관리 화면입니다.

## 실행 설정

1. local.properties.example을 local.properties로 복사합니다.
2. CASHWEB_URL의 IP와 토큰을 실제 개발 환경 값으로 바꿉니다.
3. 같은 공유기를 사용한다면 서버 PC의 내부 IPv4 주소를 사용합니다. 127.0.0.1은 휴대폰 자신을 뜻하므로 사용할 수 없습니다.
4. 서버 PC 방화벽에서 Cashweb TCP 포트에 대한 내부망 접근을 허용합니다.
5. Android Studio에서 앱을 빌드하고 SMS 읽기, 수신과 알림 권한을 승인합니다.

설정 예시:

    CASHWEB_URL=http://192.168.0.10:3131/sms?token=CHANGE_ME

## 공개본 보안 처리

- 실제 서버 주소와 인증 토큰을 Git에서 제외되는 local.properties로 분리했습니다.
- APK, 빌드 산출물, 문자 기록 JSON과 실제 SMS 내용은 포함하지 않습니다.
- 현재 서버는 쿼리 토큰과 HTTP를 사용하므로 공개 인터넷에 그대로 노출하기 위한 설계가 아닙니다.
- 운영 수준으로 확장할 경우 HTTPS, Authorization 헤더, 요청 시각과 nonce를 포함한 HMAC 서명과 재전송 방지를 적용해야 합니다.

## 참고

이 앱은 개인 운영 환경에서 실제 자동 충전 흐름을 구성하기 위해 제작한 코드의 공개용 복사본입니다. 원본 Android 프로젝트는 수정하지 않았습니다.

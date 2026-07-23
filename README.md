# damso-calls-spring

NestJS로 작성된 [ops-api](https://github.com/Namanmoo-Damso/ops-api)의 통화(calls) 모듈을 Spring Boot로 포팅하는 프로젝트다.

## 1. 프로젝트 소개

원본 `ops-api`는 노인 돌봄 서비스의 백엔드로, `src/calls/`에 화상통화 초대·응답·종료 API와 관련 도메인 로직이 있다. 이 저장소는 그중 통화(calls) 모듈만 떼어내 Spring Boot로 다시 구현하면서, 두 프레임워크의 설계 방식이 같은 문제를 어떻게 다르게 푸는지 확인하는 것을 목표로 한다.

**포팅 범위**

- API 4개 (원본과 동일 계약 — answer/end는 body로 `callId`를 받는다)
  - `POST /v1/calls/invite` — 통화 초대 (30초 중복 게이트 + 푸시 분기)
  - `POST /v1/calls/answer` — 통화 응답
  - `POST /v1/calls/end` — 통화 종료 + 분석 비동기 트리거
  - `POST /v1/rtc/token` — 통화 참가 어드미션 게이트 (409/503) — 원본 rtc 토큰 발급에서 LiveKit·인증을 제외한 검사 로직만
- 엔티티 4개 — `Call`, `Room`, `Device`, `User` (+ 결산 산출물 `DailyCallReport`)
- 영속성 병행 구조 — 도메인 상태 변경은 JPA(엔티티 도메인 메서드), 조회는 MyBatis SQL 명시형(`CallHistoryMapper`)
- **일별 통화 결산 배치** (Spring Batch, `batch/`) — 전일 통화를 수신자별 집계, 같은 날짜 재실행 멱등. 트리거는 `@Scheduled` + **ShedLock 분산 락** — 원본 크론 스케줄러의 Redis `SET NX EX` 분산 락 대응 (아래 결산 배치 절 참고)
- 원본에는 있지만 이 포팅에서는 **포트-어댑터로 절단**한 것
  - 푸시 발송(APNs/VoIP) → 실제 발송 대신 로깅 구현으로 대체
  - AI 통화 분석(`AiService`) → 포팅 범위 밖, 로깅 구현으로 대체

전체 기능을 그대로 옮기는 것이 목적이 아니라, 통화 상태 관리라는 핵심 도메인 로직에 집중하기 위해 주변 인프라(푸시 게이트웨이, AI 분석 파이프라인)는 인터페이스만 유지하고 내부 구현을 단순화했다.

### 아키텍처

계층은 원본 NestJS(Controller → Service → Repository)와 1:1 대응하되, 상태 전이 규칙만 엔티티 도메인 메서드로 내렸고(3절), 외부 의존은 포트-어댑터로 절단했다.

```mermaid
flowchart LR
    CLIENT["클라이언트 (iOS / curl)"]

    subgraph API["API 계층"]
        CC["CallController<br/>POST /v1/calls/*"]
        RC["RtcTokenController<br/>POST /v1/rtc/token"]
        GEH["GlobalExceptionHandler<br/>409 · 404 · 400 · 503"]
    end

    subgraph SVC["서비스 계층"]
        CS["CallService<br/>30초 중복 게이트 · 푸시 분기"]
        RS["RtcTokenService<br/>어드미션 게이트 (1인 1통화 · 용량)"]
    end

    subgraph DOM["도메인 · 영속성"]
        CALL["Call 엔티티<br/>answer() / end() 전이 가드"]
        JPA["Spring Data JPA<br/>상태 변경 · 게이트 쿼리"]
        MB["MyBatis<br/>이력 · 결산 집계 (SQL 명시형)"]
    end

    subgraph PORT["포트-어댑터 (절단면)"]
        PS["PushSender<br/>→ LoggingPushSender (원본: APNs)"]
        CA["CallAnalyzer @Async<br/>→ LoggingCallAnalyzer (원본: LLM)"]
    end

    subgraph BATCH["결산 배치"]
        SCH["@Scheduled 01:00 UTC<br/>+ ShedLock 분산 락"]
        JOB["dailyCallReportJob<br/>삭제 Step → 집계 Step(청크)"]
    end

    DB[("PostgreSQL<br/>(테스트: H2)")]

    CLIENT --> CC & RC
    CC --> CS
    RC --> RS
    CS --> CALL & PS & CA
    CALL --> JPA
    CS & RS --> JPA
    JPA --> DB
    MB --> DB
    SCH --> JOB
    JOB --> MB
    JOB --> DB
```

### 패키지 구조

```
src/main/java/com/damso/calls
├── call/        Call(전이 도메인 메서드) · CallState · CallService · CallController
│                CallRepository(30초 게이트 쿼리) · CallHistoryMapper(MyBatis) · dto/
├── user/        User · UserRepository(identity upsert)
├── room/        Room(자연키) · RoomRepository(createIfMissing — 조회 선행)
├── device/      Device(토큰 invalidate + 감사 시각) · DeviceRepository
├── push/        PushSender 포트 · LoggingPushSender · PushRequest/PushResult
├── analysis/    CallAnalyzer 포트 · LoggingCallAnalyzer(@Async)
├── rtc/         RtcTokenService/Controller — 어드미션 게이트(409/503)
├── batch/       DailyCallReport(엔티티) · 결산 Job 구성 · 스케줄러(ShedLock) 
└── common/      예외 4종 · GlobalExceptionHandler · ClockConfig

src/main/resources
├── application.properties   DB · MyBatis · Batch · sql.init 설정
└── schema.sql               shedlock 테이블 (Hibernate 관리 밖)

scripts/side-by-side.sh      원본 ↔ 포팅 동작 동등성 대조 (6절)
db/seed.sql                  수동 확인용 시드 (멱등 재실행)
http/calls.http              IntelliJ HTTP Client 수동 호출 요청
```

테스트는 동일 패키지 구조를 따르며, 계층별로 검증 수단을 나눈다: 전이 매트릭스는 순수 단위, 게이트 쿼리는 `@DataJpaTest`(H2), 와이어 계약은 `@WebMvcTest`, 결산 잡은 `@SpringBatchTest`, dedup 수렴은 통합 테스트.

## 2. NestJS ↔ Spring 개념 대응표

| NestJS 개념 | Spring 개념 | 비고 |
|---|---|---|
| `@Module()` | `@Configuration` / `@ComponentScan` (또는 패키지 스캔 자체) | Nest는 모듈 단위로 provider·controller를 명시적으로 묶어야 하지만, Spring Boot는 `@SpringBootApplication`이 패키지를 스캔하므로 대응하는 명시적 선언이 보통 필요 없다. |
| Provider / DI (`providers: [...]`) | Bean 등록 + 생성자 주입 | Nest는 모듈의 `providers` 배열에 등록해야 주입 가능하고, Spring은 `@Component` 계열 애너테이션이 붙은 클래스가 자동으로 빈이 된다. |
| 데코레이터 (`@Injectable()`, `@Controller()`, `@Get()` 등) | 애너테이션 (`@Service`, `@RestController`, `@GetMapping` 등) | 문법은 비슷하지만 Nest 데코레이터는 TypeScript 데코레이터 스펙 위에서 메타데이터를 리플렉션으로 읽고, Spring 애너테이션은 컴파일 타임에 처리되거나 프록시/AOP로 적용된다. |
| Guard / Interceptor | Filter / `HandlerInterceptor` | 원본 `calls.controller.ts`는 실제로는 Guard를 쓰지 않고, 각 핸들러 안에서 `AuthService.getAuthContext()`를 직접 호출해 인증을 수동 체크한다(`calls.controller.ts:43-46` 등). Spring으로 옮긴다면 이 반복되는 체크를 `HandlerInterceptor`나 `Filter`로 빼내는 것이 더 Spring다운 방식이다. |
| Prisma (`PrismaService`, `prisma.call.update(...)`) | JPA / Hibernate (`Repository`, 엔티티 도메인 메서드) | Prisma는 스키마(`schema.prisma`)가 곧 타입이고 쿼리 빌더로 접근하는 반면, JPA는 `@Entity` 클래스 자체가 도메인 모델이며 상태 변경 로직을 엔티티 메서드 안에 둘 수 있다. 아래 3절 참고. |
| class-validator DTO 검증 | Bean Validation (`@NotBlank`, `@Valid` 등) | 다만 `calls` 모듈 자체는 원본에서 class-validator DTO를 쓰지 않는다. `calls.controller.ts`는 `body.callerIdentity?.trim()` 같은 수동 null/trim 체크 후 `HttpException`을 던진다(예: `calls.controller.ts:48-61`). class-validator DTO는 `admin/staff/dto.ts` 등 다른 모듈에서 쓰이는 패턴이다. 포팅에서는 이 수동 체크를 Bean Validation(`InviteCallRequest`의 `@NotBlank` + `@Valid`)으로 통일했고, 오류 메시지·400 응답 형식은 원본과 동일하게 맞췄다. |

**실제 코드 대응 예**

- 원본 `schema.prisma`의 `Call` 모델은 상태를 그냥 문자열로 둔다: `state String @default("ringing")` (`schema.prisma:175`). 포팅한 `Call.java`는 이를 `CallState` enum으로 좁히고 `@Enumerated(EnumType.STRING)`으로 매핑했다.
- 원본 `CallRepository`는 `@Injectable() export class CallRepository { constructor(private readonly prisma: PrismaService) {} }` 형태로 Prisma를 감싼다(`call.repository.ts:11-13`). 포팅에서는 `JpaRepository<Call, UUID>` 상속 인터페이스가 이를 대체한다 — 30초 게이트는 파생 쿼리 메서드로, 상태 변경은 엔티티 도메인 메서드 + dirty checking으로. 원본 `findRinging`의 `createdAt: { gt: cutoff }`(strict `>`)는 파생 쿼리의 `CreatedAtAfter`로 동일하게 재현했고 경계(정확히 30초)는 테스트로 고정했다.

## 3. 상태 머신

`Call`은 `RINGING → ANSWERED → ENDED` 순서로만 전이할 수 있고, `RINGING`에서 바로 `ENDED`로 가는 것(부재중 종료)만 예외적으로 허용된다.

```mermaid
stateDiagram-v2
    [*] --> RINGING: ring()
    RINGING --> ANSWERED: answer()
    RINGING --> ENDED: end() (부재중)
    ANSWERED --> ENDED: end()
    ANSWERED --> [*]
    ENDED --> [*]
```

정의되지 않은 전이(예: `ENDED` 상태에서 `answer()` 호출, `ANSWERED` 상태에서 `answer()` 재호출)를 시도하면 `InvalidCallStateException`이 발생하고, `GlobalExceptionHandler`가 `HTTP 409 Conflict`로 매핑한다. 전이 매트릭스는 3상태 × 2액션 = 6건 전건이 테스트로 고정돼 있다.

**원본 대비 개선**: 원본의 `CallRepository.updateState(callId, state)`는 현재 상태를 확인하지 않고 `state`를 `'answered'` 또는 `'ended'`로 무조건 덮어쓴다(`call.repository.ts:53-67`). 즉 이미 종료된 통화에 다시 `answer`를 호출해도 DB 갱신 자체는 성공한다. 포팅에서는 이 전이 규칙을 `Call` 엔티티의 `answer()`/`end()` 도메인 메서드 안으로 옮겨 명시적인 가드로 만들었다.

### 중복 게이트 시퀀스

동일 (수신자, 룸)에 대해 30초 안에 다시 초대가 오면 새 통화를 만들지 않고 기존 `RINGING` 통화를 재사용하며 푸시만 재전송한다 (원본 `findRingingCall(calleeIdentity, roomName, 30)`과 동일한 락 없는 시간창 방식). 게이트 키가 수신자 기준이라 발신자가 달라도 같은 콜로 수렴하고, 수신 중인 사용자의 발신은 차단되지 않는다.

```mermaid
sequenceDiagram
    participant A as 발신 A
    participant B as 발신 B (30초 내 재발신)
    participant S as CallService
    participant DB as calls

    A->>S: POST /v1/calls/invite (callee, room)
    S->>DB: RINGING & createdAt > now-30s 조회 → 없음
    S->>DB: 콜 생성 (RINGING)
    S-->>A: callId=X, deduped=false (+ 푸시 발송)
    B->>S: POST /v1/calls/invite (같은 callee, room)
    S->>DB: RINGING & createdAt > now-30s 조회 → X 발견
    S-->>B: callId=X, deduped=true (+ 푸시 재전송, 멱등)
```

**왜 락이 아니라 시간창인가**: 벨은 30초가 지나면 중복 판정 창에서 자연히 빠지므로 별도 상태(NO_ANSWER)나 정리 작업 없이 시간 조건 하나로 좀비 벨을 처리한다. 재발신이 같은 `callId`로 수렴하므로 푸시 유실 복구(다시 걸기)까지 겸한다. 분산 락의 비용 없이 짧은 창 + 멱등 재전송으로 충분하다는 설계이며, 완전 동시 요청의 한계는 아래 "알려진 동시성 한계" 참고.

### 어드미션 게이트 (통화 참가 시점)

`POST /v1/rtc/token`은 참가 직전 두 가지를 검사한다 — 원본 rtc 토큰 발급의 검사 로직만 최소 포팅했다.

- **1인 1통화**: `answered` 상태만 "통화 중"으로 간주한다. 벨이 울리는 중인 것은 아직 통화가 아니므로, 서버가 걸어 둔 벨이 사용자의 수락·발신을 막지 않는다 → 위반 시 `409 CALL_ALREADY_ACTIVE`
- **서버 용량**: 반대로 용량 계산에는 `ringing`도 슬롯 하나를 점유한 것으로 센다. 벨이 울리는 순간 이미 자원을 쓰고 있기 때문 → 초과 시 `503 SERVER_AT_CAPACITY` (`damso.calls.max-concurrent-calls`, 기본 50)

### 알려진 동시성 한계

락 없는 설계가 의도적으로 감수하는 레이스이며, 원본과의 차이도 함께 적는다.

| 지점 | 완전 동시 요청 시 | 원본과 비교 |
|---|---|---|
| 30초 중복 게이트 | 조회-후-생성 사이 레이스로 이론상 콜 2건 | 원본 동일 (원자성 없음). 실전의 겹침은 ms~s 간격이라 시간창이 흡수한다 |
| 어드미션 게이트 (409/503) | 조회-후-판정 레이스로 순간적으로 용량 초과 허용 가능 | 원본 동일 |
| room 생성 · user upsert | PK/unique 충돌로 한쪽 요청이 실패(500) — 조용히 어긋나는 게 아니라 소리 나게 실패하고, 재시도 시 수렴한다 | 원본은 Prisma 원자 upsert(`INSERT ... ON CONFLICT`)라 안전. native upsert 포팅은 개선 후보 |

### 일별 결산 배치와 분산 락

매일 01:00(UTC) 스케줄러가 전일 통화를 수신자별로 집계해 `daily_call_reports`에 기록한다.

```
dailyCallReportJob = deleteReportStep (해당 날짜 기존 리포트 삭제, tasklet)
                   → aggregateReportStep (MyBatis GROUP BY 집계 → DailyCallReport 저장, chunk)
```

- **집계 규칙**: `ENDED` 콜만 대상 (UTC 날짜 경계, 생성 시각 기준 `[00:00, 다음날 00:00)`). completed = `answered_at` 있음, missed = 없음 — 부재중은 통화 시간 합산에서 제외한다(0초 통화로 세지 않음). 진행 중(`RINGING`/`ANSWERED`) 콜은 결산에서 제외.
- **멱등 재실행**: JobParameters는 `reportDate` + 실행시각(`runAt`) 둘 다 식별 파라미터 — 매 실행이 새 JobInstance가 되고(완료된 인스턴스 재기동은 Spring Batch가 런치 시점에 거부), 같은 날짜의 멱등은 삭제-후-삽입 Step이 보장한다. `(report_date, callee_identity)` 유니크 제약이 이중 안전망.
- **복구 창**: 삭제 Step과 집계 Step은 별도 트랜잭션이라 그 사이에 크래시가 나면 해당 날짜 리포트가 잠시 빈다 — 실패는 잡 메타데이터에 FAILED로 소리 나게 남고, 같은 날짜 재실행이 복구한다. 01:00 기동 자체가 실패한 경우도 스케줄러 스레드의 ERROR 로그로 드러난다 — 운영에선 이 로그와 잡 메타데이터가 "그날 결산 부재"의 관측 지점이다.
- **분산 락 대응** — 원본 크론 스케줄러의 Redis 락(직접 구현)을 ShedLock(JDBC)으로 옮겼다:

| 원본 (Redis `SET key pid NX EX ttl`) | 포팅 (ShedLock + `shedlock` 테이블) |
|---|---|
| `NX` — 키 없을 때만 set | 락 테이블 insert-if-absent |
| `EX ttl` — 만료로 죽은 락 해소 | `lockAtMostFor = "30m"` |
| 시간 버킷 락 키 (`scheduler:reminder:{hour}`) | 락 이름 + `lockAtLeastFor`(시계 오차 이중 실행 방지) |
| **fail-open** — Redis 장애 시 락 없이 진행 | **fail-closed** — 락 저장소 장애 시 실행 안 됨 (의도적 개선: 결산은 중복 실행보다 미실행이 안전) |

## 4. 포팅하며 개선한 점

1. **전이 규칙의 도메인 메서드화** — 위 3절에서 설명한 대로, 원본은 리포지토리 레이어에서 상태를 무조건 덮어쓰는 방식이라 잘못된 전이를 막을 지점이 없었다. 포팅에서는 `Call.answer()`/`Call.end()`가 현재 상태를 검사하고 위반 시 `InvalidCallStateException`을 던지도록 만들어, 상태 불변식이 엔티티 밖으로 새지 않게 했다.
2. **무효 푸시 토큰의 감사 기록** — 원본 `invalidateToken`은 토큰 컬럼을 null로 만들 뿐이라 "언제 무효화됐는지"가 남지 않는다. 포팅은 `Device.invalidateApnsToken()`/`invalidateVoipToken()` 도메인 메서드가 토큰 제거와 함께 `invalidatedAt`을 기록한다.
3. **실패를 조용히 삼키지 않는 예외 계약** — 필수값은 생성자에서 즉시 검증(fail-fast)해 JPA flush 시점까지 실패가 지연되지 않게 했고, `PushSender`는 "예외를 던지지 않고 실패를 `PushResult`로 보고"하는 계약으로 명문화해 푸시 장애가 통화 생성 트랜잭션을 롤백시키지 않게 했다(계약 위반조차 error 로그로 드러내는 최후 방어 포함). 잘못된 `callId`는 원본처럼 500이 아니라 전용 예외로 좁혀 400으로 응답하되, 광역 예외 핸들러는 두지 않아 서버 버그가 클라이언트 오류로 은폐되지 않게 했다.

## 5. AI 코딩 도구 활용 학습 기록 (작성 예정)

이 포팅 과정에서 AI 코딩 도구로 무엇을 생성했고, 그중 무엇을 직접 읽고 검증했는지 기록하는 섹션. 작성 예정.

## 6. 실행 방법

```bash
# 1. PostgreSQL 컨테이너 기동
docker compose up -d

# 2. 애플리케이션 실행
./gradlew bootRun

# 3. 테스트 실행
./gradlew test
```

시드 데이터는 `db/seed.sql`에 있다. 애플리케이션을 한 번 기동해 Hibernate가 테이블을 만든 뒤 아래 명령으로 적용한다.

```bash
docker compose exec -T db psql -U damso -d damso_calls < db/seed.sql
```

**API 호출 예시** (원본과 동일 계약 — answer/end는 path 파라미터가 아니라 body로 `callId`를 받는다)

```bash
# 통화 초대
curl -X POST http://localhost:8080/v1/calls/invite \
  -H "Content-Type: application/json" \
  -d '{
    "callerIdentity": "+821087650001",
    "callerName": "김보호",
    "calleeIdentity": "+821012340001",
    "roomName": "room-demo"
  }'

# 통화 응답
curl -X POST http://localhost:8080/v1/calls/answer \
  -H "Content-Type: application/json" \
  -d '{"callId": "<invite 응답의 callId>"}'

# 통화 종료
curl -X POST http://localhost:8080/v1/calls/end \
  -H "Content-Type: application/json" \
  -d '{"callId": "<invite 응답의 callId>"}'

# 통화 참가 토큰 (어드미션 게이트 — 통화 중이면 409, 용량 초과면 503)
curl -X POST http://localhost:8080/v1/rtc/token \
  -H "Content-Type: application/json" \
  -d '{"identity": "+821012340001", "roomName": "room-demo"}'
```

응답 형식은 원본을 그대로 따른다: invite는 camelCase(`callId`, `deduped`, `push` 통계), answer/end는 snake_case(`room_name`, `answered_at` 등) — 원본 자체가 두 표기를 혼용하며, 동작 동등성 대조를 위해 혼용까지 재현했다. POST 성공 상태코드도 원본(NestJS `@Post` 기본값)대로 **201**이다 — 교차 대조에서 실측으로 발견해 맞춘 부분.

**동작 동등성 대조 (side-by-side)**

원본과 포팅에 동일한 curl 시퀀스를 쏘고 정규화된 응답을 diff하는 스크립트가 있다. 의도적 개선(예: answer 재호출 409)은 EXPECTED-DIFF로 분류해 비의도 이탈만 실패로 잡는다.

```bash
# 원본 ops-api를 별도 포트로 기동한 뒤 (원본 API의 기본 포트는 8080이라 포팅과 충돌 — PORT 환경변수로 변경)
ORIGINAL_BASE_URL=http://localhost:3001 ./scripts/side-by-side.sh
```

**대조 결과** (2026-07-23 실측 — 원본 커밋 `548bd42` 로컬 기동, 전 단계 PASS 또는 문서화된 EXPECTED-DIFF)

| 단계 | 판정 | 비고 |
|---|---|---|
| invite (신규) | PASS | callId 발급·deduped=false·응답 바디 일치 |
| invite 재발신 (30초 창) | PASS | 양쪽 모두 같은 callId로 수렴, deduped=true |
| answer | PASS | snake_case 응답·answered_at 일치 |
| answer 재호출 | EXPECTED-DIFF | 포트 409(전이 가드) / 원본 201(무가드) — 4절 개선 ① |
| rtc/token (통화 중) | PASS | 양쪽 409 `CALL_ALREADY_ACTIVE` |
| end | PASS | ended_at 일치 |
| rtc/token (종료 후) | EXPECTED-DIFF | 양쪽 발급 성공 — 원본만 LiveKit 필드 포함 (1절 절단면) |

대조 과정에서 실측으로 발견해 반영한 계약 사실: ① POST 성공은 201(Nest `@Post` 기본값) ② 원본의 어드미션 게이트는 요청에 디바이스 토큰이 있는 iOS 경로에만 적용 ③ 원본의 `isScheduledCall`은 별도 필드가 아니라 roomName 접두사(`room-`/`call-`)로 파생 — 포팅은 명시 필드로 받으므로, 접두사 없는 room에 `isScheduledCall=true`를 보내는 클라이언트는 두 시스템에서 다르게 동작한다 (알려진 계약 편차).

## 7. 확장 로드맵

- GitHub Actions CI (build + test)
- room 생성·user upsert의 원자 upsert 포팅 (`INSERT ... ON CONFLICT` + H2 PostgreSQL 모드) — "알려진 동시성 한계" 3행 해소
- 통화 분석 트리거의 `AFTER_COMMIT` 전환 (`@TransactionalEventListener`) — 실물 분석기 도입 전제
- care-alerts 모듈 포팅

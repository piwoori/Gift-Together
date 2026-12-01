# 시스템 아키텍처

## 경계와 요청 경로

```mermaid
flowchart LR
    Browser["Browser"] -->|상대 API 경로| Rewrite["Next.js API rewrite"]
    Browser -->|화면 요청| SSR["Next.js 펀딩 상세 SSR"]
    Rewrite --> Spring["Spring Boot"]
    SSR -->|BACKEND_BASE_URL| Spring
    Spring --> PostgreSQL["PostgreSQL"]
    Scheduler["Funding Expiration Scheduler"] --> Service["FundingService"]
    Service --> Wallet["WalletService"]
    Service --> PostgreSQL
    Wallet --> PostgreSQL
```

[Next.js 설정](../frontend/next.config.ts)은 빌드된 rewrite 목적지를 운영 시작 시 검증합니다. [펀딩 상세 SSR](../frontend/app/fundings/[fundingId]/page.tsx)은 같은 설정을 서버에서 직접 읽습니다. 브라우저는 origin 설정 대신 상대 경로를 받습니다. 신뢰된 운영 인그레스와 직접 접근 차단은 [배포 전제](operations.md#운영-프록시-신뢰-경계)입니다.

## 계층과 인증 처리

| 계층 | 책임과 근거 |
| --- | --- |
| Security Filter | Bearer JWT 검증, 인증 주체 설정, 공개·보호 경로 판정. [필터](../src/main/java/com/gifttogether/auth/jwt/JwtAuthenticationFilter.java) · [보안 구성](../src/main/java/com/gifttogether/config/SecurityConfig.java) |
| MVC Interceptor | 가입·로그인 POST의 출처 확인과 본문 이전 제한. [AuthLimitConfiguration](../src/main/java/com/gifttogether/auth/limit/AuthLimitConfiguration.java) |
| Controller·DTO | 인증 주체·경로·본문 처리와 응답 계약. [AuthController](../src/main/java/com/gifttogether/auth/controller/AuthController.java) · [SignupRequest](../src/main/java/com/gifttogether/auth/dto/SignupRequest.java) |
| Service | 유스케이스, 권한 확인, 트랜잭션·잠금 순서 조율. [ContributionService](../src/main/java/com/gifttogether/contribution/service/ContributionService.java) |
| Domain·Repository | 금액·상태 전이, 잠금 조회와 영속화. [Funding](../src/main/java/com/gifttogether/funding/domain/Funding.java) · [FundingRepository](../src/main/java/com/gifttogether/funding/repository/FundingRepository.java) |
| Exception Handler | 도메인 오류 상태·코드 매핑. [GlobalExceptionHandler](../src/main/java/com/gifttogether/common/exception/GlobalExceptionHandler.java) |

인증 POST는 JWT 필터와 공개 경로 판정 뒤, 출처 제한을 거쳐 본문을 해석·검증합니다. 가입 서비스는 이메일 정규화와 길이·비밀번호 바이트 검증 후 별도 쓰기 트랜잭션에서 중복 확인, BCrypt, INSERT를 수행합니다. 로그인은 정규화한 이메일과 출처 조합 제한을 DB 조회·BCrypt 전에 적용하고 성공 시 JWT를 반환합니다. [AuthService](../src/main/java/com/gifttogether/auth/service/AuthService.java) · [RegistrationWriter](../src/main/java/com/gifttogether/auth/service/RegistrationWriter.java)

## 참여 요청 시퀀스

```mermaid
sequenceDiagram
    participant UI as Browser UI
    participant API as Contribution Controller
    participant S as ContributionService
    participant DB as PostgreSQL
    UI->>UI: 원래 키와 본문 저장, 진행 중 중복 실행 차단
    UI->>API: POST, Idempotency-Key
    API->>S: 참여 처리
    S->>DB: 트랜잭션 시작, Funding 행 잠금
    S->>DB: 사용자와 기존 범위 키 확인
    alt 동일 키와 동일 요청
        S-->>API: 커밋 후 최초 응답 재생
    else 동일 키와 다른 요청
        S-->>API: 트랜잭션 종료 후 409 충돌
    else 신규 요청
        S->>S: 상태, KST 마감, 금액 검증
        S->>S: 성공 경로에서만 모금액과 목표 달성 상태 변경
        S->>DB: 참여·모의 결제 상태와 키가 있는 경우 응답 스냅샷 저장
        S->>DB: 트랜잭션 커밋
        S-->>API: 참여 결과
    end
    API-->>UI: 201 결과 또는 오류
```

실패 모의 결제는 성공 경로의 금액 변경 없이 참여·결제를 실패 상태로 기록합니다. 동일 키 재생은 현재 마감·잔액의 신규 요청 검증보다 앞서므로 최초 스냅샷을 반환할 수 있습니다. 키 없는 POST는 저장·재생 분기를 생략합니다. [참여 서비스](../src/main/java/com/gifttogether/contribution/service/ContributionService.java) · [참여 시도 모듈](../frontend/lib/contribution-attempt.ts)

## 참여 결과 복구

전송 전에 사용자·펀딩 단위로 키와 요청 본문을 `sessionStorage`에 저장합니다. 응답이 미확정이면 같은 키로 POST를 재시도하거나 본인 범위 GET으로 저장된 결과를 조회합니다. 조회한 원래 요청을 로컬 값과 비교하고 확정된 결과만 반영합니다. 결과 없음, 불확실한 응답이나 다른 세션의 지연 응답은 복구 기록을 임의로 삭제할 근거가 되지 않습니다. 복구 범위는 해당 탭의 저장소 수명에 의존합니다. 인증 레코드와 세션 ID는 별도 `localStorage`에 있습니다. [참여 화면](../frontend/app/fundings/%5BfundingId%5D/contribute/page.tsx) · [세션 저장](../frontend/lib/auth.ts)

## 만료 처리 시퀀스

```mermaid
sequenceDiagram
    participant Job as FundingExpirationScheduler
    participant S as FundingService proxy
    participant W as WalletService
    participant DB as PostgreSQL
    Job->>DB: 회차 KST 기준으로 만료 OPEN 후보 조회
    loop 후보별 독립 호출
        Job->>S: expireFunding
        S->>DB: REQUIRED 트랜잭션, Funding 행 잠금
        S->>S: 상태 재확인, 유효한 후보를 EXPIRED로 변경
        opt 신규 만료이며 모금액이 양수
            S->>W: MANDATORY로 기존 트랜잭션에 참여
            W->>DB: 수신자 User 잠금, Wallet 재조회 또는 생성
            W->>DB: 잔액 및 적립 거래 변경
        end
        S->>DB: 상태와 쓰기 커밋
        alt 프록시 정상 반환
            S-->>Job: 만료 또는 이미 EXPIRED 생략
        else 서비스 또는 커밋 예외
            S-->>Job: RuntimeException, 커밋 확인 불가
            Job->>Job: 기록 후 뒤 후보 계속
        end
    end
    Note over Job,DB: 다음 정기 회차에서 현재 DB 상태를 재조회
```

별도 Wallet 행 잠금 선언 없이 수신자 User 잠금으로 잔액 접근을 직렬화합니다. 트랜잭션은 후보별이며 만료·적립·거래 기록이 함께 커밋됩니다. 0원은 상태만 변경합니다. [스케줄러](../src/main/java/com/gifttogether/funding/scheduler/FundingExpirationScheduler.java) · [만료 서비스](../src/main/java/com/gifttogether/funding/service/FundingService.java) · [지갑 서비스](../src/main/java/com/gifttogether/wallet/service/WalletService.java)

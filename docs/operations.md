# 실행·보안·운영 가이드

## 실행 환경과 격리 DB

Java 17 toolchain, [Gradle Wrapper 9.7.1](../gradle/wrapper/gradle-wrapper.properties)를 실행할 JVM, Node.js와 npm, PostgreSQL을 준비합니다. Next의 Node 엔진 하한은 20.9.0입니다. `.ts`를 직접 읽는 Node 테스트에는 타입 제거를 지원하는 런타임이 필요하며 이전 검증에서는 Node 24를 사용했습니다. npm 최소 버전은 별도로 지정되지 않습니다. Docker Desktop 또는 호환 런타임은 [PostgreSQL 통합 테스트](testing.md)에 필요합니다.

신규 격리 PostgreSQL에 예시 이름 `gift_together_demo`과 전용 역할 `gift_demo_role`을 준비하고, 실제 개발용 비밀번호는 로컬에서 별도 설정합니다. 기존 DB를 실행 대상으로 사용하기 전에 승인과 영향 범위 확인이 필요합니다. 기동 시 Flyway는 대기 중인 마이그레이션을 적용할 수 있고, 만료 스케줄러는 펀딩·지갑 데이터를 변경할 수 있습니다. JDBC와 별도 Flyway를 설정하는 경우 두 연결이 같은 승인 대상임을 확인합니다.

기본값은 `ddl-auto=validate`, `spring.sql.init.mode=never`, `spring.flyway.enabled=true`, `baseline-on-migrate=false`, `clean-disabled=true`입니다. `data.sql`은 자동 실행되지 않습니다. [기본 설정](../src/main/resources/application.properties) · [DB 보호 지침](../AGENTS.md#postgresql-데이터-보존)

## 환경변수

Spring Boot는 루트 `.env`를 자동으로 읽지 않습니다. [백엔드 예제](../.env.example)의 이름을 실행 셸이나 배포 환경에서 주입합니다.

| 변수 | 필수 여부·기본값·용도 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | 로컬 `dev`, 운영 `prod`. 미지정 가능. 두 프로필을 함께 활성화하면 기동 거절 |
| `SPRING_DATASOURCE_URL` | PostgreSQL JDBC URL을 명시합니다. 기본 주소 없음, URL에 자격 증명을 포함하지 않음 |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | 승인된 DB의 전용 자격 증명. `prod`에서는 필수이며 PostgreSQL 빈 비밀번호 허용은 명시적인 `dev`에 한정 |
| `JWT_SECRET` | Base64 형식, 디코딩 후 최소 32바이트. 기본값 없음 |
| `JWT_ACCESS_TOKEN_EXPIRATION_MS` | 토큰 만료 기간을 밀리초로 설정. 기본 3,600,000 |
| `SPRING_FLYWAY_URL`, `SPRING_FLYWAY_USER`, `SPRING_FLYWAY_PASSWORD` | 별도 Flyway 연결을 사용할 때 지정합니다. URL에 자격 증명을 포함하지 않고 JDBC 대상과 일치시킵니다. 일반 격리 실행에서는 별도 값을 상속하지 않습니다. |
| `AUTH_SOURCE_MODE` | `direct` 또는 `proxy`. `dev`에서 direct, 기본 미지정 상태에서는 인증 POST 출처 검증이 실패 |
| `AUTH_SOURCE_TRUSTED_PEERS` | proxy에서 필수. 쉼표로 구분한 신뢰 peer IP 리터럴 |
| `AUTH_RATE_LIMIT_LOGIN_SOURCE` | 출처당 1분 기본 30회 |
| `AUTH_RATE_LIMIT_LOGIN_ACCOUNT` | 출처·계정당 5분 기본 5회 |
| `AUTH_RATE_LIMIT_SIGNUP_SOURCE` | 출처당 10분 기본 10회 |
| `BACKEND_BASE_URL` | Next.js 서버 전용. 개발 미지정 시 루프백 8080, 프로덕션 필수 |

[기동 보호 코드](../src/main/java/com/gifttogether/config/ProductionConfigurationGuard.java) · [제한 설정](../src/main/java/com/gifttogether/auth/limit/AuthRateLimiter.java)

## 프로필과 실행 예시

`dev`는 백엔드를 루프백에 바인딩하고 Swagger·OpenAPI를 허용합니다. `prod`는 DB URL·사용자명·비밀번호·JWT 설정을 검증합니다. 기본·운영 프로필의 API 문서 경로는 제한됩니다. 기본과 운영은 SQL 출력과 상세 오류 노출을 끕니다. [dev 설정](../src/main/resources/application-dev.properties) · [prod 설정](../src/main/resources/application-prod.properties)

다음 값은 가상입니다. DB가 신규 격리 대상임을 확인하고 별도 Flyway 환경을 상속하지 않은 셸에서 실행합니다.

```sh
export SPRING_PROFILES_ACTIVE=dev
export SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:15432/gift_together_demo
export SPRING_DATASOURCE_USERNAME=gift_demo_role
export SPRING_DATASOURCE_PASSWORD=example-development-only
export JWT_SECRET="$(openssl rand -base64 32)"
./gradlew bootRun
```

백엔드 포트 기본 예시는 8080입니다. 프런트엔드는 `npm ci` 이후 루프백에서 개발 서버를 시작합니다. 프로덕션 Webpack 빌드와 시작은 동일한 `BACKEND_BASE_URL`을 사용합니다. HTTP(S) origin만 허용하고 선택적 끝 슬래시는 정규화합니다. 자격 증명, 경로, 쿼리와 프래그먼트는 허용하지 않습니다. 브라우저 공개 환경에 백엔드 origin·인증정보를 설정하지 않습니다. [프런트엔드 명령](../frontend/README.md#개발과-프로덕션-실행) · [origin 검증](../frontend/lib/backend-config.ts)

## 인증 보안과 요청 예산

JWT 서명·만료·양의 사용자 ID를 검사하며 비밀번호에는 BCrypt를 사용합니다. 로그인별 세션 ID로 과거 응답을 격리하고 복귀 경로는 동일 출처 내부 경로만 허용합니다. 출처 제한은 본문 파싱 전, 로그인 조합 제한은 이메일 정규화 후 DB 조회·BCrypt 전에 적용합니다. 성공도 예산에 포함합니다.

Sliding Window 허용량은 각각 1–100 정수입니다. 로그인 출처 2,500, 로그인 조합 5,000, 가입 출처 2,500으로 총 키 10,000개를 제한합니다. 기본 시각 기록 상한은 125,000개, 구성 가능한 최대는 100만 개입니다. 실제 JVM 메모리 크기는 측정하지 않았습니다. 마지막 승인 이후 15분 비활성 키는 논리 만료되고 30초 fixedDelay로 물리 정리합니다. 포화 영역은 활성 키를 보존하고 신규 키를 제한하며, 포화 안내의 60초는 등록 보장 시간이 아닙니다.

## 운영 프록시 신뢰 경계

직접 모드는 연결 상대 주소를 사용하고 전달 헤더를 집계에 쓰지 않습니다. 프록시 모드는 먼저 peer가 명시적 신뢰 목록에 있는지 확인한 뒤 `X-Gift-Together-Client-IP`의 단일 IP 리터럴을 검증합니다. 값 누락·중복·목록·잘못된 주소는 거절합니다. `server.forward-headers-strategy=none`을 유지하고 앞단 컨테이너가 전달 헤더로 peer를 바꾸지 않도록 구성합니다.

신뢰된 외부 진입점에서 외부 `Forwarded`, `X-Forwarded-For`, `X-Real-IP`, `X-Gift-Together-Client-IP`를 제거하고 확인한 주소로 전용 헤더 하나를 다시 작성해야 합니다. 인그레스를 우회하는 Next.js·백엔드 직접 접근을 제한합니다. 이전 루프백 검증에서 rewrite가 외부 제공 헤더를 전달했으므로 rewrite만으로 출처를 신뢰할 수 없습니다. 실제 운영 인그레스는 미검증입니다. [출처 검증 코드](../src/main/java/com/gifttogether/auth/limit/AuthRequestSource.java)

## 만료 스케줄러 로그

스케줄러는 이전 회차가 끝난 뒤 60초를 기다립니다. 후보 순회를 마친 회차에는 `selected = committed + skipped + failed`와 `durationMs`가 남습니다. `committed`는 프록시 정상 반환으로 확인한 신규 만료, `skipped`는 이미 `EXPIRED`인 후보입니다. `failed`는 예외로 끝난 호출 수입니다.

| outcome | 의미 |
| --- | --- |
| `empty` | 조회 성공, 처리 대상 없음 |
| `completed` | 후보 순회에서 개별 예외 없음 |
| `partial_failure` | 일부 호출 실패, 후속 후보 처리 계속 |
| `all_failed` | 모든 후보 호출 실패 |
| `query_failed` | 후보 조회 실패. 후보 수를 0으로 단정할 수 없음 |

개별 경고의 `commitConfirmed=false`는 성공 커밋을 확인하지 못했다는 뜻입니다. 롤백이나 커밋 자체의 실패를 확정하지 않습니다. 다음 회차에 DB 상태를 다시 읽습니다. 예시 로그 필드에는 내부 예외 메시지나 사용자 정보가 없습니다. [만료 스케줄러](../src/main/java/com/gifttogether/funding/scheduler/FundingExpirationScheduler.java)

## 운영 및 보안 한계

- JWT의 `localStorage` 보관은 동일 출처 스크립트 실행 위험의 영향을 받습니다. Web Locks가 없으면 탭 간 인증 쓰기 원자성이 보장되지 않습니다.
- 참여 복구는 탭의 `sessionStorage` 수명에 의존합니다. 장기·교차 탭 복구 저장소는 제공하지 않습니다.
- 요청 예산은 단일 인스턴스 인메모리이고 재시작하면 초기화됩니다. 배포 환경의 네트워크·다중 인스턴스 운영은 미검증입니다.
- 가입 409로 계정 존재를 구분할 수 있고 미등록 로그인은 BCrypt를 건너뜁니다. 실환경에서 시간 차이를 관측하는 검증은 하지 않았습니다.
- 위시리스트 중복 검사는 DB 복합 UNIQUE를 사용하지 않아 동시 등록 경합이 남습니다. 만료 후보는 전체 조회·직렬 처리하며, 대량 조회·잠금·N+1 영향과 운영 처리량은 측정하지 않았습니다.
- 실제 커밋 응답 유실, 운영 부하, 실제 PG·출금·구매·배송은 검증 또는 구현 범위 밖입니다.

후속 검토 후보는 분산 요청 제한, 영속 복구, 배치·페이지네이션과 인덱스, 관측성·장애 검증, 브라우저 자동화와 CI 증거 보존, 실제 PG 연동입니다. 일정과 우선순위는 미정입니다.

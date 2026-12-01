# 테스트 및 검증

## 전략과 자산

단위 테스트는 금액·시간·상태·실패 분기를 확인합니다. H2는 격리된 Spring 및 MockMvc 경로를 검증합니다. PostgreSQL Testcontainers는 실제 잠금 대기, UNIQUE, 실패 트랜잭션과 SQL·커밋 오류를 검증합니다. Node는 프런트엔드 상태와 요청 계약을 확인합니다. Chrome 검증은 이전 실행 보고로 별도 표시합니다.

백엔드 클래스 25개와 테스트 구성 1개, 프런트엔드 파일 5개입니다. PostgreSQL 클래스 4개는 백엔드에 포함됩니다. 표는 테스트 소스의 단언을 요약합니다.

| 파일 | 유형·환경 | 검증 대상과 단언 |
| --- | --- | --- |
| [GiftTogetherApplicationTests](../src/test/java/com/gifttogether/GiftTogetherApplicationTests.java) | H2 | 격리 연결과 컨텍스트 기동 |
| [JwtTokenProviderTest](../src/test/java/com/gifttogether/auth/jwt/JwtTokenProviderTest.java) | 단위·보안 | 만료 직전·정각, 서명·주체 오류와 필터 컨텍스트 초기화 |
| [AuthLimitApiTest](../src/test/java/com/gifttogether/auth/limit/AuthLimitApiTest.java) | H2·MockMvc | 본문 파싱 전 제한, 잘못된 출처, 로그인 성공 이후 예산 유지 |
| [AuthRateLimiterTest](../src/test/java/com/gifttogether/auth/limit/AuthRateLimiterTest.java) | 단위 | 시간 창·포화·동시 요청 허용 수와 Retry-After |
| [AuthRequestSourceTest](../src/test/java/com/gifttogether/auth/limit/AuthRequestSourceTest.java) | 단위 | 신뢰 peer, 헤더 형식·중복과 직접 연결 주소 |
| [RegistrationPostgresTest](../src/test/java/com/gifttogether/auth/service/RegistrationPostgresTest.java) | PostgreSQL·MockMvc | 두 번의 사전 검사를 통과한 동시 가입에서 201·409 각 1건과 사용자 행 1건, Unicode 저장 |
| [RegistrationValidationTest](../src/test/java/com/gifttogether/auth/service/RegistrationValidationTest.java) | 단위 | 정확한 이메일 제약 분류, 정규화·문자 경계와 기존 로그인 |
| [ExceptionHandlingTest](../src/test/java/com/gifttogether/common/ExceptionHandlingTest.java) | H2·MockMvc | 미존재·입력·권한·취소 상태의 404·400·403·409 |
| [DeploymentProfilePostgresTest](../src/test/java/com/gifttogether/config/DeploymentProfilePostgresTest.java) | PostgreSQL·HTTP | Swagger 프로필 제어, JWT 인증, 키 재생·복구와 결제 한 건 |
| [ProductionConfigurationGuardTest](../src/test/java/com/gifttogether/config/ProductionConfigurationGuardTest.java) | 단위 | 필수 값 누락·빈 값·혼합 프로필·URL 자격 증명, 민감 원문 미노출 |
| [ContributionCancelApiTest](../src/test/java/com/gifttogether/contribution/ContributionCancelApiTest.java) | H2·MockMvc | 다른 펀딩의 참여 취소 거절 |
| [ContributionConcurrencyTest](../src/test/java/com/gifttogether/contribution/ContributionConcurrencyTest.java) | PostgreSQL·서비스 | 동시 참여 100건에서 성공 10건, 목표액·COMPLETED |
| [ContributionMyApiTest](../src/test/java/com/gifttogether/contribution/ContributionMyApiTest.java) | H2·MockMvc | 비인증 401, 본인 참여만 조회 |
| [ContributionPaymentFailureTest](../src/test/java/com/gifttogether/contribution/ContributionPaymentFailureTest.java) | H2·서비스 | 실패 모의 결제의 상태·모금액 미반영 |
| [ContributionQueryTest](../src/test/java/com/gifttogether/contribution/ContributionQueryTest.java) | H2·서비스 | 익명 공개 시 닉네임 미노출과 본인 조회 분리 |
| [FundingContributionTest](../src/test/java/com/gifttogether/funding/FundingContributionTest.java) | 도메인 단위 | 최소 금액·잔액 상한·마지막 소액·완료 후 참여 차단 |
| [FundingDeadlineApiTest](../src/test/java/com/gifttogether/funding/FundingDeadlineApiTest.java) | H2·MockMvc | KST 마감, 오프셋·비정수·잘못된 키, 마감 후 결과와 타인 격리 |
| [FundingDeadlinePostgresTest](../src/test/java/com/gifttogether/funding/FundingDeadlinePostgresTest.java) | PostgreSQL | 실제 잠금·최초 지갑·합계·동일 키 재시도, SQL·커밋 거절·세 회차 |
| [FundingDeadlineTest](../src/test/java/com/gifttogether/funding/FundingDeadlineTest.java) | 도메인 단위 | 직전 참여 허용, 정각 참여 거부와 만료 허용 |
| [FundingDetailApiTest](../src/test/java/com/gifttogether/funding/FundingDetailApiTest.java) | H2·MockMvc | 완료된 참여만 상세 참여자 수에 포함 |
| [FundingExpirationSchedulerTest](../src/test/java/com/gifttogether/funding/FundingExpirationSchedulerTest.java) | H2·수동 스케줄러 | 후보 분리, 상태 가드, 0원 무지갑, 이미 만료 생략 |
| [FundingExpirationSchedulerUnitTest](../src/test/java/com/gifttogether/funding/FundingExpirationSchedulerUnitTest.java) | 단위·Mock | 후속 후보 계속, 집계·조회 실패, 안전 로그·동일 시각, Error 전파 |
| [FundingExpirationTest](../src/test/java/com/gifttogether/funding/FundingExpirationTest.java) | H2·서비스 | 미달 만료 적립 및 동일 펀딩 재처리 중복 방지 |
| [WalletApiTest](../src/test/java/com/gifttogether/wallet/WalletApiTest.java) | H2·MockMvc | 본인 지갑 잔액 |
| [WishlistApiTest](../src/test/java/com/gifttogether/wishlist/WishlistApiTest.java) | H2·MockMvc | 본인 목록과 비인증 요청 차단 |
| [ManualSchedulingTestConfig](../src/test/java/com/gifttogether/funding/ManualSchedulingTestConfig.java) | 테스트 구성 | 예약 메서드 자동 등록 차단. 테스트 건수에서 제외 |
| [auth-security](../frontend/tests/auth-security.test.mjs) | Node | 이전 세션 401 무효화 방지, 동일 JWT 재발급과 복귀 검증 |
| [backend-config](../frontend/tests/backend-config.test.mjs) | Node | origin 형식과 빌드·런타임 일치, manifest 확인 불가 |
| [contribution-attempt](../frontend/tests/contribution-attempt.test.mjs) | Node | 중복 가드, 원래 키·본문, 조회 결과 비교와 오류별 기록 상태 |
| [deadline](../frontend/tests/deadline.test.mjs) | Node | KST 변환과 정각 경계 |
| [input-validation](../frontend/tests/input-validation.test.mjs) | Node | 코드 포인트·UTF-8·UTF-16 단위와 원문 전송, 오류 안내 |

## 위험 및 테스트 설계

| 위험·기법 | 대표 시나리오, 기대 결과와 범위 |
| --- | --- |
| 목표 초과 · 동시성·상태 전이 | 목표 100,000원에 10,000원씩 100건을 요청해 10건 성공, 목표액과 COMPLETED를 단언합니다. 유한한 경합 사례이며 운영 처리량 지표로 사용하지 않습니다. |
| 최초 지갑 생성·중복 적립 · 동시성 | 동일 수신자의 다른 펀딩, 같은 펀딩 동시 만료, 조회·적립의 첫 생성 순서를 제어합니다. PostgreSQL 차단 관계와 지갑 한 개, 잔액·장부 합계를 검증합니다. |
| 중복 결제·타인 조회 · 동등 분할 | 동일 키·동일 본문, 동일 키·상이 본문, 키 누락을 구분하고 최초 응답 재생 또는 충돌을 단언합니다. 타인 범위의 키로 본인 결과를 읽을 수 없습니다. |
| 응답 유실·세션 전환 · 오류 추정 | POST와 조회 응답이 미확정이면 원래 키·본문을 유지합니다. 이전 세션의 401은 최신 인증을 지우지 않습니다. 탭 종료 이후나 교차 기기 복구는 검증하지 않습니다. |
| 마감·마지막 잔액 · 경계값 | 제어 Clock과 UTC 실행에서 KST 마감 전후를 나눕니다. 1–999원 잔액의 전액 예외를 검증합니다. 기존 DB 행의 입력 시간대는 판정하지 않습니다. |
| 중복 가입·입력 한계 · 동시성·경계값 | BCrypt 직전 장벽을 사용해 두 가입이 사전 조회를 통과한 뒤 201·409 각 하나와 사용자 한 행을 확인합니다. 별도로 71·72·73 UTF-8 바이트, 499·500·501 코드 포인트를 다룹니다. |
| 요청 남용 · 동등 분할·회귀 | 신뢰·비신뢰 IP와 출처·계정 예산을 분리합니다. 잘못된 본문도 한도에 도달하면 파싱 전 제한이 적용됩니다. 운영 인그레스와 여러 인스턴스의 공동 예산은 검증 범위 밖입니다. |
| 실패 전파와 복구 · 장애 주입·회귀 | SQL 거절과 커밋 거절을 따로 주입해 다음 후보의 정상 처리와 다음 회차 재처리를 단언합니다. 아래 A·B·C 사례가 근거입니다. |

## PR #11 장애 주입

동일 수신자에게 A 30,000원, B 20,000원, C 50,000원을 준비합니다. B의 거래 INSERT를 즉시 거절하는 경우와 지연 제약 트리거가 커밋에서 거절하는 경우를 각각 검증했습니다. 이전 실행 보고 결과입니다.

| 회차 | A | B | C | 지갑 증가분 | 거래 수 |
| --- | --- | --- | --- | --- | --- |
| 1차 | EXPIRED | OPEN | EXPIRED | 80,000원 | 2 |
| 2차, 장애 제거 | EXPIRED | EXPIRED | EXPIRED | 100,000원 | 3 |
| 3차 | EXPIRED | EXPIRED | EXPIRED | 100,000원 | 3 |

1차에 A·C는 커밋하고 B는 롤백합니다. 2차에 B만 자연 재처리되고 3차에는 추가 거래가 없습니다. flush **성공 후** 인위적 예외, 실제 SQL 실행 거절, 지연 커밋 거절은 별도로 검증했습니다. 커밋 결과 미확인 처리와 회차 로그·집계는 Mock 단위 테스트에서 확인합니다. PostgreSQL 장애 테스트는 DB 결과를 단언하며 회차 로그를 직접 단언하지 않습니다. 커밋 요청 이후 연결 단절은 미검증입니다.

## 기존 실행 결과와 증거

| PR #11 이전 실행 보고 | 통과 | 실패 | 스킵 |
| --- | --- | --- | --- |
| 백엔드 | 157 | 0 | 0 |
| 프런트엔드 | 27 | 0 | 0 |
| 합계 | 184 | 0 | 0 |

백엔드는 기존 143건과 신규 14건입니다. PostgreSQL 33건은 백엔드 157건에 포함합니다. 이전 사전 분석에서 로컬 백엔드 XML 25개로 157건 및 실패·오류·스킵 0건을 확인했습니다. XML은 Git 비추적 산출물이며 현재 HEAD 재실행 결과로 간주하지 않습니다. 프런트엔드 27건은 이전 Codex 실행 보고에 근거합니다. PR #11 리뷰 당시에는 GitHub 체크·상태가 비어 있었다고 보고됐으며 현재 GitHub CI 상태는 확인하지 않았습니다.

PR #10 Chrome은 별도 통합 실행 1건 안의 16개 시나리오 통과 보고입니다. 재현용 스크립트와 실행 산출물은 이 저장소에 추적되지 않으며 184건에 더하지 않습니다. 이번 문서화에서 테스트를 다시 실행하지 않았습니다.

## 격리 실행과 데이터 보호

실제 DB·기존 검증 DB의 환경 설정을 상속하지 않는 테스트 셸을 사용합니다. JDBC·Flyway가 신규 격리 대상을 가리키는지 확인합니다. H2는 테스트별 메모리 DB·초기화 설정을 따릅니다. PostgreSQL은 신규 Testcontainers와 Hibernate validate, Flyway clean 비활성화, 테스트별 SQL 초기화 설정을 사용합니다. 수동 장애 주입의 테스트 컨텍스트는 자동 예약 작업을 제어합니다. 테스트가 만든 리소스만 정리합니다.

Docker 없이 가능한 부분 실행입니다. 전체 실행과 집계를 분리합니다.

```sh
TZ=UTC ./gradlew test --tests '*FundingDeadlineTest' --tests '*FundingDeadlineApiTest' --tests '*FundingExpirationScheduler*'
```

PostgreSQL 및 전체 백엔드 회귀에는 Docker 호환 런타임이 필요합니다. 오프라인 실행에는 준비된 의존성 캐시가 필요합니다.

```sh
TZ=UTC ./gradlew --offline --no-daemon test bootJar
```

Node·ESLint·TypeScript는 Docker가 필요하지 않습니다. [프런트엔드 명령](../frontend/README.md#검증-명령) · [안전한 실행 설정](operations.md)

## 미검증 범위

운영 부하·네트워크, 실제 커밋 응답 유실, 일부 취소·목표 달성·만료 교차 경합, 모든 브라우저·모바일 기기는 미검증입니다. 추적된 E2E 자동화와 코드 커버리지 수치는 없습니다.

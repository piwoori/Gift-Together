# 기술적 의사결정

PR 번호와 병합 커밋은 로컬 Git 이력과 대조했습니다. 아래 대안과 선택 근거는 현재 구현을 설명하는 기술적 해석입니다. 당시 실제로 검토됐다는 기록을 확인한 경우에만 그렇게 표시합니다. 결과의 실행 증거는 [테스트 문서](testing.md)에 따로 표시합니다.

## PR #1 · KST 마감 시간

- **배경과 원인** · JVM 시간대와 마감 정각의 불일치.
- **비교 가능한 대안** · 오프셋 모델 변경 또는 기존 KST 계약에 Clock 적용.
- **적용 구조** · 주입 Clock을 KST로 변환하고 마감 정각부터 참여·취소를 차단.
- **기술적 해석** · 기존 날짜 모델을 유지하면서 기준 시각을 고정할 수 있다.
- **검증과 확인 범위** · 정각, 직전, 오프셋 입력을 검증.
- **남은 한계** · 기존 행의 원래 입력 시간대는 복원할 수 없다.
- **근거** · [PR #1](https://github.com/piwoori/Gift-Together/pull/1), 병합 `7be804f1` · [구현](../src/main/java/com/gifttogether/funding/domain/FundingTime.java) · [테스트](../src/test/java/com/gifttogether/funding/FundingDeadlineApiTest.java)

## PR #2 · 프로젝트 협업 지침

- **배경과 원인** · DB·테스트 변경 범위와 실행 조건이 흩어짐.
- **비교 가능한 대안** · 외부 운영 문서 또는 저장소 내 작업 지침.
- **적용 구조** · AGENTS.md에 잠금 순서·마감·DB 보호·Git 작업 규칙을 명시.
- **기술적 해석** · 코드와 함께 검토할 수 있다.
- **검증과 확인 범위** · 문서와 호출 구조를 정적으로 대조.
- **남은 한계** · 지침의 사실은 구현 변경에 맞춰 갱신해야 한다.
- **근거** · [PR #2](https://github.com/piwoori/Gift-Together/pull/2), 병합 `a6590d8e` · [협업 지침](../AGENTS.md)

## PR #3 · 지갑 적립 동시성

- **배경과 원인** · 같은 수신자 적립에서 lost update와 최초 Wallet 생성 경합.
- **비교 가능한 대안** · 낙관적 재시도, 원자적 갱신, 비관적 잠금.
- **적용 구조** · Funding 잠금 후 수신자 User 행 잠금, Wallet 재조회·생성, 장부와 잔액 동시 커밋.
- **기술적 해석** · 아직 없는 Wallet도 기존 User 행에서 직렬화할 수 있다.
- **검증과 확인 범위** · 실제 잠금 대기, 합계와 단일 지갑을 검증.
- **남은 한계** · 같은 수신자의 쓰기는 직렬 처리된다.
- **근거** · [PR #3](https://github.com/piwoori/Gift-Together/pull/3), 병합 `c439aef6` · [구현](../src/main/java/com/gifttogether/wallet/service/WalletService.java) · [테스트](../src/test/java/com/gifttogether/funding/FundingDeadlinePostgresTest.java)

## PR #4 · 참여 요청 멱등성

- **배경과 원인** · 같은 요청의 재전송이 참여와 모의 결제를 중복 생성할 수 있음.
- **비교 가능한 대안** · 브라우저에서만 억제 또는 DB 범위 키.
- **적용 구조** · 사용자·펀딩·키 UNIQUE와 원본 요청 비교, 응답 스냅샷을 같은 트랜잭션에 저장.
- **기술적 해석** · 응답 유실 뒤에 최초 결과를 재생할 수 있다.
- **검증과 확인 범위** · 동시 동일 키 재생, 다른 요청 충돌과 롤백을 검증.
- **남은 한계** · 키 없는 POST는 각각 별도 요청이다.
- **근거** · [PR #4](https://github.com/piwoori/Gift-Together/pull/4), 병합 `0e6173eb` · [구현](../src/main/java/com/gifttogether/contribution/service/ContributionService.java) · [테스트](../src/test/java/com/gifttogether/funding/FundingDeadlinePostgresTest.java)

## PR #5 · 프런트엔드 멱등성

- **배경과 원인** · 버튼 반복과 응답 유실에서 새 키로 재요청할 수 있음.
- **비교 가능한 대안** · 버튼 제한만 적용하거나 요청 시도까지 저장.
- **적용 구조** · 전송 전 탭 저장소에 키·본문 보존, 동시 동작 차단.
- **기술적 해석** · 리로드 뒤 원래 요청을 복원할 수 있다.
- **검증과 확인 범위** · Node 테스트가 원래 키·본문과 가드를 검증.
- **남은 한계** · 탭 저장소 수명에 의존한다.
- **근거** · [PR #5](https://github.com/piwoori/Gift-Together/pull/5), 병합 `b69b1154` · [프런트엔드 복구 테스트](../frontend/tests/contribution-attempt.test.mjs)

## PR #6 · 최종 참여 금액

- **배경과 원인** · 일률적인 최소 1,000원이 소액 잔액의 목표 달성을 가로막음.
- **비교 가능한 대안** · 모든 최소 금액 완화 또는 마지막 잔액만 예외.
- **적용 구조** · 잠금 후 현재 잔액을 기준으로 1–999원 전액 예외와 정수 금액 검증 적용.
- **기술적 해석** · 일반 최소 규칙과 목표 초과 금지를 유지한다.
- **검증과 확인 범위** · 잔액·금액 경계와 상태 전이를 검증.
- **남은 한계** · 다른 참가자의 선행 참여로 실제 허용액이 바뀔 수 있다.
- **근거** · [PR #6](https://github.com/piwoori/Gift-Together/pull/6), 병합 `27cb8e1a` · [구현](../src/main/java/com/gifttogether/funding/domain/Funding.java) · [테스트](../src/test/java/com/gifttogether/funding/FundingContributionTest.java)

## PR #7 · 참여 결과 조회와 복구

- **배경과 원인** · 응답 유실 후 실제 처리 결과를 모르며 오류마다 기록 삭제 여부가 다름.
- **비교 가능한 대안** · 동일 POST 재시도 또는 별도 조회.
- **적용 구조** · 본인 범위 GET, 요청 일치 검사, 오류 코드별 판정과 미확정 기록 보존.
- **기술적 해석** · 수정 없는 조회로 이전 결제 시도의 스냅샷을 확인할 수 있다.
- **검증과 확인 범위** · 타 사용자 접근 분리, 마감 후 결과 조회를 검증.
- **남은 한계** · 404는 결제 미실행 확정이 아니며 결과는 당시 상태다.
- **근거** · [PR #7](https://github.com/piwoori/Gift-Together/pull/7), 병합 `d432556a` · [구현](../src/main/java/com/gifttogether/contribution/controller/ContributionController.java) · [테스트](../src/test/java/com/gifttogether/funding/FundingDeadlineApiTest.java) · [프런트엔드 복구 테스트](../frontend/tests/contribution-attempt.test.mjs)

## PR #8 · 환경 설정과 배포 보안

- **배경과 원인** · 암묵적 DB 대상과 빌드·실행의 백엔드 목적지 불일치.
- **비교 가능한 대안** · 일반 실행 관례 또는 기동 시 설정 검증.
- **적용 구조** · 명시 DB 설정, 기동 가드, Flyway 보호, dev 문서 공개, rewrite manifest 검증.
- **기술적 해석** · 연결과 라우팅 오류를 조기에 드러낸다.
- **검증과 확인 범위** · 격리 프로필 및 프런트엔드 origin 불일치 검사.
- **남은 한계** · 실제 배포 토폴로지는 미검증.
- **근거** · [PR #8](https://github.com/piwoori/Gift-Together/pull/8), 병합 `bfa42267` · [구현](../src/main/java/com/gifttogether/config/ProductionConfigurationGuard.java) · [테스트](../src/test/java/com/gifttogether/config/DeploymentProfilePostgresTest.java)

## PR #9 · 인증 보안

- **배경과 원인** · 요청 남용, 이전 세션의 401, 안전하지 않은 로그인 복귀.
- **비교 가능한 대안** · 분산 제한 또는 제한형 로컬 저장소, 토큰 비교 또는 세션 ID.
- **적용 구조** · 출처 검증 Sliding Window, JWT 필수 검증, Web Locks와 세션 ID, 복귀 검증.
- **기술적 해석** · 동일 JWT가 다시 발급돼도 로그인 회차를 구분할 수 있다.
- **검증과 확인 범위** · 출처·계정 예산과 프런트엔드 지연 응답을 검증.
- **남은 한계** · 분산 예산은 공유되지 않고 Web Locks 미지원 환경에는 탭 간 한계가 있다.
- **근거** · [PR #9](https://github.com/piwoori/Gift-Together/pull/9), 병합 `ba9960f7` · [구현](../src/main/java/com/gifttogether/auth/limit/AuthRateLimiter.java) · [테스트](../src/test/java/com/gifttogether/auth/limit/AuthLimitApiTest.java) · [세션 테스트](../frontend/tests/auth-security.test.mjs)

## PR #10 · 가입 동시성과 입력 검증

- **배경과 원인** · 사전 이메일 확인과 INSERT 경합, DB와 화면의 길이 단위 차이.
- **비교 가능한 대안** · 사전 조회만 사용하거나 정확한 제약 위반을 트랜잭션 밖에서 매핑.
- **적용 구조** · 쓰기 빈 분리, SQLSTATE 23505와 이메일 UNIQUE를 함께 확인, 코드 포인트·UTF-8·UTF-16 경계를 분리.
- **기술적 해석** · 관련 없는 DB 오류를 중복 가입으로 오인하지 않고 기존 로그인 정책을 보존한다.
- **검증과 확인 범위** · 두 사전 조회 뒤 201·409 각 한 건과 저장 한 행, Unicode 저장을 검증.
- **남은 한계** · 기존 계정 분포와 운영 기본 로케일은 조사 범위 밖이다.
- **근거** · [PR #10](https://github.com/piwoori/Gift-Together/pull/10), 병합 `913414d2` · [구현](../src/main/java/com/gifttogether/auth/service/RegistrationWriter.java) · [테스트](../src/test/java/com/gifttogether/auth/service/RegistrationPostgresTest.java)

## PR #11 · 만료 실패 격리

- **배경과 원인** · 개별 만료 예외가 이후 후보를 중단.
- **비교 가능한 대안** · 새 트랜잭션 구조, 즉시 재시도 또는 기존 호출 바깥 격리.
- **적용 구조** · 건별 프록시 호출의 RuntimeException을 밖에서 포착하고 결과 집계·다음 회차 재처리.
- **기술적 해석** · 기존 적립 원자성과 상태 재확인을 유지한다.
- **검증과 확인 범위** · SQL 실행·커밋 거절 모두 A·C 커밋과 B 한 번 재적립을 검증.
- **남은 한계** · 커밋 응답 유실 및 대량 후보 처리량은 미검증.
- **근거** · [PR #11](https://github.com/piwoori/Gift-Together/pull/11), 병합 `2702f510` · [구현](../src/main/java/com/gifttogether/funding/scheduler/FundingExpirationScheduler.java) · [테스트](../src/test/java/com/gifttogether/funding/FundingDeadlinePostgresTest.java)

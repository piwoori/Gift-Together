# Gift Together 🎁

Gift Together는 여러 사람이 위시리스트 상품 하나에 금액을 나누어 참여하는 공동 선물 펀딩 개인 프로젝트입니다. 카카오톡 선물하기 이용 경험에서 출발해, 한 사람이 선물 가격 전체를 부담하는 문제를 다룹니다. 카카오 서비스와의 연동은 구현 범위 밖입니다.

150,000원짜리 상품에 세 사람이 30,000원, 50,000원, 70,000원을 참여하면 펀딩이 `COMPLETED`가 됩니다. 목표 미달로 만료된 펀딩의 모금액은 수신자의 내부 지갑에 적립됩니다. 결제와 취소는 모의 처리이며 실제 구매·배송·현금 출금 기능은 제공하지 않습니다.

## 구현 기능

- 회원가입·JWT 로그인과 인증 요청 제한, 상품 조회와 본인 위시리스트 관리
- 상품 가격을 목표로 저장하는 펀딩 생성, 목록·상세 조회, 익명 참여, 참여 및 펀딩 취소
- 정수 참여 금액과 잔액 검증. 최소 1,000원이 원칙이며 남은 금액이 1–999원이면 해당 잔액 전액을 허용합니다.
- 모의 결제 성공·실패, 멱등성 키를 통한 최초 응답 재생과 결과 복구
- 목표 달성·KST 만료, 내부 지갑 조회·거래 기록, 만료 스케줄러의 개별 실패 격리

## 기술 스택

| 영역 | 구성 |
| --- | --- |
| 백엔드 | Java 17 toolchain, Spring Boot 3.5.16, Spring MVC·Data JPA·Security·Bean Validation, JJWT 0.12.6, Springdoc OpenAPI 2.8.14, Gradle Wrapper 9.7.1 |
| 프런트엔드 | Next.js 16.4.6, React 19.3.0, TypeScript 5.9.3, Tailwind CSS 4.3.3. 프런트엔드 버전은 잠금 파일 기준입니다. |
| 데이터·검증 | PostgreSQL, Flyway, JUnit Jupiter, Mockito, MockMvc, H2, Testcontainers, Node 테스트. Docker는 PostgreSQL 통합 테스트에 사용합니다. |

[백엔드 의존성 선언](build.gradle) · [프런트엔드 잠금 파일](frontend/package-lock.json)

## 아키텍처

```mermaid
flowchart LR
    Browser["Browser"] -->|상대 API 경로| Next["Next.js Frontend"]
    Next -->|API rewrite| Spring["Spring Boot Backend"]
    Next -->|SSR 서버 전용 origin| Spring
    Spring --> Postgres["PostgreSQL"]
    Scheduler["Funding Expiration Scheduler"] -->|건별 서비스 호출| Spring
```

브라우저는 상대 경로를 사용합니다. Next.js는 rewrite와 SSR에 서버 전용 `BACKEND_BASE_URL`을 사용합니다. [상세 아키텍처](docs/architecture.md)

## 대표 기술 사례

| 문제 | 해결 | 검증 근거와 관찰 결과 |
| --- | --- | --- |
| 같은 지갑의 동시 적립과 최초 생성 경합 | Funding → User → Wallet 순서와 User 잠금 뒤 재조회 | PostgreSQL 잠금 경합 테스트에서 지갑 한 개, 적립 합계와 거래 기록을 검증합니다. |
| 응답을 잃은 참여를 다시 보내면 결제가 중복될 수 있음 | 사용자·펀딩·키 범위와 최초 응답 스냅샷 | 동일 키 재생·충돌을 PostgreSQL에서, 원래 키·본문 보존을 Node와 이전 Chrome 실행에서 확인했습니다. |
| 마감 정각과 입력 경계가 환경마다 다르게 해석될 수 있음 | KST 계약, 잠금 후 시간 검사와 Unicode 단위 명시 | UTC 실행 환경의 마감 테스트와 PostgreSQL의 500개 보충 문자 저장 검증이 있습니다. |
| 인증 남용과 빌드·실행 설정의 불일치 | 출처 기반 요청 제한, 세션별 응답 처리, rewrite 목적지 검증 | 요청 제한·지연 응답·설정 불일치를 격리 테스트에서 검증했습니다. |
| 한 건의 만료 실패가 뒤 후보까지 지연 | 건별 트랜잭션 바깥 예외 처리와 다음 회차 재조회 | PostgreSQL A·B·C 검증에서 두 건은 커밋되고 실패 건은 다음 회차에 한 번 적립됐습니다. |

[PR #1–#11의 문제와 선택](docs/engineering-decisions.md) · [검증 사례와 증거](docs/testing.md)

## 테스트 요약

**PR #11 이전 실행 보고 기준 184건 통과, 실패·스킵 0건**입니다. 백엔드 157건에 PostgreSQL 33건이 포함되고 프런트엔드는 27건입니다. 이번 문서화에서 재실행하지 않았습니다. 백엔드 로컬 XML과 프런트엔드 이전 실행 보고의 증거 수준, 별도 PR #10 Chrome 실행은 [테스트 문서](docs/testing.md)에서 구분합니다.

## 빠른 실행

Java 17 toolchain, Gradle Wrapper 실행용 JVM, Node.js와 npm, 신규 격리 PostgreSQL을 준비합니다. 먼저 JDBC와 별도 Flyway 연결이 있다면 두 대상이 모두 신규 DB인지 확인합니다. [실행·운영 가이드](docs/operations.md)에 따라 환경변수를 주입하고 백엔드를 `dev`로 시작한 뒤 [프런트엔드](frontend/README.md)를 시작합니다. 서버 기동 시 Flyway와 만료 스케줄러가 실행될 수 있습니다.

## 개인 기여와 AI 활용

프로젝트 소유자는 아이디어 기획, 요구사항·정책 결정, 개선 방향 승인, 결과 검토와 Git 브랜치·커밋·PR·병합 관리를 맡았습니다. ChatGPT는 설계 검토, 위험 분석, 작업 지시문 작성과 코드 리뷰를 지원했습니다. Codex는 승인 범위의 구현, 테스트 작성·실행, 검증 보고와 문서 작성을 지원했습니다. 초기 작업의 세부 역할과 개인별 코드 기여율은 확인 가능한 범위에서만 다룹니다.

## 상세 문서

- [시스템 아키텍처](docs/architecture.md)
- [데이터베이스와 ERD](docs/database.md)
- [API 명세](docs/api.md)
- [기술적 의사결정](docs/engineering-decisions.md)
- [테스트 및 검증](docs/testing.md)
- [실행·보안·운영 가이드](docs/operations.md)

운영 부하 테스트와 다중 인스턴스 운영 검증은 미실시 범위입니다. 모의 결제와 내부 지갑의 한계는 [운영 가이드](docs/operations.md#운영-및-보안-한계)를 참고하세요.

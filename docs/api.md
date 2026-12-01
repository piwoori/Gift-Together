# API 명세

브라우저는 Next.js의 상대 `/api/...` 경로를 사용합니다. 백엔드 직접 호출은 승인된 격리 HTTP(S) origin을 사용합니다. 보호 경로에는 `Authorization: Bearer <token>`을 보냅니다. JSON 본문이 있는 요청은 `Content-Type: application/json`을 사용합니다. 아래 업무 API에는 Query Parameter가 없습니다. 경로의 ID는 `Long`입니다.

컨트롤러 공통 오류 형식은 `{ "code": "...", "message": "..." }`입니다. 입력 위반은 대개 `400 BAD_REQUEST`, 권한 위반은 `403 FORBIDDEN`, 상태 충돌은 `409`입니다. Spring Security 진입점의 인증 실패 401과 접근 거부 403, 프레임워크의 일반 JSON 파싱 오류는 동일 본문 형식을 보장하지 않습니다. [SecurityConfig](../src/main/java/com/gifttogether/config/SecurityConfig.java) · [GlobalExceptionHandler](../src/main/java/com/gifttogether/common/exception/GlobalExceptionHandler.java)

## 업무 API 17개

| 메서드와 경로 | 접근 및 요청 | 정상 응답 | 주요 오류 |
| --- | --- | --- | --- |
| `POST /api/auth/signup` | 공개, 출처 확인. `SignupRequest` | 201 `SignupResponse` | 400, 403 출처, 409 `EMAIL_ALREADY_EXISTS`, 429 |
| `POST /api/auth/login` | 공개, 출처 확인. `LoginRequest` | 200 `LoginResponse` | 400, 401 자격 불일치, 403 출처, 429 |
| `GET /api/products` | 인증 | 200 `ProductResponse[]` | 401 |
| `GET /api/wishlist` | 인증, 본인 항목 | 200 `WishlistResponse[]` | 401, 404 `USER_NOT_FOUND` |
| `POST /api/wishlist` | 인증, 본인 항목에 `WishlistAddRequest` | 201 빈 본문 | 400, 401, 404 사용자·상품, 409 중복 |
| `DELETE /api/wishlist/{wishlistItemId}` | 인증, 항목 소유자 | 204 | 401, 403, 404 `WISHLIST_ITEM_NOT_FOUND` |
| `GET /api/fundings/my` | 인증, 본인이 만든 목록 | 200 `FundingListResponse[]` | 401 |
| `GET /api/fundings/{fundingId}` | 공개 | 200 `FundingDetailResponse` | 404 `FUNDING_NOT_FOUND` |
| `POST /api/fundings` | 인증, 본인 위시리스트 상품. `FundingCreateRequest` | 201 `FundingCreateResponse` | 400, 401, 404 |
| `POST /api/fundings/{fundingId}/cancel` | 인증, 펀딩 생성자 | 204 | 401, 403, 404, 409 `CONFLICT` |
| `POST /api/fundings/{fundingId}/contributions` | 인증. `ContributionCreateRequest`, 선택 `Idempotency-Key` | 201 `ContributionCreateResponse` | 400, 401, 404, 409 상태·마감·키 충돌 |
| `GET /api/fundings/{fundingId}/contributions` | 공개, 익명 닉네임 비공개 | 200 `ContributionResponse[]` | 404 `FUNDING_NOT_FOUND` |
| `GET /api/fundings/{fundingId}/contributions/my` | 인증, 해당 펀딩의 본인 참여 | 200 `MyContributionResponse[]` | 401, 404 `FUNDING_NOT_FOUND` |
| `GET /api/fundings/{fundingId}/contributions/idempotency` | 인증, 본인 범위, 필수 `Idempotency-Key` | 200 `ContributionAttemptResponse`, `no-store` | 400 키, 401, 404 `CONTRIBUTION_ATTEMPT_NOT_FOUND` 및 `no-store` |
| `POST /api/fundings/{fundingId}/contributions/{contributionId}/cancel` | 인증, 해당 펀딩의 본인 참여 | 204 | 401, 403, 404, 409 상태·마감·결제 상태 |
| `GET /api/wallet` | 인증, 본인. 없으면 지갑 생성 | 200 `WalletResponse` | 401 |
| `GET /api/wallet/transactions` | 인증, 본인. 지갑이 없으면 빈 목록 | 200 `WalletTransactionResponse[]` | 401 |

본문은 표에 요청 DTO를 명시한 API에서만 사용합니다. 참여 생성 이외의 쓰기 API에는 참여 멱등성 키로 재생하는 계약이 없습니다. [인증](../src/main/java/com/gifttogether/auth/controller/AuthController.java) · [상품](../src/main/java/com/gifttogether/product/controller/ProductController.java) · [위시리스트](../src/main/java/com/gifttogether/wishlist/controller/WishlistController.java) · [펀딩](../src/main/java/com/gifttogether/funding/controller/FundingController.java) · [참여](../src/main/java/com/gifttogether/contribution/controller/ContributionController.java) · [지갑](../src/main/java/com/gifttogether/wallet/controller/WalletController.java)

## 요청과 검증

| DTO | 필드와 검증 |
| --- | --- |
| [SignupRequest](../src/main/java/com/gifttogether/auth/dto/SignupRequest.java) | 필수 문자열 `email`(이메일 형식), `nickname`(최대 50 UTF-16 단위), `password`(최소 8 UTF-16 단위, 최대 72 UTF-8 바이트). 이메일은 검증 이후 trim·기본 로케일 소문자화하고 결과를 최대 100 코드 포인트로 제한합니다. 닉네임은 검증 이후 trim합니다. |
| [LoginRequest](../src/main/java/com/gifttogether/auth/dto/LoginRequest.java) | 필수 문자열 `email`(이메일 형식), `password`(공백이 아닌 값). 가입의 새 길이 상한을 적용하지 않습니다. |
| [WishlistAddRequest](../src/main/java/com/gifttogether/wishlist/dto/WishlistAddRequest.java) | 필수 양의 `Long productId`. |
| [FundingCreateRequest](../src/main/java/com/gifttogether/funding/dto/FundingCreateRequest.java) | 필수 `Long productId`, 필수 `LocalDateTime expiredAt`, 선택 `String message`(null 가능, 최대 500 코드 포인트). 상품은 본인 위시리스트에서 확인하고 목표는 현재 상품가로 저장합니다. |
| [ContributionCreateRequest](../src/main/java/com/gifttogether/contribution/dto/ContributionCreateRequest.java) | 필수 `Long amount`는 양의 정수 JSON 토큰. `boolean anonymous`, `boolean simulatePaymentFailure`는 생략 시 false. |

`expiredAt`은 오프셋 없는 ISO 날짜·시간입니다. 예시 `2027-01-15T18:00:00`은 KST 18시이며, `Z`나 `+09:00`이 붙은 생성 요청은 거절합니다. 마감은 생성 시 미래여야 합니다. 참여·취소는 스케줄러 실행 전이라도 마감 정각부터 차단됩니다. 신규 참여는 최소 1,000원, 최대 남은 목표액입니다. 잔액이 1–999원이면 그 전액만 허용합니다. 화면 검증은 입력을 돕고 서버 검증이 최종 결정합니다.

## 응답 DTO

아래는 Java 타입입니다. 공개·본인 참여 응답에서 익명 참여 닉네임은 `익명`으로 표시됩니다. `Long`은 JSON 수, enum은 문자열, `LocalDateTime`은 오프셋 없는 시각으로 표현됩니다. `?`는 서비스·도메인에서 null이 가능한 항목입니다.

- [LoginResponse](../src/main/java/com/gifttogether/auth/dto/LoginResponse.java) · `accessToken: String`, `tokenType: String`, `userId: Long`, `nickname: String`
- [SignupResponse](../src/main/java/com/gifttogether/auth/dto/SignupResponse.java) · `userId: Long`, `nickname: String`, `email: String`
- [ContributionAttemptResponse](../src/main/java/com/gifttogether/contribution/dto/ContributionAttemptResponse.java) · `request: ContributionCreateRequest`, `result: ContributionCreateResponse`
- [ContributionCreateResponse](../src/main/java/com/gifttogether/contribution/dto/ContributionCreateResponse.java) · `contributionId: Long`, `fundingId: Long`, `contributorId: Long`, `amount: Long`, `contributionStatus: ContributionStatus`, `currentAmount: Long`, `remainingAmount: Long`, `fundingStatus: FundingStatus`
- [ContributionResponse](../src/main/java/com/gifttogether/contribution/dto/ContributionResponse.java) · `contributionId: Long`, `contributorNickname: String`, `amount: Long`, `status: ContributionStatus`, `anonymous: boolean`
- [MyContributionResponse](../src/main/java/com/gifttogether/contribution/dto/MyContributionResponse.java) · `contributionId: Long`, `contributorNickname: String`, `amount: Long`, `status: ContributionStatus`, `anonymous: boolean`
- [FundingCreateResponse](../src/main/java/com/gifttogether/funding/dto/FundingCreateResponse.java) · `fundingId: Long`, `productId: Long`, `targetAmount: Long`, `currentAmount: Long`, `status: FundingStatus`, `message: String?`, `expiredAt: LocalDateTime`
- [FundingDetailResponse](../src/main/java/com/gifttogether/funding/dto/FundingDetailResponse.java) · `fundingId: Long`, `receiverId: Long`, `receiverNickname: String`, `productId: Long`, `productName: String`, `productImageUrl: String?`, `targetAmount: Long`, `currentAmount: Long`, `remainingAmount: Long`, `status: FundingStatus`, `message: String?`, `expiredAt: LocalDateTime`, `participantCount: long`
- [FundingListResponse](../src/main/java/com/gifttogether/funding/dto/FundingListResponse.java) · `fundingId: Long`, `productName: String`, `productImageUrl: String?`, `targetAmount: Long`, `currentAmount: Long`, `status: FundingStatus`
- [ProductResponse](../src/main/java/com/gifttogether/product/dto/ProductResponse.java) · `productId: Long`, `name: String`, `price: Long`, `imageUrl: String?`
- [WalletResponse](../src/main/java/com/gifttogether/wallet/dto/WalletResponse.java) · `walletId: Long`, `userId: Long`, `balance: Long`
- [WalletTransactionResponse](../src/main/java/com/gifttogether/wallet/dto/WalletTransactionResponse.java) · `transactionId: Long`, `fundingId: Long`, `amount: Long`, `type: WalletTransactionType`, `createdAt: LocalDateTime`
- [WishlistResponse](../src/main/java/com/gifttogether/wishlist/dto/WishlistResponse.java) · `wishlistItemId: Long`, `productId: Long`, `productName: String`, `price: Long`, `imageUrl: String?`

## 참여 멱등성과 결과 조회

- 키는 `[A-Za-z0-9._~-]{1,128}`이고 사용자·펀딩·키 범위입니다. `amount`, `anonymous`, `simulatePaymentFailure`가 모두 같으면 최초 결과를 재생합니다.
- 저장된 키의 다른 본문은 `409 IDEMPOTENCY_KEY_CONFLICT`입니다. 신규 요청의 마감 또는 상태 위반은 각각 `FUNDING_DEADLINE_PASSED`, `FUNDING_NOT_OPEN`일 수 있습니다.
- 키 없는 POST는 독립 참여입니다. 전체 트랜잭션 롤백으로 키 기록이 남지 않으면 키를 다시 사용할 수 있습니다. 최초 응답은 당시 모금액·잔액·상태이므로 현재 상세와 다를 수 있습니다.
- 결과 GET은 키를 요구하고 인증 사용자와 펀딩으로 범위를 제한합니다. 반환값은 원래 `request`와 `result`이며, 미조회 응답은 결제 미실행의 확정 근거가 아닙니다.
- 모의 실패가 정상 저장되면 HTTP **201**의 `contributionStatus=FAILED`입니다. 이 요청은 모금액을 늘리지 않습니다.

[참여 서비스](../src/main/java/com/gifttogether/contribution/service/ContributionService.java) · [응답 스냅샷](../src/main/java/com/gifttogether/contribution/domain/ContributionIdempotency.java)

## 인증 요청 제한과 Swagger

기본값은 로그인 출처 30회/1분, 출처·계정 조합 5회/5분, 가입 출처 10회/10분입니다. 한도 초과는 `429 RATE_LIMITED`와 `Retry-After` 초 단위, `Cache-Control: no-store`를 반환합니다. 출처 단계에서 거절하면 본문을 다시 읽지 않으므로 조합 버킷의 대기 시간까지 합산하는 계약은 없습니다. 출처 검증 실패는 `403 AUTH_SOURCE_UNVERIFIED`입니다. 상세 신뢰 조건은 [운영 가이드](operations.md#운영-프록시-신뢰-경계)를 참조합니다.

Swagger UI는 `/swagger-ui/index.html`, OpenAPI JSON은 `/v3/api-docs`입니다. `dev & !prod`에서만 공개합니다. 기본·운영 프로필은 문서 경로를 제한합니다.

## 예시

다음 ID, 이메일, 비밀번호, 키와 응답은 설명용 가상 예제입니다. Bearer가 필요한 요청에는 `Authorization: Bearer <example-token>`을 사용합니다.

| 호출 | 예시 요청 → 예상 응답 |
| --- | --- |
| 가입 | `{"email":"demo@example.test","nickname":"예시","password":"example-only-123"}` → 201 `{"userId":1,"nickname":"예시","email":"demo@example.test"}` |
| 로그인 | `{"email":"demo@example.test","password":"example-only-123"}` → 200 `{"accessToken":"<example-token>","tokenType":"Bearer","userId":1,"nickname":"예시"}` |
| 펀딩 생성 | `{"productId":2,"expiredAt":"2027-01-15T18:00:00","message":"함께 선물해요"}` → 201 `{"fundingId":3,"productId":2,"targetAmount":3000,"currentAmount":0,"status":"OPEN","message":"함께 선물해요","expiredAt":"2027-01-15T18:00:00"}` |
| 참여 생성 | 키 `demo-1`, `{"amount":1000,"anonymous":false,"simulatePaymentFailure":false}` → 201 `{"contributionId":4,"fundingId":3,"contributorId":5,"amount":1000,"contributionStatus":"COMPLETED","currentAmount":1000,"remainingAmount":2000,"fundingStatus":"OPEN"}` |
| 동일 요청 재생 | 같은 키·본문 → 최초 201과 같은 응답 |
| 키 충돌 | 같은 키로 `amount` 변경 → 409 `{"code":"IDEMPOTENCY_KEY_CONFLICT","message":"이미 다른 참여 요청에 사용된 Idempotency-Key입니다."}` |
| 결과 조회 | `GET /api/fundings/3/contributions/idempotency`, 키 `demo-1` → 200 `{request,result}`, 각각 위 참여 요청·최초 응답 |
| 모의 결제 실패 | 새 키, `{"amount":1000,"anonymous":false,"simulatePaymentFailure":true}` → 201 `contributionStatus=FAILED`, 모금액 변화 없음 |
| 지갑 조회 | `GET /api/wallet` → 200 `{"walletId":6,"userId":1,"balance":0}` |

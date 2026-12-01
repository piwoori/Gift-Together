# Gift Together 프런트엔드

Next.js App Router는 가입·로그인, 위시리스트, 펀딩·참여 복구, 지갑 화면을 제공합니다. 잠금 파일 기준 Next.js 16.4.6, React 19.3.0, TypeScript 5.9.3, Tailwind CSS 4.3.3을 사용합니다. Next.js의 Node 엔진 하한은 20.9.0입니다. npm으로 잠금 파일을 사용하며, TypeScript 파일을 직접 가져오는 Node 테스트에는 타입 제거를 지원하는 런타임이 필요합니다.

## 개발과 프로덕션 실행

프런트엔드 디렉터리에서 실행합니다. 먼저 [격리 백엔드](../docs/operations.md)를 준비합니다.

```sh
npm ci
npm run dev -- --hostname 127.0.0.1
```

개발 기본 백엔드는 `http://127.0.0.1:8080`입니다. 다른 주소를 쓸 때는 셸 또는 비공개 로컬 설정에 서버 전용 `BACKEND_BASE_URL`을 지정합니다. 브라우저는 상대 `/api/...`로 접근하고 Next.js rewrite를 거칩니다. 펀딩 상세 SSR은 같은 origin 설정으로 백엔드를 직접 읽습니다. 실제 자격 증명은 프런트엔드에 주입하지 않습니다.

```sh
export BACKEND_BASE_URL=http://127.0.0.1:18080
npm run build -- --webpack
npm run start -- --hostname 127.0.0.1
```

위 포트는 예시입니다. 실제 격리 백엔드 포트와 일치시킵니다. 프로덕션 시작 시 빌드 manifest의 rewrite와 런타임 설정을 대조하며, 확인할 수 없거나 불일치하면 시작을 거부합니다. 주소를 바꾸면 다시 빌드합니다. [환경 예제](.env.example) · [Next.js 설정](next.config.ts)

## 세션과 참여 복구

JWT와 로그인별 세션 ID를 하나의 `localStorage` 레코드에 저장하고, 기존 JWT 단독 값은 변환합니다. 해당 요청의 세션이 현재 세션과 같을 때만 401로 인증 상태를 해제합니다. 같은 탭은 인증 변경 이벤트, 다른 탭은 storage 이벤트로 동기화합니다. Web Locks가 지원되는 환경에서는 참여 탭의 쓰기·조건부 무효화를 직렬화하며 미지원 환경에서는 탭 간 원자성이 보장되지 않습니다. 로그인 복귀는 안전한 동일 출처 내부 경로만 허용하며 기본값은 `/fundings`입니다.

참여 시도는 전송 전에 사용자·펀딩 단위로 `sessionStorage`에 기록합니다. 이전 세션의 응답은 UI와 기록에 적용하지 않습니다. 미확정 결과에서는 같은 키·본문을 다시 보내거나 기존 결과를 조회합니다. 일반적으로 탭을 닫으면 해당 복구 저장소도 종료됩니다. 가입·로그인 429는 재시도 시간을 표시하며 자동 재전송하지 않습니다.

## 검증 명령

```sh
TZ=UTC node --test tests/*.test.mjs
npm run lint
./node_modules/.bin/tsc --noEmit --incremental false
```

[아키텍처](../docs/architecture.md) · [API](../docs/api.md) · [테스트와 증거](../docs/testing.md) · [프록시와 운영](../docs/operations.md)

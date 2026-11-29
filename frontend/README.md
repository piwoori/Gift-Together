This is a [Next.js](https://nextjs.org) project bootstrapped with [`create-next-app`](https://nextjs.org/docs/app/api-reference/cli/create-next-app).

## Getting Started

Development uses `http://127.0.0.1:8080` as the default backend origin. Set `BACKEND_BASE_URL` in the shell or a private `.env.local` file to override it. See [.env.example](.env.example).

```bash
npm ci
npm run dev -- --hostname 127.0.0.1
```

Production requires the same server-only `BACKEND_BASE_URL` at build and start. Startup verifies the built API rewrite against the runtime origin and fails if they differ. Rebuild when the backend origin changes. Browser requests continue to use relative `/api/...` paths. Do not put DB credentials or JWT secrets in frontend environment files.

Open [http://localhost:3000](http://localhost:3000) with your browser to see the result.

You can start editing the page by modifying `app/page.tsx`. The page auto-updates as you edit the file.

This project uses [`next/font`](https://nextjs.org/docs/app/building-your-application/optimizing/fonts) to automatically optimize and load [Geist](https://vercel.com/font), a new font family for Vercel.

## Learn More

To learn more about Next.js, take a look at the following resources:

- [Next.js Documentation](https://nextjs.org/docs) - learn about Next.js features and API.
- [Learn Next.js](https://nextjs.org/learn) - an interactive Next.js tutorial.

You can check out [the Next.js GitHub repository](https://github.com/vercel/next.js) - your feedback and contributions are welcome!

## Deploy on Vercel

The easiest way to deploy your Next.js app is to use the [Vercel Platform](https://vercel.com/new?utm_medium=default-template&filter=next.js&utm_source=create-next-app&utm_campaign=create-next-app-readme) from the creators of Next.js.

Check out our [Next.js deployment documentation](https://nextjs.org/docs/app/building-your-application/deploying) for more details.

### 인증 상태와 참여 복구

로그인 성공마다 무작위 세션 ID를 만들고 JWT와 함께 같은 localStorage 키에 저장합니다.
기존 JWT 단독 저장 값은 토큰을 유지하며 레코드로 전환합니다. 요청을 보낸 세션이
현재 세션일 때만 401이 로그인 상태를 해제하고 로그인 페이지로 이동시킵니다. 같은
탭은 인증 변경 이벤트로, 다른 탭은 storage 이벤트로 동기화합니다. Web Locks를 지원하는
환경에서는 참여하는 탭의 인증 쓰기와 조건부 무효화가 직렬화됩니다. Web Locks가 없는
브라우저에서는 같은 탭과 저장소에서 관찰 가능한 변경을 보호하며 탭 간 원자성은
보장되지 않습니다.

참여 응답은 요청 세션이 유효할 때만 화면과 복구 기록에 반영합니다. 미해결 기록은
기존 사용자·펀딩 기준의 sessionStorage에 남으며 같은 계정으로 재로그인하면 기존
요청 키와 본문을 복구할 수 있습니다. 로그인은 동일 출처의 내부 화면으로 복귀하며
경로 검증에 실패하면 /fundings로 이동합니다. 가입·로그인에서 429는 재시도 안내를
표시하며 자동으로 다시 보내지 않습니다.

격리 검증에서는 루프백 모의 HTTP 서버를 대상으로 rewrite 동작을 확인합니다.
운영에서는 신뢰된 외부 인그레스가 출처 헤더를 재작성하고 Next.js 직접 접근을
제한해야 합니다. 자세한 계약은 [루트 README](../README.md)의 인증 요청 제한과 프록시
설정을 참조하세요. 프런트엔드 검증은
`TZ=UTC node --test tests/*.test.mjs`, `npm run lint`,
`./node_modules/.bin/tsc --noEmit --incremental false`,
격리용 BACKEND_BASE_URL을 지정한 `npm run build -- --webpack`을 사용합니다.


export type LoginRequest = {
    email: string;
    password: string;
};

export type LoginResponse = {
    accessToken: string;
    userId: number;
    nickname: string;
};

const TOKEN_KEY = "gift_together_access_token";
export const AUTH_CHANGE = "gift-together-auth-change";

export type AuthSession = { token: string; id: string | null };

export function getAuthSession(): AuthSession | null {
    if (typeof window === "undefined") return null;
    const raw = localStorage.getItem(TOKEN_KEY);
    if (!raw) return null;
    if (!raw.startsWith("{")) return { token: raw, id: null };
    try {
        const record = JSON.parse(raw);
        return typeof record.token === "string" && typeof record.id === "string" ? record : null;
    } catch {
        return null;
    }
}

export function isCurrentAuthSession(session: AuthSession): boolean {
    const current = getAuthSession();
    return current?.id === session.id && current.token === session.token;
}

export function withAuthSessionLock<T>(action: () => T): Promise<T> {
    const locks = navigator.locks;
    return locks ? locks.request(TOKEN_KEY, () => action()) : Promise.resolve(action());
}

function writeSession(token: string): void {
    const id = Array.from(crypto.getRandomValues(new Uint8Array(16)),
        byte => byte.toString(16).padStart(2, "0")).join("");
    localStorage.setItem(TOKEN_KEY, JSON.stringify({ token, id }));
    window.dispatchEvent(new Event(AUTH_CHANGE));
}

export function migrateAuthSession(): Promise<void> {
    return withAuthSessionLock(() => {
        const session = getAuthSession();
        if (session?.id === null) writeSession(session.token);
    });
}

function removeSession(): void {
    localStorage.removeItem(TOKEN_KEY);
    window.dispatchEvent(new Event(AUTH_CHANGE));
}

export function invalidateAuthSession(session: AuthSession, onInvalidated: () => void): Promise<void> {
    return withAuthSessionLock(() => {
        if (!isCurrentAuthSession(session)) return;
        removeSession();
        onInvalidated();
    });
}

function checkRateLimit(response: Response): void {
    if (response.status !== 429) return;
    const retryAfter = response.headers.get("Retry-After");
    const seconds = retryAfter && /^[1-9][0-9]{0,8}$/.test(retryAfter) ? retryAfter : null;
    throw new Error(seconds ? `요청이 너무 많습니다. ${seconds}초 후 다시 시도해 주세요.`
        : "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
}

export async function login(
    request: LoginRequest
): Promise<LoginResponse> {
    const response = await fetch("/api/auth/login", {
        method: "POST",
        headers: {
            "Content-Type": "application/json",
        },
        body: JSON.stringify(request),
        cache: "no-store",
    });

    checkRateLimit(response);
    if (!response.ok) {
        throw new Error("이메일 또는 비밀번호를 확인해 주세요.");
    }

    return response.json();
}

export function saveAccessToken(token: string): Promise<void> {
    return withAuthSessionLock(() => writeSession(token));
}

export function getAccessToken(): string | null {
    return getAuthSession()?.token ?? null;
}

export function logout(): Promise<void> {
    return withAuthSessionLock(removeSession);
}

export type SignupRequest = {
    email: string;
    password: string;
    nickname: string;
};

export async function signup(
    request: SignupRequest
): Promise<void> {
    const response = await fetch("/api/auth/signup", {
        method: "POST",
        headers: {
            "Content-Type": "application/json",
        },
        body: JSON.stringify(request),
        cache: "no-store",
    });

    checkRateLimit(response);
    if (response.status === 409) {
        throw new Error("이미 가입된 이메일입니다.");
    }

    if (response.status === 400) {
        const error = await response.json().catch(() => null);
        if (error?.code === "BAD_REQUEST" && typeof error.message === "string") {
            throw new Error(error.message);
        }
    }

    if (!response.ok) {
        throw new Error("회원가입에 실패했습니다. 입력 정보를 확인해 주세요.");
    }
}

export function getCurrentUserId(token = getAccessToken()): number | null {

    if (!token) return null;

    try {
        const payload = JSON.parse(
            atob(
                token
                    .split(".")[1]
                    .replace(/-/g, "+")
                    .replace(/_/g, "/")
            )
        );

        const userId = Number(payload.sub);

        return Number.isSafeInteger(userId) && userId > 0
            ? userId
            : null;
    } catch {
        return null;
    }
}
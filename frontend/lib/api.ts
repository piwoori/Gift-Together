import { getAuthSession, invalidateAuthSession } from "@/lib/auth";

export async function apiFetch(
    path: string,
    options: RequestInit = {}
): Promise<Response> {
    const session = getAuthSession();
    const headers = new Headers(options.headers);

    if (session) {
        headers.set("Authorization", `Bearer ${session.token}`);
    }

    const response = await fetch(path, {
        ...options,
        headers,
        cache: "no-store",
    });

    if (response.status === 401 && session) {
        await invalidateAuthSession(session, () => {
            const { pathname, search, hash } = window.location;
            window.location.replace(`/login?next=${encodeURIComponent(pathname + search + hash)}`);
        });
    }

    return response;
}

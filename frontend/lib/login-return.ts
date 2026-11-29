export function loginReturnPath(value: string | null, origin: string): string {
    const fallback = "/fundings";
    if (!value || !value.startsWith("/") || value.startsWith("//") || /[\s\\]|\p{Cc}/u.test(value)) {
        return fallback;
    }
    const rawPath = value.split(/[?#]/, 1)[0];
    // Preserve encoded query values. Only decode the pathname to inspect its boundaries.
    if (/%(?:2f|5c|25)/i.test(rawPath)) return fallback;

    try {
        const url = new URL(value, origin);
        const path = decodeURIComponent(url.pathname);
        if (url.origin !== origin || path.startsWith("//") || /[\s\\]|\p{Cc}/u.test(path)
            || /^\/(api|login)(?:\/|$)/i.test(path)) {
            return fallback;
        }
        return url.pathname + url.search + url.hash;
    } catch {
        return fallback;
    }
}

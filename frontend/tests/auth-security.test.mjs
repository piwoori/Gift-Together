import assert from "node:assert/strict";
import test from "node:test";
import {
    getAuthSession, invalidateAuthSession, login, logout, migrateAuthSession, saveAccessToken, signup,
} from "../lib/auth.ts";
import { loginReturnPath } from "../lib/login-return.ts";

test("return path preserves local funding pages, queries and fragments", () => {
    const origin = "https://app.example.test";
    const target = "/fundings/17/contribute?next=%2Ffundings#details";
    assert.equal(loginReturnPath(target, origin), target);
    for (const invalid of [null, "", "https://other.example.test", "//other.example.test",
        "/\\other.example.test", "/%2fother.example.test", "/%252fother.example.test",
        "/%00foo", "/bad path", "/a/..//other.example.test", "/api", "/api/auth",
        "/lo%67in", "/items/../login", "/bad%"]) {
        assert.equal(loginReturnPath(invalid, origin), "/fundings", String(invalid));
    }
});

test("legacy migration is stable and stale 401s cannot remove a new session, even with the same JWT", async (t) => {
    const store = new Map([["gift_together_access_token", "old.jwt.token"]]);
    t.mock.method(globalThis, "fetch", async () => new Response(null, {
        status: 429, headers: { "Retry-After": "23" },
    }));
    Object.defineProperties(globalThis, {
        window: { configurable: true, value: new EventTarget() },
        localStorage: { configurable: true, value: {
            getItem: key => store.get(key) ?? null,
            setItem: (key, value) => store.set(key, value),
            removeItem: key => store.delete(key),
        } },
    });
    try {
        await migrateAuthSession();
        const legacy = getAuthSession();
        assert.ok(legacy.id);
        await migrateAuthSession();
        assert.deepEqual(getAuthSession(), legacy);

        await saveAccessToken(legacy.token);
        const current = getAuthSession();
        assert.notEqual(current.id, legacy.id);
        let redirects = 0;
        const redirect = () => { redirects += 1; };
        await invalidateAuthSession(legacy, redirect);
        assert.deepEqual(getAuthSession(), current);
        await assert.rejects(login({ email: "a", password: "b" }), /23초/);
        await assert.rejects(signup({ email: "a", password: "b", nickname: "c" }), /23초/);
        assert.deepEqual(getAuthSession(), current);

        await Promise.all([invalidateAuthSession(current, redirect), invalidateAuthSession(current, redirect)]);
        assert.equal(redirects, 1);
        assert.equal(getAuthSession(), null);
        await logout();
        await invalidateAuthSession(current, redirect);
        assert.equal(redirects, 1);
    } finally {
        delete globalThis.window;
        delete globalThis.localStorage;
    }
});

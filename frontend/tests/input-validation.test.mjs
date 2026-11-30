import assert from "node:assert/strict";
import test from "node:test";
import { signup } from "../lib/auth.ts";
import {
    codePointLength, EMAIL_CODE_POINT_LIMIT, fundingMessageTooLong, signupInputError,
} from "../lib/input-validation.ts";

test("email guidance counts code points without imposing client-side normalization", () => {
    assert.equal(EMAIL_CODE_POINT_LIMIT, 100);
    assert.equal(codePointLength("A".repeat(99) + "😀"), 100);
    assert.equal(codePointLength("A".repeat(100) + "😀"), 101);
});

test("signup checks original password bytes, minimum and confirmation", () => {
    for (const password of ["a".repeat(71), "a".repeat(72), "한".repeat(24), "😀".repeat(18),
        "한".repeat(23) + "ab", "한".repeat(23) + "abc", " password "]) {
        assert.equal(signupInputError("name", password, password), null);
    }
    for (const password of ["a".repeat(73), "한".repeat(25), "😀".repeat(19), "한".repeat(23) + "abcd"]) {
        assert.match(signupInputError("name", password, password), /72바이트/);
    }
    assert.match(signupInputError("name", "1234567", "1234567"), /8자/);
    assert.match(signupInputError("name", "password", "different"), /일치/);
});

test("nickname uses trimmed UTF-16 length", () => {
    for (const name of ["한".repeat(49), "한".repeat(50), "😀".repeat(25), " " + "😀".repeat(24) + "ab "]) {
        assert.equal(signupInputError(name, "password", "password"), null);
    }
    for (const name of ["", "  ", "한".repeat(51), "😀".repeat(25) + "a"]) {
        assert.match(signupInputError(name, "password", "password"), /닉네임/);
    }
});

test("optional funding text accepts exactly 500 code points regardless of UTF-16 width", () => {
    assert.equal(fundingMessageTooLong(""), false);
    assert.equal(fundingMessageTooLong(" ".repeat(500)), false);
    for (const unit of ["a", "한", "😀"]) {
        assert.equal(fundingMessageTooLong(unit.repeat(499)), false);
        assert.equal(fundingMessageTooLong(unit.repeat(500)), false);
        assert.equal(fundingMessageTooLong(unit.repeat(501)), true);
    }
    assert.equal(fundingMessageTooLong("a한😀".repeat(166) + "😀 "), false);
});

test("signup sends unmodified password and handles scoped API errors", async (t) => {
    const password = " password ";
    const request = { email: "test@example.test", nickname: "name", password };
    const cases = [
        [409, {}, {}, /이미 가입된 이메일/],
        [429, {}, { "Retry-After": "17" }, /17초/],
        [400, { code: "BAD_REQUEST", message: "이메일은 100자 이하여야 합니다." }, {}, /100자/],
    ];
    const fetch = t.mock.method(globalThis, "fetch", async () => new Response(null, { status: 201 }));
    await signup(request);
    assert.deepEqual(JSON.parse(fetch.mock.calls[0].arguments[1].body), request);
    for (const [status, body, headers, message] of cases) {
        fetch.mock.mockImplementation(async () => Response.json(body, { status, headers }));
        await assert.rejects(signup(request), message);
    }
});

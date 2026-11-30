export const EMAIL_CODE_POINT_LIMIT = 100;
export const FUNDING_MESSAGE_LIMIT = 500;

export function codePointLength(value: string): number {
    return Array.from(value).length;
}

export function signupInputError(nickname: string, password: string, confirmation: string): string | null {
    if (password !== confirmation) return "비밀번호가 일치하지 않습니다.";
    if (password.length < 8) return "비밀번호는 8자 이상 입력해 주세요.";
    if (new TextEncoder().encode(password).length > 72) return "비밀번호는 UTF-8 기준 72바이트 이하여야 합니다.";
    const trimmedNickname = nickname.trim();
    if (!trimmedNickname || trimmedNickname.length > 50) {
        return "닉네임은 공백을 제외한 입력값 기준 1~50자여야 합니다.";
    }
    return null;
}

export function fundingMessageTooLong(message: string): boolean {
    return codePointLength(message) > FUNDING_MESSAGE_LIMIT;
}

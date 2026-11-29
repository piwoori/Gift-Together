"use client";

import {
    createContext,
    useCallback,
    useContext,
    useEffect,
    useState,
    type ReactNode,
} from "react";
import {
    AUTH_CHANGE,
    getAuthSession,
    migrateAuthSession,
    getCurrentUserId,
    logout,
} from "@/lib/auth";

type AuthContextType = {
    userId: number | null;
    isLoggedIn: boolean;
    isReady: boolean;
    refreshAuth: () => void;
    signOut: () => Promise<void>;
    sessionId: string | null;
};

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
    const [userId, setUserId] = useState<number | null>(null);
    const [sessionId, setSessionId] = useState<string | null>(null);
    const [isReady, setIsReady] = useState(false);

    const refreshAuth = useCallback(() => {
        const session = getAuthSession();
        setSessionId(session?.id ?? null);
        setUserId(getCurrentUserId(session?.token ?? null));
        setIsReady(true);
    }, []);

    useEffect(() => {
        const sync = () => { void migrateAuthSession().then(refreshAuth, refreshAuth); };
        const timer = window.setTimeout(sync, 0);
        window.addEventListener("storage", sync);
        window.addEventListener(AUTH_CHANGE, refreshAuth);
        return () => {
            window.clearTimeout(timer);
            window.removeEventListener("storage", sync);
            window.removeEventListener(AUTH_CHANGE, refreshAuth);
        };
    }, [refreshAuth]);


    return (
        <AuthContext.Provider
            value={{
                userId,
                sessionId,
                isLoggedIn: userId !== null,
                isReady,
                refreshAuth,
                signOut: logout,
            }}
        >
            {children}
        </AuthContext.Provider>
    );
}

export function useAuth() {
    const context = useContext(AuthContext);

    if (!context) {
        throw new Error("useAuth must be used within AuthProvider");
    }

    return context;
}
/**
 * 6PIN Admin API client.
 *
 * The browser receives only a same-origin, HttpOnly session cookie.
 * Tinode root credentials, mail OAuth refresh tokens, and database credentials
 * must remain inside the server-side admin service.
 */

export type AdminRole =
  | "owner"
  | "super_admin"
  | "administrator"
  | "security_admin"
  | "moderator";

export interface AdminSession {
  adminId: string;
  displayName: string;
  role: AdminRole;
  mfaVerified: boolean;
  expiresAt: string;
  /** Short-lived synchronizer token held in memory only; never persist it. */
  csrfToken: string;
}


export interface AdminInviteInput {
  email: string;
  displayName: string;
  role: Exclude<AdminRole, "owner">;
}

export interface SupportTicketUpdate {
  status?: "open" | "pending" | "resolved" | "closed";
  priority?: "low" | "normal" | "high" | "urgent";
  assigneeId?: string | null;
  department?: "account_recovery" | "technical" | "security" | "general" | "reports";
  reason: string;
}

export interface TinodeHealth {
  configured: boolean;
  reachable: boolean;
  version?: string;
  checkedAt: string;
  capabilities: {
    accountStatus: boolean;
    reportIntake: boolean;
    privateMessageInspection: false;
    e2eeKeyAccess: false;
  };
}

export interface AdminApiProblem {
  code: string;
  message: string;
  requestId?: string;
}

export class AdminApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly requestId?: string;

  constructor(status: number, problem: AdminApiProblem) {
    super(problem.message || "The admin service could not complete this request.");
    this.name = "AdminApiError";
    this.status = status;
    this.code = problem.code || "UNKNOWN";
    this.requestId = problem.requestId;
  }
}

let csrfToken: string | undefined;

async function request<T>(
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const method = (init.method || "GET").toUpperCase();
  const headers = new Headers(init.headers);
  headers.set("Accept", "application/json");

  if (init.body && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (!["GET", "HEAD", "OPTIONS"].includes(method) && csrfToken) {
    headers.set("X-CSRF-Token", csrfToken);
  }

  const response = await fetch(`/api/admin${path}`, {
    ...init,
    method,
    headers,
    credentials: "same-origin",
    cache: "no-store",
    redirect: "error",
  });

  if (response.status === 204) return undefined as T;

  const body = await response.json().catch(() => null) as
    | (T & AdminApiProblem)
    | null;

  if (!response.ok) {
    const problem: AdminApiProblem = {
      code: body && "code" in body ? String(body.code) : "REQUEST_FAILED",
      message: body && "message" in body
        ? String(body.message)
        : "The admin service is unavailable or rejected the request.",
      requestId: body && "requestId" in body
        ? String(body.requestId)
        : undefined,
    };
    throw new AdminApiError(response.status, problem);
  }

  return body as T;
}

export const adminApi = {
  async getSession(): Promise<AdminSession | null> {
    try {
      const session = await request<AdminSession>("/session");
      csrfToken = session.csrfToken;
      return session;
    } catch (error) {
      if (error instanceof AdminApiError && error.status === 401) {
        csrfToken = undefined;
        return null;
      }
      throw error;
    }
  },

  signIn(input: { email: string; password: string }) {
    return request<{ mfaRequired: true; challengeId: string }>(
      "/auth/sign-in",
      { method: "POST", body: JSON.stringify(input) },
    );
  },

  verifyTotp(input: { challengeId: string; code: string }) {
    return request<AdminSession>("/auth/totp/verify", {
      method: "POST",
      body: JSON.stringify(input),
    }).then((session) => {
      csrfToken = session.csrfToken;
      return session;
    });
  },

  beginPasskeySignIn() {
    return request<{ challengeId: string; options: unknown }>(
      "/auth/passkey/options",
      { method: "POST", body: JSON.stringify({ purpose: "sign-in" }) },
    );
  },

  completePasskeySignIn(input: {
    challengeId: string;
    credential: unknown;
  }) {
    return request<AdminSession>("/auth/passkey/verify", {
      method: "POST",
      body: JSON.stringify(input),
    }).then((session) => {
      csrfToken = session.csrfToken;
      return session;
    });
  },

  signOut() {
    return request<void>("/session", { method: "DELETE" }).finally(() => {
      csrfToken = undefined;
    });
  },

  getOverview() {
    return request<unknown>("/overview");
  },

  listUsers(query = "") {
    const params = new URLSearchParams();
    if (query.trim()) params.set("q", query.trim());
    return request<unknown>(`/users?${params.toString()}`);
  },

  listSupportTickets(query = "") {
    const params = new URLSearchParams();
    if (query.trim()) params.set("q", query.trim());
    return request<unknown>(`/support/tickets?${params.toString()}`);
  },

  replyToSupportTicket(ticketId: string, message: string) {
    return request<unknown>(`/support/tickets/${encodeURIComponent(ticketId)}/replies`, {
      method: "POST",
      body: JSON.stringify({ message }),
    });
  },

  getAuditEvents() {
    return request<unknown>("/audit/events");
  },

  inviteAdmin(input: AdminInviteInput) {
    return request<{ invitationId: string; expiresAt: string }>("/admins/invitations", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  revokeAdmin(adminId: string, reason: string) {
    return request<void>(`/admins/${encodeURIComponent(adminId)}/revoke`, {
      method: "POST",
      body: JSON.stringify({ reason }),
    });
  },

  updateAdminRole(adminId: string, role: Exclude<AdminRole, "owner">, reason: string) {
    return request<void>(`/admins/${encodeURIComponent(adminId)}/role`, {
      method: "PATCH",
      body: JSON.stringify({ role, reason }),
    });
  },

  updateSupportTicket(ticketId: string, update: SupportTicketUpdate) {
    return request<unknown>(`/support/tickets/${encodeURIComponent(ticketId)}`, {
      method: "PATCH",
      body: JSON.stringify(update),
    });
  },

  getTinodeHealth(): Promise<TinodeHealth> {
    return request<TinodeHealth>("/integrations/tinode/health");
  },

  getGmailConnection() {
    return request<{ connected: boolean; mailbox: "6pinsupport@gmail.com"; lastSyncAt?: string }>(
      "/integrations/gmail/status",
    );
  },

  beginGmailConnection() {
    return request<{ authorizationUrl: string }>("/integrations/gmail/authorize", {
      method: "POST",
      body: JSON.stringify({}),
    });
  },

  getSecurityEvents() {
    return request<unknown>("/security/events");
  },

  requestMfaRecovery(adminId: string, reason: string) {
    return request<{ approvalId: string }>("/security/mfa-recovery", {
      method: "POST",
      body: JSON.stringify({ adminId, reason }),
    });
  },

};

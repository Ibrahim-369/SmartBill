export type ConnectionType = "DOMESTIC" | "COMMERCIAL" | "INDUSTRIAL";

export type User = {
  consumerNumber: string;
  fullName: string;
  meterNumber: string;
  connectionType: ConnectionType;
  loadKw: number;
};

export type RegisterForm = {
  fullName: string;
  consumerNumber: string;
  meterNumber: string;
  connectionType: ConnectionType;
  loadKw: number;
  password: string;
};

export type ChargeLine = { label: string; units: number; rate: number; charge: number };

export type Calculation = {
  category: ConnectionType;
  tariffName: string;
  units: number;
  energy: number;
  fixed: number;
  demand: number;
  tax: number;
  total: number;
  dutyPercent: number;
  avgPerUnit: number;
  marginalRate: number;
  saving10: number;
  dailyUnits: number;
  previousTotal: number | null;
  changePercent: number | null;
  lines: ChargeLine[];
};

export type Reading = { id: string; month: string; units: number; amount: number };

export class ApiError extends Error {
  status: number;
  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

async function send(path: string, options: RequestInit = {}): Promise<Response> {
  try {
    return await fetch(path, {
      credentials: "same-origin",
      ...options,
      headers: { "Content-Type": "application/json", ...(options.headers ?? {}) },
    });
  } catch (error) {
    if ((error as Error).name === "AbortError") throw error;
    throw new ApiError("Cannot reach the billing server. Check that the Java app is running.", 0);
  }
}

async function failure(response: Response): Promise<ApiError> {
  let message = `Request failed (${response.status})`;
  try {
    const data = (await response.json()) as { error?: string };
    if (data.error) message = data.error;
  } catch { /* the body was not JSON */ }
  return new ApiError(message, response.status);
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await send(path, options);
  if (!response.ok) throw await failure(response);
  return (await response.json()) as T;
}

async function requestText(path: string): Promise<string> {
  const response = await send(path);
  if (!response.ok) throw await failure(response);
  return response.text();
}

const body = (value: unknown) => JSON.stringify(value);

export const api = {
  me: () => request<User>("/api/auth/me"),
  login: (consumerNumber: string, password: string) =>
    request<User>("/api/auth/login", { method: "POST", body: body({ consumerNumber, password }) }),
  register: (form: RegisterForm) =>
    request<User>("/api/auth/register", { method: "POST", body: body(form) }),
  logout: () => request<{ ok: boolean }>("/api/auth/logout", { method: "POST", body: "{}" }),

  calculate: (units: number, month: string, signal?: AbortSignal) =>
    request<Calculation>("/api/billing/calculate", { method: "POST", body: body({ units, month }), signal }),
  readings: () => request<Reading[]>("/api/readings"),
  saveReading: (month: string, units: number) =>
    request<Reading>("/api/readings", { method: "POST", body: body({ month, units }) }),
  deleteReading: (month: string) =>
    request<{ deleted: boolean }>(`/api/readings?month=${encodeURIComponent(month)}`, { method: "DELETE" }),
  alerts: () => request<string[]>("/api/alerts"),
  summaryText: () => requestText("/api/summary"),
};

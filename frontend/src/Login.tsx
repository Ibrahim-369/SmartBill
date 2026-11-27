import { useState, type FormEvent } from "react";
import { api, ApiError, type ConnectionType, type User } from "./api";
import { Icon } from "./Icon";

type Mode = "signin" | "register";

const label = "block text-sm font-bold text-slate-700";
const hint = "mt-1.5 text-xs text-slate-500";

export default function Login({ onAuthed }: { onAuthed: (user: User) => void }) {
  const [mode, setMode] = useState<Mode>("signin");
  const [fullName, setFullName] = useState("");
  const [consumerNumber, setConsumerNumber] = useState("");
  const [meterNumber, setMeterNumber] = useState("");
  const [connectionType, setConnectionType] = useState<ConnectionType>("DOMESTIC");
  const [loadKw, setLoadKw] = useState("50");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const registering = mode === "register";

  function switchMode(next: Mode) {
    setMode(next);
    setError("");
    setPassword("");
    setConfirm("");
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    if (registering && password !== confirm) {
      setError("The two passwords do not match.");
      return;
    }
    setBusy(true);
    try {
      const user = registering
        ? await api.register({
            fullName,
            consumerNumber,
            meterNumber,
            connectionType,
            loadKw: connectionType === "INDUSTRIAL" ? Number(loadKw) : 0,
            password,
          })
        : await api.login(consumerNumber, password);
      onAuthed(user);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "Something went wrong. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  const brand = <div className="flex items-center gap-3">
    <span className="grid size-10 place-items-center rounded-xl bg-cyan-400 text-[#08213b]"><Icon name="bolt" className="size-6"/></span>
    <span><b className="block text-lg tracking-tight">My Electricity</b><small className="text-xs text-slate-400">Personal energy tracker</small></span>
  </div>;

  return <div className="grid min-h-screen bg-[#f4f7fb] text-slate-900 lg:grid-cols-[1.05fr_1fr]">
    <aside className="hidden flex-col justify-between bg-[#0b1d35] p-10 text-white lg:flex">
      {brand}
      <div>
        <h1 className="max-w-md text-4xl font-extrabold leading-tight tracking-tight">Your electricity bills, worked out and kept in one place.</h1>
        <ul className="mt-9 space-y-5 text-sm text-slate-300">
          <li className="flex items-start gap-3"><span className="grid size-9 shrink-0 place-items-center rounded-lg bg-white/10 text-cyan-300"><Icon name="calc" className="size-4"/></span>Bills for domestic, commercial and industrial connections, with every charge itemised.</li>
          <li className="flex items-start gap-3"><span className="grid size-9 shrink-0 place-items-center rounded-lg bg-white/10 text-cyan-300"><Icon name="chart" className="size-4"/></span>A month-by-month record of what you used and what you paid.</li>
          <li className="flex items-start gap-3"><span className="grid size-9 shrink-0 place-items-center rounded-lg bg-white/10 text-cyan-300"><Icon name="lock" className="size-4"/></span>Your account and readings stay on this computer.</li>
        </ul>
      </div>
      <p className="text-xs text-slate-400">Sign in with the consumer number printed on your electricity bill.</p>
    </aside>

    <main className="flex items-center justify-center p-5 sm:p-10">
      <div className="w-full max-w-md">
        <div className="mb-8 rounded-2xl bg-[#0b1d35] p-4 text-white lg:hidden">{brand}</div>

        <h2 className="text-2xl font-extrabold tracking-tight">{registering ? "Create your account" : "Sign in to your account"}</h2>
        <p className="mt-2 text-sm leading-6 text-slate-500">{registering ? "Use the details printed on your bill and meter." : "Enter your consumer number and password."}</p>

        <div className="mt-6 grid grid-cols-2 gap-1 rounded-xl bg-slate-200/70 p-1" role="group" aria-label="Sign in or create account">
          {(["signin", "register"] as Mode[]).map((item) => <button key={item} type="button" aria-pressed={mode === item} onClick={() => switchMode(item)} className={`min-h-11 rounded-lg text-sm font-bold focus-visible:outline-2 focus-visible:outline-cyan-600 ${mode === item ? "bg-white text-slate-900 shadow-sm" : "text-slate-500 hover:text-slate-900"}`}>{item === "signin" ? "Sign in" : "Create account"}</button>)}
        </div>

        <form onSubmit={submit} className="mt-6">
          {registering && <label className={`${label} mb-5`}>Full name
            <input className="field" value={fullName} onChange={(event) => setFullName(event.target.value)} autoComplete="name" required minLength={2} maxLength={60}/>
          </label>}

          <label className={label}>Consumer number
            <div className="relative"><input className="field pl-11 uppercase" value={consumerNumber} onChange={(event) => setConsumerNumber(event.target.value)} autoComplete="username" required minLength={4} maxLength={20} placeholder="e.g. TN1001" aria-describedby={registering ? "consumer-hint" : undefined}/><span className="pointer-events-none absolute left-4 top-5 text-slate-400"><Icon name="user" className="size-5"/></span></div>
          </label>
          {registering && <p id="consumer-hint" className={hint}>Printed on your electricity bill. 4 to 20 letters, digits, - or _.</p>}

          {registering && <>
            <label className={`${label} mt-5`}>Meter number
              <input className="field uppercase" value={meterNumber} onChange={(event) => setMeterNumber(event.target.value)} required minLength={4} maxLength={20} placeholder="e.g. MTR-2201" aria-describedby="meter-hint"/>
            </label>
            <p id="meter-hint" className={hint}>Printed on the front of your meter.</p>
            <label className={`${label} mt-5`}>Connection type
              <select className="field" value={connectionType} onChange={(event) => setConnectionType(event.target.value as ConnectionType)}>
                <option value="DOMESTIC">Domestic (home)</option>
                <option value="COMMERCIAL">Commercial (shop or office)</option>
                <option value="INDUSTRIAL">Industrial (factory or workshop)</option>
              </select>
            </label>
            {connectionType === "INDUSTRIAL" && <>
              <label className={`${label} mt-5`}>Sanctioned load (kW)
                <input className="field" type="number" min={1} max={100000} step="any" value={loadKw} onChange={(event) => setLoadKw(event.target.value)} required aria-describedby="load-hint"/>
              </label>
              <p id="load-hint" className={hint}>Used for the monthly demand charge. It is on your connection agreement.</p>
            </>}
          </>}

          <label className={`${label} mt-5`}>Password
            <div className="relative"><input className="field pl-11" type={showPassword ? "text" : "password"} value={password} onChange={(event) => setPassword(event.target.value)} autoComplete={registering ? "new-password" : "current-password"} required minLength={registering ? 8 : 1} maxLength={64} aria-describedby={registering ? "password-hint" : undefined}/><span className="pointer-events-none absolute left-4 top-5 text-slate-400"><Icon name="lock" className="size-5"/></span></div>
          </label>
          {registering && <p id="password-hint" className={hint}>At least 8 characters.</p>}

          {registering && <label className={`${label} mt-5`}>Confirm password
            <input className="field" type={showPassword ? "text" : "password"} value={confirm} onChange={(event) => setConfirm(event.target.value)} autoComplete="new-password" required/>
          </label>}

          <label className="mt-4 flex min-h-8 cursor-pointer items-center gap-2 text-sm text-slate-600">
            <input type="checkbox" checked={showPassword} onChange={(event) => setShowPassword(event.target.checked)} className="size-4 accent-cyan-600"/>Show password
          </label>

          {error && <p role="alert" className="mt-4 rounded-xl bg-red-50 p-3 text-sm font-semibold text-red-800">{error}</p>}

          <button type="submit" disabled={busy} className="mt-6 flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-[#0b2949] px-5 text-sm font-extrabold text-white hover:bg-[#123b66] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-cyan-600 disabled:opacity-60">
            {busy ? "Please wait…" : registering ? "Create account" : "Sign in"}
          </button>
        </form>

        <p className="mt-6 text-center text-sm text-slate-500">
          {registering ? "Already registered?" : "New here?"}{" "}
          <button type="button" onClick={() => switchMode(registering ? "signin" : "register")} className="font-bold text-cyan-700 hover:underline focus-visible:outline-2 focus-visible:outline-cyan-600">{registering ? "Sign in" : "Create an account"}</button>
        </p>
      </div>
    </main>
  </div>;
}

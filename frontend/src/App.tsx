import { useEffect, useMemo, useState } from "react";
import { api, ApiError, type Calculation, type Reading, type User } from "./api";
import { Icon, type IconName } from "./Icon";
import Login from "./Login";

type View = "Overview" | "Calculator" | "Monthly report";

const money = (value: number) => new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 0 }).format(value);
const number = (value: number) => new Intl.NumberFormat("en-IN", { maximumFractionDigits: 1 }).format(value);
const monthLabel = (value: string, short = false) => new Date(`${value}-02T00:00:00`).toLocaleDateString("en-US", { month: short ? "short" : "long", year: short ? undefined : "numeric" });
const typeLabel = (value: string) => value.charAt(0) + value.slice(1).toLowerCase();

function Metric({ label, value, helper, icon, tone }: { label: string; value: string; helper: string; icon: IconName; tone: string }) {
  return <article className="rounded-2xl border border-slate-200 bg-white p-5 shadow-[0_1px_3px_rgba(15,23,42,.04)]">
    <div className="flex items-start justify-between gap-4"><div><p className="text-sm font-semibold text-slate-500">{label}</p><p className="mt-2 text-2xl font-extrabold tracking-tight text-slate-900">{value}</p></div><span className={`grid size-11 shrink-0 place-items-center rounded-xl ${tone}`}><Icon name={icon}/></span></div>
    <p className="mt-4 text-sm text-slate-500">{helper}</p>
  </article>;
}

/** Decides whether to show the sign-in page or the dashboard. */
export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(true);

  useEffect(() => {
    api.me().then(setUser).catch(() => setUser(null)).finally(() => setChecking(false));
  }, []);

  async function signOut() {
    try { await api.logout(); } catch { /* the session is dropped on this side either way */ }
    setUser(null);
  }

  if (checking) return <div role="status" className="grid min-h-screen place-items-center bg-[#f4f7fb] text-sm font-semibold text-slate-500">Loading…</div>;
  if (!user) return <Login onAuthed={setUser}/>;
  return <Dashboard key={user.consumerNumber} user={user} onSignOut={signOut}/>;
}

function Dashboard({ user, onSignOut }: { user: User; onSignOut: () => void }) {
  const now = new Date();
  const defaultMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
  const [view, setView] = useState<View>("Overview");
  const [units, setUnits] = useState(250);
  const [month, setMonth] = useState(defaultMonth);
  const [notice, setNotice] = useState("");
  const [problem, setProblem] = useState("");
  const [online, setOnline] = useState(true);
  const [loaded, setLoaded] = useState(false);
  const [readings, setReadings] = useState<Reading[]>([]);
  const [alerts, setAlerts] = useState<string[]>([]);
  const [result, setResult] = useState<Calculation | null>(null);
  const sorted = useMemo(() => [...readings].sort((a, b) => a.month.localeCompare(b.month)), [readings]);
  const latest = sorted[sorted.length - 1];
  const average = readings.length ? readings.reduce((sum, item) => sum + item.units, 0) / readings.length : 0;
  const totalCost = readings.reduce((sum, item) => sum + item.amount, 0);
  const highest = readings.reduce<Reading | undefined>((max, item) => !max || item.units > max.units ? item : max, undefined);

  function fail(error: unknown) {
    if (error instanceof ApiError) {
      if (error.status === 401) { onSignOut(); return; }
      setOnline(error.status !== 0);
      setProblem(error.message);
    } else {
      setProblem("Something went wrong. Please try again.");
    }
  }

  useEffect(() => {
    let cancelled = false;
    Promise.all([api.readings(), api.alerts()])
      .then(([list, messages]) => { if (!cancelled) { setReadings(list); setAlerts(messages); setOnline(true); } })
      .catch((error) => { if (!cancelled) fail(error); })
      .finally(() => { if (!cancelled) setLoaded(true); });
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    const timer = window.setTimeout(async () => {
      try {
        setResult(await api.calculate(units, month, controller.signal));
        setOnline(true);
        setProblem("");
      } catch (error) {
        if ((error as Error).name !== "AbortError") fail(error);
      }
    }, 180);
    return () => { controller.abort(); window.clearTimeout(timer); };
  }, [units, month]);

  async function saveMonth() {
    if (!month || units < 0) return;
    try {
      const saved = await api.saveReading(month, units);
      setReadings((current) => [...current.filter((item) => item.month !== saved.month), saved]);
      setNotice(`${monthLabel(month)} saved to your monthly report.`);
      setProblem("");
      api.alerts().then(setAlerts).catch(() => undefined);
    } catch (error) {
      setNotice("");
      fail(error);
    }
  }

  async function removeReading(item: Reading) {
    if (!window.confirm(`Delete the ${monthLabel(item.month)} reading?`)) return;
    try {
      await api.deleteReading(item.month);
      setReadings((current) => current.filter((reading) => reading.id !== item.id));
    } catch (error) {
      fail(error);
    }
  }

  function download(content: string, type: string, filename: string) {
    const link = document.createElement("a");
    link.href = URL.createObjectURL(new Blob([content], { type }));
    link.download = filename;
    link.click();
    URL.revokeObjectURL(link.href);
  }

  function exportReport() {
    const rows = [["Month", "Consumption (kWh)", "Estimated bill (INR)"], ...sorted.map((item) => [monthLabel(item.month), item.units, item.amount])];
    const csv = rows.map((row) => row.map((cell) => `"${String(cell).replace(/"/g, '""')}"`).join(",")).join("\n");
    download(csv, "text/csv", "my-electricity-consumption-report.csv");
  }

  async function exportDetailedReport() {
    try {
      download(await api.summaryText(), "text/plain", "my-electricity-summary.txt");
    } catch (error) {
      fail(error);
    }
  }

  const nav: { label: View; icon: IconName }[] = [
    { label: "Overview", icon: "home" },
    { label: "Calculator", icon: "calc" },
    { label: "Monthly report", icon: "chart" },
  ];
  const connection = typeLabel(user.connectionType);

  return <div className="min-h-screen bg-[#f4f7fb] text-slate-900">
    <header className="border-b border-slate-200 bg-[#0b1d35] text-white">
      <div className="mx-auto flex max-w-7xl items-center justify-between gap-4 px-4 py-4 sm:px-7">
        <button onClick={() => setView("Overview")} className="flex min-h-11 items-center gap-3 rounded-lg text-left focus-visible:outline-2 focus-visible:outline-cyan-300">
          <span className="grid size-10 place-items-center rounded-xl bg-cyan-400 text-[#08213b]"><Icon name="bolt" className="size-6"/></span>
          <span><b className="block text-lg tracking-tight">My Electricity</b><small className="text-xs text-slate-300">Personal energy tracker</small></span>
        </button>
        <div className="flex items-center gap-3">
          <span className={`hidden items-center gap-2 rounded-full px-3 py-2 text-xs font-bold md:inline-flex ${online ? "bg-emerald-400/15 text-emerald-200" : "bg-amber-300/15 text-amber-200"}`}><i className={`size-2 rounded-full ${online ? "bg-emerald-400" : "bg-amber-300"}`}/>{online ? "Java API" : "Offline"}</span>
          <div className="hidden text-right sm:block"><b className="block text-sm">{user.fullName}</b><small className="text-xs text-slate-300">Consumer no. {user.consumerNumber}</small></div>
          <button onClick={onSignOut} className="flex min-h-11 items-center gap-2 rounded-lg border border-white/20 px-3 text-sm font-bold hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-cyan-300"><Icon name="logout" className="size-4"/>Sign out</button>
        </div>
      </div>
    </header>
    <nav className="border-b border-slate-200 bg-white" aria-label="Main navigation">
      <div className="mx-auto flex max-w-7xl overflow-x-auto px-2 sm:px-5">{nav.map((item) => <button key={item.label} onClick={() => setView(item.label)} aria-current={view === item.label ? "page" : undefined} className={`flex min-h-14 shrink-0 items-center gap-2 border-b-2 px-4 text-sm font-bold focus-visible:outline-2 focus-visible:outline-cyan-600 ${view === item.label ? "border-cyan-600 text-cyan-700" : "border-transparent text-slate-500 hover:text-slate-900"}`}><Icon name={item.icon} className="size-4"/>{item.label}</button>)}</div>
    </nav>

    <main className="mx-auto max-w-7xl p-4 sm:p-7">
      {view === "Overview" && <div className="space-y-6">
        <section className="overflow-hidden rounded-3xl bg-[#102b4c] p-6 text-white sm:p-8">
          <div className="flex flex-col justify-between gap-8 md:flex-row md:items-center">
            <div><p className="text-sm font-bold uppercase tracking-[.18em] text-cyan-300">{connection} connection, meter {user.meterNumber}</p><h1 className="mt-3 max-w-xl text-3xl font-extrabold tracking-tight sm:text-4xl">Understand your usage. Keep your bills under control.</h1><p className="mt-4 max-w-xl text-sm leading-6 text-slate-300">Calculate your {connection.toLowerCase()} electricity bill and keep a simple month-by-month consumption history in your account.</p></div>
            <div className="min-w-60 rounded-2xl bg-white/8 p-5"><p className="text-sm text-slate-300">Latest recorded month</p><p className="mt-2 text-3xl font-extrabold text-cyan-300">{latest ? `${number(latest.units)} kWh` : "No data"}</p><p className="mt-2 text-sm font-semibold">{latest ? monthLabel(latest.month) : "Add your first reading"}</p></div>
          </div>
        </section>
        {alerts.length > 0 && <section role="status" className="flex gap-3 rounded-2xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900"><Icon name="alert" className="mt-0.5 size-5 shrink-0"/><div className="space-y-1">{alerts.map((message) => <p key={message}>{message}</p>)}</div></section>}
        {problem && <p role="alert" className="rounded-2xl bg-red-50 p-4 text-sm font-semibold text-red-800">{problem}</p>}
        <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4" aria-label="Personal energy summary">
          <Metric label="Latest usage" value={`${number(latest?.units || 0)} kWh`} helper={latest ? monthLabel(latest.month) : "No readings yet"} icon="meter" tone="bg-cyan-50 text-cyan-700"/>
          <Metric label="Monthly average" value={`${number(average)} kWh`} helper={`Across ${readings.length} saved months`} icon="chart" tone="bg-blue-50 text-blue-700"/>
          <Metric label="Total estimated cost" value={money(totalCost)} helper="For all saved readings" icon="calc" tone="bg-emerald-50 text-emerald-700"/>
          <Metric label="Highest usage" value={`${number(highest?.units || 0)} kWh`} helper={highest ? monthLabel(highest.month) : "No readings yet"} icon="bolt" tone="bg-amber-50 text-amber-700"/>
        </section>
        <ConsumptionChart readings={sorted}/>
        <section className="grid gap-4 sm:grid-cols-2">
          <button onClick={() => setView("Calculator")} className="flex min-h-20 items-center justify-between rounded-2xl bg-cyan-500 px-5 text-left font-extrabold text-[#08213b] hover:bg-cyan-400 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-cyan-700"><span><small className="block text-xs font-bold uppercase tracking-wider">Quick action</small>Calculate this month’s bill</span><Icon name="plus" className="size-6"/></button>
          <button onClick={() => setView("Monthly report")} className="flex min-h-20 items-center justify-between rounded-2xl border border-slate-200 bg-white px-5 text-left font-extrabold text-slate-900 hover:bg-slate-50 focus-visible:outline-2 focus-visible:outline-cyan-700"><span><small className="block text-xs font-bold uppercase tracking-wider text-slate-500">Your history</small>View monthly report</span><Icon name="chart" className="size-6 text-cyan-700"/></button>
        </section>
      </div>}

      {view === "Calculator" && <div className="grid gap-6 lg:grid-cols-[1fr_.9fr]">
        <section className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-7">
          <p className="text-sm font-bold uppercase tracking-widest text-cyan-700">{connection} tariff</p><h1 className="mt-2 text-2xl font-extrabold">Calculate monthly bill</h1><p className="mt-2 text-sm leading-6 text-slate-500">Enter the units shown on your monthly bill or subtract your previous meter reading from the current reading.</p>
          <label className="mt-7 block text-sm font-bold text-slate-700">Billing month<input type="month" value={month} onChange={(event) => setMonth(event.target.value)} className="field"/></label>
          <label className="mt-5 block text-sm font-bold text-slate-700">Electricity consumed (kWh)<div className="relative"><input min="0" max="100000" type="number" value={units} onChange={(event) => setUnits(Math.max(0, Number(event.target.value)))} className="field pr-16 text-xl font-extrabold"/><span className="pointer-events-none absolute right-4 top-5 text-sm font-bold text-slate-500">kWh</span></div></label>
          <div className="mt-5 rounded-xl bg-slate-50 p-4 text-sm text-slate-600"><b className="block text-slate-900">How to find your usage</b><p className="mt-1 leading-6">Current meter reading − previous meter reading = units consumed.</p>{user.connectionType === "INDUSTRIAL" && <p className="mt-2 leading-6">Your sanctioned load of {number(user.loadKw)} kW sets the monthly demand charge.</p>}</div>
          <button onClick={saveMonth} className="mt-6 flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-[#0b2949] px-5 text-sm font-extrabold text-white hover:bg-[#123b66] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-cyan-600"><Icon name="calendar" className="size-4"/>Save to monthly report</button>
          {notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm font-semibold text-emerald-800">{notice}</p>}
          <p className="mt-4 text-xs leading-5 text-slate-500">Your readings are saved to your account on this computer. Nobody else can see them.</p>
        </section>
        <BillBreakdown units={units} result={result} user={user} online={online} problem={problem}/>
      </div>}

      {view === "Monthly report" && <div className="space-y-6">
        <section className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 sm:flex-row sm:items-center sm:justify-between sm:p-6">
          <div><p className="text-sm font-bold uppercase tracking-widest text-cyan-700">Personal report</p><h1 className="mt-1 text-2xl font-extrabold">Monthly consumption</h1><p className="mt-2 text-sm text-slate-500">A history of the readings saved to your account.</p></div>
          <div className="flex flex-col gap-3 sm:flex-row">
            <button onClick={exportDetailedReport} disabled={!readings.length} className="flex min-h-12 items-center justify-center gap-2 rounded-xl border border-slate-300 bg-white px-5 text-sm font-extrabold text-slate-900 hover:bg-slate-50 disabled:opacity-50"><Icon name="download" className="size-4"/>Detailed report (.txt)</button>
            <button onClick={exportReport} disabled={!readings.length} className="flex min-h-12 items-center justify-center gap-2 rounded-xl bg-[#0b2949] px-5 text-sm font-extrabold text-white disabled:opacity-50"><Icon name="download" className="size-4"/>Download CSV</button>
          </div>
        </section>
        <ConsumptionChart readings={sorted}/>
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white"><div className="border-b border-slate-200 px-5 py-4"><h2 className="text-lg font-extrabold">Saved readings</h2></div><div className="overflow-x-auto"><table className="w-full min-w-[620px] text-left text-sm"><thead className="bg-slate-50 text-xs uppercase tracking-wider text-slate-500"><tr><th className="px-5 py-4">Month</th><th className="px-5 py-4">Consumption</th><th className="px-5 py-4">Estimated bill</th><th className="px-5 py-4">Compared to average</th><th className="px-5 py-4 text-right">Action</th></tr></thead><tbody className="divide-y divide-slate-100">{[...sorted].reverse().map((item) => <tr key={item.id} className="hover:bg-slate-50"><td className="px-5 py-4 font-bold">{monthLabel(item.month)}</td><td className="px-5 py-4">{number(item.units)} kWh</td><td className="px-5 py-4 font-bold">{money(item.amount)}</td><td className={`px-5 py-4 font-semibold ${item.units <= average ? "text-emerald-700" : "text-amber-700"}`}>{item.units <= average ? "Below" : "Above"} average</td><td className="px-5 py-3 text-right"><button aria-label={`Delete ${monthLabel(item.month)} reading`} onClick={() => removeReading(item)} className="grid size-11 place-items-center rounded-lg text-slate-500 hover:bg-red-50 hover:text-red-700 focus-visible:outline-2 focus-visible:outline-red-600"><Icon name="trash" className="size-4"/></button></td></tr>)}{!readings.length && <tr><td colSpan={5} className="px-5 py-12 text-center text-slate-500">{loaded ? "No readings saved. Use the calculator to add your first month." : "Loading your readings…"}</td></tr>}</tbody></table></div></section>
      </div>}
    </main>
  </div>;
}

function ConsumptionChart({ readings }: { readings: Reading[] }) {
  const visible = readings.slice(-12);
  const max = Math.max(...visible.map((item) => item.units), 1);
  return <section className="rounded-2xl border border-slate-200 bg-white p-5 sm:p-6">
    <div><h2 className="text-lg font-extrabold">Consumption trend</h2><p className="mt-1 text-sm text-slate-500">Your last {visible.length || 0} saved months in kWh</p></div>
    {visible.length ? <div className="mt-7 flex h-64 items-end gap-2 sm:gap-4" role="img" aria-label="Bar chart of monthly electricity consumption">{visible.map((item) => <div key={item.id} className="flex h-full min-w-0 flex-1 flex-col justify-end gap-2"><span className="text-center text-xs font-bold text-slate-600">{number(item.units)}</span><div title={`${monthLabel(item.month)}: ${item.units} kWh`} className="mx-auto w-full max-w-12 rounded-t-md bg-cyan-500" style={{ height: `${Math.max((item.units / max) * 180, 8)}px` }}/><span className="truncate text-center text-xs font-semibold text-slate-500">{monthLabel(item.month, true)}</span></div>)}</div> : <div className="mt-6 grid min-h-48 place-items-center rounded-xl border border-dashed border-slate-300 text-sm text-slate-500">Your chart will appear after you save a reading.</div>}
  </section>;
}

function BillBreakdown({ units, result, user, online, problem }: { units: number; result: Calculation | null; user: User; online: boolean; problem: string }) {
  const rupees = (value: number) => `₹${value.toFixed(2)}`;
  return <aside className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
    <div className="bg-[#102b4c] p-6 text-white"><div className="flex items-start justify-between"><div><p className="text-sm text-slate-300">Estimated monthly bill</p><p className="mt-2 text-4xl font-extrabold text-cyan-300">{result ? money(result.total) : "—"}</p><span className={`mt-3 inline-flex rounded-full px-2.5 py-1 text-xs font-bold ${online ? "bg-emerald-400/15 text-emerald-200" : "bg-amber-300/15 text-amber-200"}`}>{online ? "Java API" : "Offline"}</span></div><Icon name="bolt" className="size-9 text-amber-300"/></div><div className="mt-5 flex justify-between border-t border-white/15 pt-4 text-sm"><span>{typeLabel(user.connectionType)} usage</span><b>{number(units)} kWh</b></div></div>
    <div className="p-6"><h2 className="font-extrabold">Charge breakdown</h2>
      {problem && <p role="alert" className="mt-4 rounded-xl bg-red-50 p-3 text-sm font-semibold text-red-800">{problem}</p>}
      {result && <>
        <div className="mt-5 space-y-4 text-sm">
          {result.lines.map((line, index) => <div key={index} className="flex justify-between gap-4"><span className="text-slate-500">{number(line.units)} units × ₹{line.rate.toFixed(2)}</span><b>{money(line.charge)}</b></div>)}
          {result.fixed > 0 && <div className="flex justify-between"><span className="text-slate-500">Fixed charge</span><b>{money(result.fixed)}</b></div>}
          {result.demand > 0 && <div className="flex justify-between"><span className="text-slate-500">Demand charge ({number(user.loadKw)} kW)</span><b>{money(result.demand)}</b></div>}
          <div className="flex justify-between"><span className="text-slate-500">Electricity tax ({result.dutyPercent}%)</span><b>{money(result.tax)}</b></div>
        </div>
        <div className="mt-6 flex justify-between border-t border-slate-200 pt-5"><span className="font-extrabold">Amount payable</span><b className="text-xl text-cyan-700">{money(result.total)}</b></div>
        <dl className="mt-6 space-y-3 rounded-xl bg-slate-50 p-4 text-sm">
          <div className="flex justify-between gap-4"><dt className="text-slate-500">Average cost per unit</dt><dd className="font-bold">{rupees(result.avgPerUnit)}</dd></div>
          <div className="flex justify-between gap-4"><dt className="text-slate-500">Your next unit costs</dt><dd className="font-bold">{rupees(result.marginalRate)}</dd></div>
          <div className="flex justify-between gap-4"><dt className="text-slate-500">Using 10% less would save</dt><dd className="font-bold text-emerald-700">{money(result.saving10)}</dd></div>
          <div className="flex justify-between gap-4"><dt className="text-slate-500">Units per day</dt><dd className="font-bold">{number(result.dailyUnits)}</dd></div>
          {result.changePercent !== null && result.previousTotal !== null && <div className="flex justify-between gap-4"><dt className="text-slate-500">Compared with last month</dt><dd className={`font-bold ${result.changePercent > 0 ? "text-amber-700" : "text-emerald-700"}`}>{result.changePercent > 0 ? "+" : ""}{result.changePercent.toFixed(1)}% (was {money(result.previousTotal)})</dd></div>}
        </dl>
      </>}
      <p className="mt-5 rounded-xl bg-amber-50 p-3 text-xs leading-5 text-amber-900">Estimate uses sample {typeLabel(user.connectionType).toLowerCase()} tariff rates from the Java tariff classes. Replace them with your provider’s approved rates for exact billing.</p>
    </div>
  </aside>;
}

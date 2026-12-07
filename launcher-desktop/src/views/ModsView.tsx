import { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  Boxes,
  Check,
  ChevronLeft,
  ChevronRight,
  Download,
  ExternalLink,
  Globe,
  Loader2,
  Plus,
  RefreshCw,
  ScanSearch,
  Search,
  ShieldCheck,
  Upload
} from 'lucide-react';

/* Mods: one full-width pane holding the installed JAR list (with the drag-and-
   drop target and the compatibility report) or the Modrinth 1.8.9 Forge
   browser. The pack editor that used to sit on the left is gone: a pack is
   saved from the profile it belongs to, not from a form in this view. */

type Mod = {
  file: string;
  name: string;
  title?: string;
  version?: string;
  author?: string;
  enabled: boolean;
  size?: number;
  metadataStatus?: string;
  records?: { id: string; minecraft?: string }[];
};

type ModrinthHit = {
  id: string;
  slug: string;
  title: string;
  description: string;
  author: string;
  iconUrl?: string;
  downloads: number;
  categories?: string[];
  pageUrl?: string;
};

type ModrinthDependency = {
  projectId: string;
  versionId?: string | null;
  title: string;
  slug?: string;
};

type ModrinthSearchResult = {
  ok: boolean;
  hits: ModrinthHit[];
  totalHits: number;
  offset?: number;
  limit?: number;
  message?: string;
};

type ModrinthInstallResult = {
  ok: boolean;
  alreadyInstalled?: boolean;
  installed?: string;
  requiredDependencies?: ModrinthDependency[];
  message?: string;
} | null;

type Props = {
  mods: {
    dir: string;
    mods: Mod[];
    compatibility?: {
      errors: number;
      warnings: number;
      checked: number;
      unknown: number;
      issues: { kind: string; severity: string; message: string; files: string[] }[];
      limitation: string;
    };
  };
  busy: boolean;
  onAdd: () => void;
  onAddFiles?: (paths: string[]) => void;
  filePathFor?: (file: File) => string;
  onToggle: (file: string) => void;
  onRemove: (file: string) => void;
  onCheck?: () => void;
  onSearchModrinth?: (payload: { query: string; sort: string; offset: number; limit: number }) => Promise<ModrinthSearchResult>;
  onInstallModrinth?: (payload: { projectId: string; versionId?: string }) => Promise<ModrinthInstallResult>;
  onOpenUrl?: (url: string) => void;
  loader: string;
};

const PAGE_SIZE = 8;
const MODRINTH_PAGE_SIZE = 10;

function formatSize(bytes?: number) {
  if (!bytes) {
    return '—';
  }
  return bytes > 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.round(bytes / 1024)} KB`;
}

function formatDownloads(count?: number) {
  if (!count) return '0';
  if (count >= 1_000_000) return `${(count / 1_000_000).toFixed(1)}M`;
  if (count >= 1_000) return `${(count / 1_000).toFixed(1)}K`;
  return String(count);
}

export default function ModsView({
  mods,
  busy,
  onAdd,
  onAddFiles,
  filePathFor,
  onToggle,
  onRemove,
  onCheck,
  onSearchModrinth,
  onInstallModrinth,
  onOpenUrl,
  loader
}: Props) {
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(1);
  const [dragging, setDragging] = useState(false);

  const [mode, setMode] = useState<'installed' | 'modrinth'>('installed');
  const [mrQuery, setMrQuery] = useState('');
  const [mrSubmitted, setMrSubmitted] = useState('');
  const [mrSort, setMrSort] = useState<'relevance' | 'downloads' | 'updated'>('downloads');
  const [mrPage, setMrPage] = useState(1);
  const [mrLoading, setMrLoading] = useState(false);
  const [mrError, setMrError] = useState('');
  const [mrHits, setMrHits] = useState<ModrinthHit[]>([]);
  const [mrTotal, setMrTotal] = useState(0);
  const [installingId, setInstallingId] = useState<string | null>(null);
  const [installedIds, setInstalledIds] = useState<Record<string, string>>({});
  const [depNotice, setDepNotice] = useState<{ modTitle: string; dependencies: ModrinthDependency[] } | null>(null);
  const searchSerial = useRef(0);

  const list = mods.mods ?? [];
  const enabled = list.filter((mod) => mod.enabled);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    if (!needle) {
      return list;
    }
    return list.filter((mod) => `${mod.title ?? ''} ${mod.name} ${mod.author ?? ''}`.toLowerCase().includes(needle));
  }, [list, query]);

  const pages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const current = Math.min(page, pages);
  const slice = filtered.slice((current - 1) * PAGE_SIZE, current * PAGE_SIZE);

  const mrPages = Math.max(1, Math.ceil(mrTotal / MODRINTH_PAGE_SIZE));

  const installedNames = useMemo(() => {
    const set = new Set<string>();
    for (const mod of list) {
      set.add(mod.name.toLowerCase());
      if (mod.title) set.add(mod.title.toLowerCase());
      for (const rec of mod.records ?? []) {
        if (rec.id) set.add(rec.id.toLowerCase());
      }
    }
    return set;
  }, [list]);

  async function loadModrinth(searchText: string, sort: string, targetPage: number) {
    if (!onSearchModrinth) return;
    const serial = ++searchSerial.current;
    setMrLoading(true);
    setMrError('');
    try {
      const result = await onSearchModrinth({
        query: searchText,
        sort,
        offset: (targetPage - 1) * MODRINTH_PAGE_SIZE,
        limit: MODRINTH_PAGE_SIZE
      });
      if (serial !== searchSerial.current) return;
      if (!result?.ok) {
        setMrError(result?.message || 'Could not reach Modrinth.');
        setMrHits([]);
        setMrTotal(0);
        return;
      }
      setMrHits(result.hits ?? []);
      setMrTotal(result.totalHits ?? 0);
    } catch (error) {
      if (serial !== searchSerial.current) return;
      setMrError(String((error as Error)?.message ?? error));
      setMrHits([]);
      setMrTotal(0);
    } finally {
      if (serial === searchSerial.current) setMrLoading(false);
    }
  }

  useEffect(() => {
    if (mode !== 'modrinth' || !onSearchModrinth) return;
    void loadModrinth(mrSubmitted, mrSort, mrPage);
  }, [mode, mrSubmitted, mrSort, mrPage, loader]);

  async function handleInstall(hit: { id: string; title: string }, versionId?: string) {
    if (!onInstallModrinth || busy || installingId) return;
    setInstallingId(hit.id);
    try {
      const result = await onInstallModrinth({ projectId: hit.id, ...(versionId ? { versionId } : {}) });
      if (result?.ok) {
        setInstalledIds((prev) => ({ ...prev, [hit.id]: result.installed ?? 'installed' }));
        if (result.requiredDependencies?.length) {
          setDepNotice({ modTitle: hit.title, dependencies: result.requiredDependencies });
        } else {
          setDepNotice(null);
        }
      }
    } finally {
      setInstallingId(null);
    }
  }

  function handleDragOver(event: React.DragEvent) {
    if (!onAddFiles || busy) return;
    event.preventDefault();
    if (!dragging) setDragging(true);
  }

  function handleDragLeave(event: React.DragEvent) {
    if (!event.currentTarget.contains(event.relatedTarget as Node | null)) {
      setDragging(false);
    }
  }

  function handleDrop(event: React.DragEvent) {
    event.preventDefault();
    setDragging(false);
    if (!onAddFiles || busy) return;
    const files = Array.from(event.dataTransfer?.files ?? []);
    const paths = files
      .map((file) => (filePathFor ? filePathFor(file) : (file as File & { path?: string }).path ?? ''))
      .filter((entry) => entry && entry.toLowerCase().endsWith('.jar'));
    if (paths.length) {
      onAddFiles(paths);
    }
  }

  return (
    <div className="flex h-full min-h-0 flex-col overflow-hidden pb-6 pr-6">
      <section
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
        className="relative flex min-h-[300px] min-w-0 flex-1 flex-col overflow-hidden min-[1000px]:min-h-0"
      >
        {dragging ? (
          <div className="pointer-events-none absolute inset-0 z-30 grid place-items-center rounded-card border-2 border-dashed border-accent bg-canvas/85 backdrop-blur-md">
            <div className="flex flex-col items-center gap-2 text-center">
              <span className="grid h-14 w-14 place-items-center rounded-2xl border border-accent/40 bg-accent-soft text-accent">
                <Upload size={24} aria-hidden="true" />
              </span>
              <p className="text-[15px] font-semibold text-ink">Drop .jar files to install</p>
              <p className="text-[12px] text-ink-3">Mods are copied into the active profile&apos;s mods folder.</p>
            </div>
          </div>
        ) : null}

        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div role="tablist" aria-label="Mod source" className="inline-flex items-center gap-1 rounded-xl border border-line bg-surface p-1">
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'installed'}
              onClick={() => setMode('installed')}
              className={`inline-flex h-8 items-center gap-1.5 rounded-lg px-3.5 text-[12px] font-medium transition ${
                mode === 'installed'
                  ? 'bg-accent-soft text-ink ring-1 ring-accent/35'
                  : 'text-ink-2 hover:text-ink'
              }`}
            >
              <Boxes size={13.5} aria-hidden="true" />
              Installed
              <span className="rounded-md bg-black/25 px-1.5 py-0.5 text-[10.5px] tabular-nums text-ink-2">{list.length}</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'modrinth'}
              disabled={!onSearchModrinth}
              onClick={() => setMode('modrinth')}
              className={`inline-flex h-8 items-center gap-1.5 rounded-lg px-3.5 text-[12px] font-medium transition disabled:opacity-40 ${
                mode === 'modrinth'
                  ? 'bg-accent-soft text-ink ring-1 ring-accent/35'
                  : 'text-ink-2 hover:text-ink'
              }`}
            >
              <Globe size={13.5} aria-hidden="true" />
              Browse Modrinth
              <span className="rounded-md border border-emerald-400/25 bg-emerald-400/10 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-200">
                1.8.9
              </span>
            </button>
          </div>
        </div>

        {mode === 'installed' ? (
          <>
            <div className="mb-3 flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={busy || !onCheck}
                onClick={onCheck}
                className="inline-flex h-9 items-center gap-2 rounded-control border border-line bg-elevated px-3 text-[12px] font-medium text-ink transition hover:border-white/15 hover:bg-hover active:scale-[0.98] disabled:opacity-40"
              >
                <ScanSearch size={14} className="text-accent-text" aria-hidden="true" />
                Check compatibility
              </button>
              <div className="relative ml-auto w-full max-w-[16rem]">
                <Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-ink-3" />
                <input
                  value={query}
                  onChange={(event) => {
                    setQuery(event.target.value);
                    setPage(1);
                  }}
                  placeholder="Search mods..."
                  className="h-9 w-full rounded-[10px] border border-line bg-surface pl-9 pr-3 text-[13px] text-ink outline-none placeholder:text-placeholder transition focus:border-accent/60"
                />
              </div>
              <button
                type="button"
                onClick={onAdd}
                disabled={busy}
                className="inline-flex h-9 items-center gap-1.5 rounded-[10px] bg-accent px-3.5 text-[12.5px] font-semibold text-[#09090b] transition hover:brightness-105 active:scale-[0.98] disabled:opacity-60"
              >
                <Plus size={14} strokeWidth={2.2} />
                Add mods
              </button>
            </div>

            {mods.compatibility ? (
              <section
                aria-label="Mod compatibility report"
                className="mb-3 max-h-56 flex-none overflow-auto rounded-control border border-line bg-surface p-4"
              >
                <h2 className="flex items-center gap-2 text-[13px] font-semibold text-ink">
                  <ShieldCheck size={15} className={mods.compatibility.errors ? 'text-rose-300' : 'text-emerald-300'} aria-hidden="true" />
                  {mods.compatibility.errors
                    ? `${mods.compatibility.errors} declared conflicts or changed files`
                    : 'No declared conflicts found'}
                </h2>
                <p className="mt-1 text-[11px] text-ink-3">
                  {mods.compatibility.checked} enabled JARs · {mods.compatibility.warnings} warnings · {mods.compatibility.unknown} incomplete checks
                </p>
                <ul className="mt-2 space-y-2">
                  {mods.compatibility.issues.map((issue, index) => (
                    <li
                      key={`${issue.kind}-${index}`}
                      className={`break-words text-[11.5px] leading-relaxed ${
                        issue.severity === 'error' ? 'text-rose-300' : 'text-amber-200'
                      }`}
                    >
                      <span className="font-medium">{issue.severity === 'error' ? 'Needs attention: ' : 'Warning: '}</span>
                      {issue.message}
                    </li>
                  ))}
                </ul>
                <p className="mt-3 text-[11px] leading-relaxed text-ink-3">{mods.compatibility.limitation}</p>
              </section>
            ) : (
              <p className="mb-3 text-[11px] leading-relaxed text-ink-3">
                Compatibility has not been scanned in this view. Metadata checks are not a guarantee; runtime-only mod conflicts may still occur.
              </p>
            )}

            <div className="flex min-h-0 flex-1 flex-col overflow-hidden rounded-card border border-line bg-surface">
              <ul className="m-0 flex-1 list-none divide-y divide-line-soft overflow-auto p-0">
                {slice.map((mod) => (
                  <li
                    key={mod.file}
                    className="flex items-center gap-3.5 px-4 py-3.5 transition hover:bg-white/[0.025]"
                  >
                    <span
                      className={`grid h-11 w-11 flex-none place-items-center rounded-[11px] border text-[11px] font-bold ${
                        mod.enabled
                          ? 'border-accent/35 bg-accent-soft text-accent-text'
                          : 'border-line bg-elevated text-ink-3'
                      }`}
                    >
                      {(mod.title || mod.name).slice(0, 2).toUpperCase()}
                    </span>
                    <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                      <span className="flex items-center gap-2">
                        <b className="truncate text-[13px] font-semibold text-ink">{mod.title || mod.name}</b>
                        {mod.version ? (
                          <span className="flex-none rounded bg-elevated px-1.5 py-0.5 font-mono text-[10px] text-ink-2">
                            {mod.version}
                          </span>
                        ) : null}
                      </span>
                      <small className="truncate text-[11.5px] text-ink-3">
                        {mod.author || 'Unknown author'} · {formatSize(mod.size)} · {mod.file}
                      </small>
                      <small className="truncate text-[10.5px] text-ink-3/90">
                        {mod.records?.map((record) => record.id).filter(Boolean).join(', ') || 'No declared mod ID'} ·{' '}
                        {mod.metadataStatus === 'parsed' ? 'mcmod.info read' : 'Metadata incomplete'}
                      </small>
                    </span>
                    <button
                      type="button"
                      onClick={() => onToggle(mod.file)}
                      disabled={busy}
                      className={`h-8 flex-none rounded-lg border px-3.5 text-[12px] font-semibold transition active:scale-95 ${
                        mod.enabled
                          ? 'border-accent/35 bg-accent-soft text-accent-text hover:bg-accent/25'
                          : 'border-line bg-elevated text-ink-2 hover:border-white/15 hover:bg-hover hover:text-ink'
                      }`}
                    >
                      {mod.enabled ? 'Added' : 'Add'}
                    </button>
                  </li>
                ))}
                {slice.length === 0 ? (
                  <li className="grid h-full min-h-[240px] place-items-center px-6 py-10 text-center">
                    {list.length === 0 && !query.trim() ? (
                      <div className="flex max-w-xs flex-col items-center">
                        <span className="grid h-12 w-12 place-items-center rounded-2xl border border-line bg-elevated text-accent-text">
                          <Boxes size={22} aria-hidden="true" />
                        </span>
                        <p className="mt-3.5 text-[13.5px] font-semibold text-ink">No Forge mods installed yet</p>
                        <p className="mt-1.5 text-[12px] leading-relaxed text-ink-3">
                          Drag &amp; drop <span className="font-mono text-ink-2">.jar</span> files anywhere here, browse from disk, or search Modrinth.
                        </p>
                        <div className="mt-4 flex flex-wrap justify-center gap-2">
                          <button
                            type="button"
                            onClick={onAdd}
                            disabled={busy}
                            className="inline-flex h-9 items-center gap-1.5 rounded-control bg-accent px-3.5 text-[12px] font-semibold text-[#09090b] transition hover:brightness-105"
                          >
                            <Plus size={14} strokeWidth={2.2} />
                            Browse .jar files
                          </button>
                          {onSearchModrinth ? (
                            <button
                              type="button"
                              onClick={() => setMode('modrinth')}
                              className="inline-flex h-9 items-center gap-1.5 rounded-control border border-line bg-elevated px-3.5 text-[12px] font-medium text-ink transition hover:border-white/15 hover:bg-hover"
                            >
                              <Globe size={13.5} aria-hidden="true" />
                              Browse Modrinth
                            </button>
                          ) : null}
                        </div>
                      </div>
                    ) : (
                      <p className="text-[12.5px] text-ink-3">No mods match that search.</p>
                    )}
                  </li>
                ) : null}
              </ul>

              <footer className="flex items-center justify-between border-t border-line px-4 py-2.5">
                <span className="truncate text-[11.5px] text-ink-3">
                  {filtered.length} {filtered.length === 1 ? 'mod' : 'mods'}
                  {mods.dir ? <span className="text-ink-3/75"> · {mods.dir}</span> : null}
                </span>
                <div className="flex flex-none items-center gap-1">
                  <button
                    type="button"
                    onClick={() => setPage(Math.max(1, current - 1))}
                    disabled={current === 1}
                    className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[12px] text-ink-2 hover:bg-elevated disabled:opacity-40"
                  >
                    <ChevronLeft size={13} />
                    Previous
                  </button>
                  {Array.from({ length: Math.min(3, pages) }, (_, index) => index + 1).map((number) => (
                    <button
                      key={number}
                      type="button"
                      onClick={() => setPage(number)}
                      className={`h-7 w-7 rounded-md text-[12px] tabular-nums ${
                        current === number ? 'bg-accent-soft text-ink ring-1 ring-accent/30' : 'text-ink-2 hover:bg-elevated'
                      }`}
                    >
                      {number}
                    </button>
                  ))}
                  <button
                    type="button"
                    onClick={() => setPage(Math.min(pages, current + 1))}
                    disabled={current === pages}
                    className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[12px] text-ink-2 hover:bg-elevated disabled:opacity-40"
                  >
                    Next
                    <ChevronRight size={13} />
                  </button>
                </div>
              </footer>
            </div>
          </>
        ) : (
          <>
            <form
              onSubmit={(event) => {
                event.preventDefault();
                setMrPage(1);
                setMrSubmitted(mrQuery.trim());
                if (mrSubmitted === mrQuery.trim() && mrPage === 1) {
                  void loadModrinth(mrQuery.trim(), mrSort, 1);
                }
              }}
              className="mb-3 flex flex-wrap items-center gap-2"
            >
              <div className="relative min-w-[200px] flex-1">
                <Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-ink-3" />
                <input
                  value={mrQuery}
                  onChange={(event) => setMrQuery(event.target.value)}
                  placeholder="Search Modrinth 1.8.9 Forge mods..."
                  aria-label="Search Modrinth mods"
                  className="h-9 w-full rounded-[10px] border border-line bg-surface pl-9 pr-3 text-[13px] text-ink outline-none placeholder:text-placeholder transition focus:border-accent/60"
                />
              </div>
              <select
                aria-label="Sort Modrinth results"
                value={mrSort}
                onChange={(event) => {
                  setMrSort(event.target.value as 'relevance' | 'downloads' | 'updated');
                  setMrPage(1);
                }}
                className="h-9 rounded-[10px] border border-line bg-surface px-3 text-[12px] text-ink outline-none focus:border-accent/60"
              >
                <option value="downloads">Most downloaded</option>
                <option value="relevance">Relevance</option>
                <option value="updated">Recently updated</option>
              </select>
              <button
                type="submit"
                disabled={mrLoading}
                className="inline-flex h-9 items-center gap-1.5 rounded-[10px] bg-accent px-3.5 text-[12.5px] font-semibold text-[#09090b] transition hover:brightness-105 active:scale-[0.98] disabled:opacity-60"
              >
                {mrLoading ? <Loader2 size={14} className="animate-spin" /> : <Search size={14} />}
                Search
              </button>
            </form>

            {depNotice ? (
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-control border border-amber-300/25 bg-amber-300/5 px-3.5 py-2.5 text-[11.5px] text-amber-100">
                <span className="flex items-center gap-2">
                  <AlertTriangle size={14} className="flex-none text-amber-300" aria-hidden="true" />
                  <span>
                    <b>{depNotice.modTitle}</b> declares required dependencies:
                  </span>
                </span>
                <div className="flex flex-wrap items-center gap-1.5">
                  {depNotice.dependencies.map((dep) => {
                    const depInstalled = Boolean(installedIds[dep.projectId]);
                    const depBusy = installingId === dep.projectId;
                    return (
                      <button
                        key={dep.projectId}
                        type="button"
                        disabled={busy || Boolean(installingId) || depInstalled}
                        onClick={() => void handleInstall({ id: dep.projectId, title: dep.title }, dep.versionId ?? undefined)}
                        className="inline-flex items-center gap-1 rounded-md border border-amber-300/30 bg-amber-300/10 px-2 py-1 text-[11px] font-medium text-amber-100 transition hover:bg-amber-300/20 disabled:opacity-60"
                      >
                        {depInstalled ? <Check size={11} /> : depBusy ? <Loader2 size={11} className="animate-spin" /> : <Download size={11} />}
                        {dep.title}
                      </button>
                    );
                  })}
                </div>
              </div>
            ) : (
              <p className="mb-3 text-[11px] leading-relaxed text-ink-3">
                Filtered to Minecraft 1.8.9 · Forge. Every download is verified against Modrinth&apos;s SHA-512 checksum before entering your profile&apos;s mods folder.
              </p>
            )}

            <div className="flex min-h-0 flex-1 flex-col overflow-hidden rounded-card border border-line bg-surface">
              <ul className="m-0 flex-1 list-none divide-y divide-line-soft overflow-auto p-0">
                {mrLoading && mrHits.length === 0 ? (
                  <li className="grid h-full min-h-[240px] place-items-center text-[12.5px] text-ink-3">
                    <span className="inline-flex items-center gap-2">
                      <Loader2 size={16} className="animate-spin text-accent" />
                      Searching Modrinth for 1.8.9 Forge mods…
                    </span>
                  </li>
                ) : mrError ? (
                  <li className="grid h-full min-h-[240px] place-items-center px-6 py-10 text-center">
                    <div className="flex max-w-sm flex-col items-center gap-2">
                      <p className="text-[13px] font-medium text-rose-300">Could not load Modrinth results</p>
                      <p className="text-[11.5px] text-ink-3">{mrError}</p>
                      <button
                        type="button"
                        onClick={() => void loadModrinth(mrSubmitted, mrSort, mrPage)}
                        className="mt-2 inline-flex h-8 items-center gap-1.5 rounded-lg border border-line bg-elevated px-3 text-[12px] font-medium text-ink hover:bg-hover"
                      >
                        <RefreshCw size={13} />
                        Retry
                      </button>
                    </div>
                  </li>
                ) : mrHits.length === 0 ? (
                  <li className="grid h-full min-h-[240px] place-items-center px-6 py-10 text-center text-[12.5px] text-ink-3">
                    No 1.8.9 Forge mods matched that search on Modrinth.
                  </li>
                ) : (
                  mrHits.map((hit) => {
                    const isInstalling = installingId === hit.id;
                    const alreadyInstalled = Boolean(installedIds[hit.id])
                      || installedNames.has(hit.title.toLowerCase())
                      || installedNames.has(hit.slug.toLowerCase());
                    return (
                      <li
                        key={hit.id}
                        className="flex items-center gap-3.5 px-4 py-3.5 transition hover:bg-white/[0.025]"
                      >
                        {hit.iconUrl ? (
                          <img
                            src={hit.iconUrl}
                            alt=""
                            loading="lazy"
                            className="h-11 w-11 flex-none rounded-[11px] border border-line bg-elevated object-cover"
                          />
                        ) : (
                          <span className="grid h-11 w-11 flex-none place-items-center rounded-[11px] border border-line bg-elevated text-[11px] font-bold text-accent-text">
                            {hit.title.slice(0, 2).toUpperCase()}
                          </span>
                        )}
                        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                          <span className="flex items-center gap-2">
                            <b className="truncate text-[13px] font-semibold text-ink">{hit.title}</b>
                            <span className="flex-none rounded bg-elevated px-1.5 py-0.5 text-[10px] tabular-nums text-ink-2">
                              {formatDownloads(hit.downloads)} downloads
                            </span>
                          </span>
                          <small className="truncate text-[11.5px] text-ink-2">{hit.description || 'No description provided.'}</small>
                          <small className="truncate text-[10.5px] text-ink-3">
                            by {hit.author}
                            {hit.categories?.length ? ` · ${hit.categories.slice(0, 3).join(', ')}` : ''}
                          </small>
                        </span>
                        <div className="flex flex-none items-center gap-1.5">
                          {hit.pageUrl && onOpenUrl ? (
                            <button
                              type="button"
                              onClick={() => onOpenUrl(hit.pageUrl!)}
                              title="Open on Modrinth"
                              aria-label={`Open ${hit.title} on Modrinth`}
                              className="grid h-8 w-8 place-items-center rounded-lg border border-line bg-elevated text-ink-3 transition hover:border-white/15 hover:bg-hover hover:text-ink"
                            >
                              <ExternalLink size={13} />
                            </button>
                          ) : null}
                          <button
                            type="button"
                            disabled={busy || Boolean(installingId) || !onInstallModrinth}
                            onClick={() => void handleInstall(hit)}
                            className={`inline-flex h-8 items-center gap-1.5 rounded-lg border px-3 text-[12px] font-semibold transition active:scale-95 disabled:opacity-50 ${
                              alreadyInstalled
                                ? 'border-emerald-400/35 bg-emerald-400/12 text-emerald-200 hover:bg-emerald-400/20'
                                : 'border-accent/35 bg-accent-soft text-accent-text hover:bg-accent/25'
                            }`}
                          >
                            {isInstalling ? (
                              <>
                                <Loader2 size={13} className="animate-spin" />
                                Installing
                              </>
                            ) : alreadyInstalled ? (
                              <>
                                <Check size={13} />
                                Installed
                              </>
                            ) : (
                              <>
                                <Download size={13} />
                                Install
                              </>
                            )}
                          </button>
                        </div>
                      </li>
                    );
                  })
                )}
              </ul>

              <footer className="flex items-center justify-between border-t border-line px-4 py-2.5">
                <span className="truncate text-[11.5px] text-ink-3">
                  {mrTotal.toLocaleString()} {mrTotal === 1 ? 'result' : 'results'} on Modrinth · Page {mrPage} of {mrPages}
                </span>
                <div className="flex flex-none items-center gap-1">
                  <button
                    type="button"
                    onClick={() => setMrPage(Math.max(1, mrPage - 1))}
                    disabled={mrPage === 1 || mrLoading}
                    className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[12px] text-ink-2 hover:bg-elevated disabled:opacity-40"
                  >
                    <ChevronLeft size={13} />
                    Previous
                  </button>
                  <button
                    type="button"
                    onClick={() => setMrPage(Math.min(mrPages, mrPage + 1))}
                    disabled={mrPage >= mrPages || mrLoading}
                    className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[12px] text-ink-2 hover:bg-elevated disabled:opacity-40"
                  >
                    Next
                    <ChevronRight size={13} />
                  </button>
                </div>
              </footer>
            </div>
          </>
        )}
      </section>
    </div>
  );
}

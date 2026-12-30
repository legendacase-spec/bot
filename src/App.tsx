import { useEffect, useMemo, useState } from 'react';
import {
  Check,
  Copy,
  Download,
  FileCode2,
  FolderArchive,
  Terminal,
} from 'lucide-react';

interface ManifestFile {
  path: string;
  bytes: number;
}

interface BundleManifest {
  archiveName: string;
  archiveBytes: number;
  fileCount: number;
  minecraftVersion: string;
  yarnMappings: string;
  fabricApi: string;
  loaderVersion: string;
  files: ManifestFile[];
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  return `${kb.toFixed(kb >= 10 ? 1 : 2)} KB`;
}

function groupLabel(path: string): string {
  if (path.endsWith('.py')) return 'Compiler Script';
  if (path.startsWith('src/main/java/com/sortbot/entity/ai/')) return 'AI Goals';
  if (path.startsWith('src/main/java/com/sortbot/client/')) return 'Client Renderer';
  if (path.startsWith('src/main/java/com/sortbot/')) return 'Core & Logic';
  if (path.startsWith('src/main/resources/')) return 'Mod Resources';
  return 'Gradle & Docs';
}

export default function App() {
  const [manifest, setManifest] = useState<BundleManifest | null>(null);
  const [copiedCmd, setCopiedCmd] = useState(false);

  useEffect(() => {
    fetch('/sortbot-manifest.json')
      .then((res) => (res.ok ? res.json() : null))
      .then((data: BundleManifest | null) => {
        if (data) setManifest(data);
      })
      .catch(() => {
        setManifest(null);
      });
  }, []);

  const groupedFiles = useMemo(() => {
    if (!manifest) return [];
    const map = new Map<string, ManifestFile[]>();
    for (const file of manifest.files) {
      const label = groupLabel(file.path);
      const list = map.get(label) ?? [];
      list.push(file);
      map.set(label, list);
    }
    const order = [
      'Compiler Script',
      'Gradle & Docs',
      'Mod Resources',
      'Core & Logic',
      'AI Goals',
      'Client Renderer',
    ];
    return order
      .filter((k) => map.has(k))
      .map((label) => ({ label, files: map.get(label) ?? [] }));
  }, [manifest]);

  const buildCommand = 'unzip sortbot-mod.zip && cd sortbot-mod && python3 build_jar.py';

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(buildCommand);
      setCopiedCmd(true);
      setTimeout(() => setCopiedCmd(false), 1800);
    } catch {
      setCopiedCmd(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#111312] text-[#e7ece9] selection:bg-emerald-500/30">
      <div className="mx-auto max-w-4xl px-6 py-12">
        <header className="flex flex-col gap-6 border-b border-white/10 pb-8 sm:flex-row sm:items-end sm:justify-between">
          <div className="space-y-3">
            <div className="flex items-center gap-2.5 text-emerald-400">
              <FolderArchive className="h-5 w-5" />
              <span className="font-mono text-xs tracking-widest uppercase">
                Minecraft {manifest?.minecraftVersion ?? '1.16.5'} · Fabric Mod Pack
              </span>
            </div>
            <h1 className="text-3xl font-semibold tracking-tight text-white sm:text-4xl">
              SortBot Source Bundle
            </h1>
            <p className="max-w-xl text-sm leading-relaxed text-[#a4afa8]">
              Complete Yarn-mapped Fabric mod project packaged with{' '}
              <code className="rounded bg-white/8 px-1.5 py-0.5 font-mono text-xs text-emerald-300">
                build_jar.py
              </code>{' '}
              to download Gradle 7.4.2 if needed and compile{' '}
              <code className="rounded bg-white/8 px-1.5 py-0.5 font-mono text-xs text-white">
                sortbot-1.0.0.jar
              </code>
              .
            </p>
          </div>

          <a
            href="/sortbot-mod.zip"
            download="sortbot-mod.zip"
            className="inline-flex shrink-0 items-center justify-center gap-2.5 rounded-lg bg-emerald-500 px-5 py-3 text-sm font-semibold text-[#08130d] transition hover:bg-emerald-400 active:translate-y-px"
          >
            <Download className="h-4 w-4" />
            <span>Download ZIP</span>
            {manifest && (
              <span className="font-mono text-xs opacity-75">
                ({formatBytes(manifest.archiveBytes)})
              </span>
            )}
          </a>
        </header>

        <section className="mt-8 grid gap-4 sm:grid-cols-4">
          <div className="rounded-lg border border-white/10 bg-white/[0.03] px-4 py-3">
            <div className="text-[11px] tracking-wider text-[#8e9b93] uppercase">
              Packaged Files
            </div>
            <div className="mt-1 font-mono text-lg text-white">
              {manifest?.fileCount ?? 26}
            </div>
          </div>
          <div className="rounded-lg border border-white/10 bg-white/[0.03] px-4 py-3">
            <div className="text-[11px] tracking-wider text-[#8e9b93] uppercase">
              Yarn Mappings
            </div>
            <div className="mt-1 font-mono text-sm text-white">
              {manifest?.yarnMappings ?? '1.16.5+build.10'}
            </div>
          </div>
          <div className="rounded-lg border border-white/10 bg-white/[0.03] px-4 py-3">
            <div className="text-[11px] tracking-wider text-[#8e9b93] uppercase">
              Fabric API
            </div>
            <div className="mt-1 font-mono text-sm text-white">
              {manifest?.fabricApi ?? '0.42.0+1.16'}
            </div>
          </div>
          <div className="rounded-lg border border-white/10 bg-white/[0.03] px-4 py-3">
            <div className="text-[11px] tracking-wider text-[#8e9b93] uppercase">
              Loader Baseline
            </div>
            <div className="mt-1 font-mono text-sm text-white">
              {manifest?.loaderVersion ?? '0.14.25'}
            </div>
          </div>
        </section>

        <section className="mt-8 rounded-lg border border-white/10 bg-[#171a18] p-5">
          <div className="flex items-center justify-between gap-4">
            <div className="flex items-center gap-2 text-xs font-medium tracking-wider text-[#a4afa8] uppercase">
              <Terminal className="h-4 w-4 text-emerald-400" />
              <span>Compile to JAR (Requires Python 3.8+ &amp; JDK 17)</span>
            </div>
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 rounded border border-white/15 px-2.5 py-1 text-xs text-[#c7d1cb] transition hover:border-white/30 hover:text-white"
            >
              {copiedCmd ? (
                <>
                  <Check className="h-3.5 w-3.5 text-emerald-400" />
                  <span>Copied</span>
                </>
              ) : (
                <>
                  <Copy className="h-3.5 w-3.5" />
                  <span>Copy</span>
                </>
              )}
            </button>
          </div>
          <pre className="mt-3 overflow-x-auto rounded bg-[#0c0e0d] px-4 py-3 font-mono text-sm text-emerald-300">
            <code>{buildCommand}</code>
          </pre>
          <p className="mt-3 text-xs text-[#8e9b93]">
            The script compiles Java 8 bytecode for Minecraft 1.16.5 and places the output JAR at{' '}
            <code className="font-mono text-[#c7d1cb]">sortbot-mod/sortbot-1.0.0.jar</code>.
            Pass <code className="font-mono text-[#c7d1cb]">--clean</code> for a clean rebuild.
          </p>
        </section>

        <section className="mt-10">
          <h2 className="text-sm font-medium tracking-wider text-[#a4afa8] uppercase">
            Archive Contents
          </h2>
          <div className="mt-4 divide-y divide-white/10 rounded-lg border border-white/10 bg-white/[0.02]">
            {groupedFiles.map((group) => (
              <div key={group.label} className="p-4">
                <div className="mb-2.5 text-xs font-semibold text-emerald-300">
                  {group.label}
                </div>
                <ul className="space-y-1.5">
                  {group.files.map((file) => (
                    <li
                      key={file.path}
                      className="flex items-center justify-between gap-4 font-mono text-xs"
                    >
                      <span className="flex min-w-0 items-center gap-2 text-[#d9e0dc]">
                        <FileCode2 className="h-3.5 w-3.5 shrink-0 text-[#75827a]" />
                        <span className="truncate">{file.path}</span>
                      </span>
                      <span className="shrink-0 text-[#75827a]">
                        {formatBytes(file.bytes)}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
}

import { invoke } from "@tauri-apps/api/core";

interface FormatCatalog {
  video_containers: string[];
  audio_containers: string[];
  convert_video_formats: string[];
  convert_audio_formats: string[];
  convert_image_formats: string[];
  video_qualities: [string, string][];
  audio_bitrates: [string, string][];
  video_codecs: [string, string][];
  crf_presets: [string, string][];
  sample_rates: [string, string][];
  channel_options: [string, string][];
}

interface JobState {
  id: string;
  label: string;
  status: "running" | "done" | "error" | "cancelled";
  progress: number;
  meta: string;
  kind: string;
}

interface BridgeState {
  engineReady: boolean;
  engineError: string | null;
  pendingShare: string | null;
  jobs: JobState[];
}

interface OutputFile {
  name: string;
  path: string;
  size: number;
}

let catalog: FormatCatalog;
let currentMode: "video" | "audio" = "video";
let pickedPath = "";
let snackbarTimer: number | undefined;
let lastEngineStatus = false;

const $ = <T extends HTMLElement>(id: string) => document.getElementById(id) as T;

function esc(value: string): string {
  return value.replace(/[&<>"']/g, (ch) => {
    switch (ch) {
      case "&": return "&amp;";
      case "<": return "&lt;";
      case ">": return "&gt;";
      case '"': return "&quot;";
      default: return "&#39;";
    }
  });
}

function notify(msg: string) {
  const el = $("snackbar");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(snackbarTimer);
  snackbarTimer = window.setTimeout(() => el.classList.add("hidden"), 3400);
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function switchTab(tab: string, pushHistory = true) {
  document.querySelectorAll(".view").forEach((v) => v.classList.remove("active"));
  document.querySelectorAll(".nav-btn").forEach((b) => b.classList.remove("active"));
  $(`tab-${tab}`).classList.add("active");
  document.querySelector(`.nav-btn[data-tab="${tab}"]`)?.classList.add("active");
  if (pushHistory) history.pushState({ tab }, "", `#${tab}`);
  if (tab === "files") refreshFiles();
}

function renderDownloadOptions() {
  const fmtEl = $<HTMLSelectElement>("dl-format");
  const qualEl = $<HTMLSelectElement>("dl-quality");
  const formats = currentMode === "video" ? catalog.video_containers : catalog.audio_containers;
  const qualities = currentMode === "video" ? catalog.video_qualities : catalog.audio_bitrates;

  fmtEl.innerHTML = formats.map((f) => `<option value="${f}">${f.toUpperCase()}</option>`).join("");
  qualEl.innerHTML = qualities
    .map(([val, label]) => `<option value="${val}">${esc(label)}</option>`)
    .join("");
}

function syncConvertFormVisibility() {
  const fmt = $<HTMLSelectElement>("cv-format").value;
  const isImage = catalog.convert_image_formats.includes(fmt);
  const isAudio = catalog.convert_audio_formats.includes(fmt);
  const isGif = fmt === "gif";

  $("wrap-codec").classList.toggle("hidden", isImage || isAudio || isGif);
  $("wrap-video-dim").classList.toggle("hidden", isAudio);
  $("wrap-fps").classList.toggle("hidden", isImage);
  $("wrap-quality-row").classList.toggle("hidden", isImage || isGif);
  $("wrap-crf").classList.toggle("hidden", isAudio);
  $("wrap-abitrate").classList.toggle("hidden", isImage || isGif);
  $("wrap-audio-adv").classList.toggle("hidden", isImage || isGif);
  $("wrap-mute").classList.toggle("hidden", isImage || isAudio || isGif);
}

function renderJobs(jobs: JobState[]) {
  const container = $("queue-list");
  if (!jobs.length) {
    container.innerHTML =
      '<p class="empty-state">Belum ada proses aktif. Mulai unduhan atau konversi untuk memantau progres di sini.</p>';
    return;
  }
  container.innerHTML = jobs
    .map((j) => {
      const badge =
        j.status === "done"
          ? "Selesai"
          : j.status === "error"
            ? "Gagal"
            : j.status === "cancelled"
              ? "Batal"
              : `${Math.round(j.progress)}%`;
      const width = j.status === "done" ? 100 : Math.max(j.progress, j.status === "running" ? 2 : 0);
      return `
      <div class="job-item">
        <div class="row-between">
          <div class="job-title">${esc(j.label)}</div>
          <span class="mono-muted">${badge}</span>
        </div>
        <div class="progress-track">
          <div class="progress-fill ${j.status}" style="width:${width}%"></div>
        </div>
        <div class="row-between">
          <div class="mono-muted" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${esc(j.meta)}</div>
          ${j.status === "running" ? `<button class="btn-danger-sm" data-cancel="${esc(j.id)}">Batal</button>` : ""}
        </div>
      </div>`;
    })
    .join("");

  container.querySelectorAll<HTMLButtonElement>("[data-cancel]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await invoke("cancel_job", { id: btn.dataset.cancel });
      } catch (e) {
        notify(String(e));
      }
    });
  });
}

async function refreshFiles() {
  try {
    const res = await invoke<{ files: OutputFile[] }>("list_outputs");
    const list = $("files-list");
    if (!res.files.length) {
      list.innerHTML = '<p class="empty-state">Folder output masih kosong.</p>';
      return;
    }
    list.innerHTML = res.files
      .map(
        (f) => `
        <div class="file-item">
          <div class="file-item-row">
            <div class="file-info">
              <div class="job-title">${esc(f.name)}</div>
              <div class="mono-muted">${formatBytes(f.size)}</div>
            </div>
            <button class="btn-secondary" data-open="${esc(f.path)}">Buka</button>
          </div>
        </div>`
      )
      .join("");

    list.querySelectorAll<HTMLButtonElement>("[data-open]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        try {
          await invoke("open_output", { path: btn.dataset.open });
        } catch (e) {
          notify(String(e));
        }
      });
    });
  } catch (e) {
    notify(String(e));
  }
}

async function pollLoop() {
  try {
    const state = await invoke<BridgeState>("poll_state");
    const dot = $("engine-dot");
    if (state.engineError) {
      dot.className = "status-dot error";
      dot.title = state.engineError;
    } else if (state.engineReady) {
      dot.className = "status-dot ready";
      dot.title = "Engine siap";
      if (!lastEngineStatus) {
        lastEngineStatus = true;
      }
    } else {
      dot.className = "status-dot pending";
      dot.title = "Menyiapkan engine...";
    }

    if (state.pendingShare) {
      $<HTMLInputElement>("dl-url").value = state.pendingShare;
      switchTab("download");
      notify("Tautan diterima dari Share Sheet.");
    }

    renderJobs(state.jobs);
  } catch {
    // Abaikan sementara saat WebView baru aktif
  }
}

async function bootstrap() {
  catalog = await invoke<FormatCatalog>("get_format_catalog");
  renderDownloadOptions();

  $<HTMLSelectElement>("cv-format").innerHTML = [
    ...catalog.convert_video_formats.map((f) => `<option value="${f}">Video · ${f.toUpperCase()}</option>`),
    ...catalog.convert_audio_formats.map((f) => `<option value="${f}">Audio · ${f.toUpperCase()}</option>`),
    ...catalog.convert_image_formats.map((f) => `<option value="${f}">Gambar · ${f.toUpperCase()}</option>`),
  ].join("");

  $<HTMLSelectElement>("cv-codec").innerHTML = catalog.video_codecs
    .map(([v, l]) => `<option value="${v}">${esc(l)}</option>`)
    .join("");

  $<HTMLSelectElement>("cv-crf").innerHTML = catalog.crf_presets
    .map(([v, l]) => `<option value="${v}" ${v === "23" ? "selected" : ""}>${esc(l)}</option>`)
    .join("");

  $<HTMLSelectElement>("cv-samplerate").innerHTML = catalog.sample_rates
    .map(([v, l]) => `<option value="${v}">${esc(l)}</option>`)
    .join("");

  $<HTMLSelectElement>("cv-channels").innerHTML = catalog.channel_options
    .map(([v, l]) => `<option value="${v}">${esc(l)}</option>`)
    .join("");

  syncConvertFormVisibility();
  $("cv-format").addEventListener("change", syncConvertFormVisibility);

  document.querySelectorAll(".nav-btn").forEach((btn) =>
    btn.addEventListener("click", () => switchTab((btn as HTMLElement).dataset.tab!))
  );
  window.addEventListener("popstate", (ev) => switchTab(ev.state?.tab || "download", false));

  document.querySelectorAll(".seg-btn").forEach((btn) =>
    btn.addEventListener("click", () => {
      document.querySelectorAll(".seg-btn").forEach((b) => {
        b.classList.remove("active");
        b.setAttribute("aria-selected", "false");
      });
      btn.classList.add("active");
      btn.setAttribute("aria-selected", "true");
      currentMode = (btn as HTMLElement).dataset.mode as "video" | "audio";
      renderDownloadOptions();
    })
  );

  $("btn-fetch-info").addEventListener("click", async () => {
    const url = $<HTMLInputElement>("dl-url").value.trim();
    if (!url) return notify("Tempel tautan terlebih dahulu.");
    notify("Mengambil info media...");
    try {
      const info = await invoke<{ title: string; uploader: string; duration: number; thumbnail: string }>(
        "fetch_info",
        { url }
      );
      $("info-preview").classList.remove("hidden");
      $<HTMLImageElement>("preview-thumb").src = info.thumbnail;
      $("preview-title").textContent = info.title;
      $("preview-sub").textContent = `${info.uploader || "Sumber"} · ${info.duration}s`;
    } catch (e) {
      notify(String(e));
    }
  });

  $("btn-update-yt").addEventListener("click", async () => {
    notify("Memperbarui yt-dlp...");
    try {
      const res = await invoke<{ status: string }>("update_ytdlp");
      notify(`yt-dlp: ${res.status}`);
    } catch (e) {
      notify(String(e));
    }
  });

  $("btn-start-dl").addEventListener("click", async () => {
    const url = $<HTMLInputElement>("dl-url").value.trim();
    const id = `dl_${Date.now()}`;
    try {
      await invoke("start_download", {
        req: {
          id,
          url,
          mode: currentMode,
          container: $<HTMLSelectElement>("dl-format").value,
          quality: currentMode === "video" ? $<HTMLSelectElement>("dl-quality").value : "best",
          audio_bitrate: currentMode === "audio" ? $<HTMLSelectElement>("dl-quality").value : "best",
          embed_thumb: $<HTMLInputElement>("opt-thumb").checked,
          embed_meta: $<HTMLInputElement>("opt-meta").checked,
          download_subs: $<HTMLInputElement>("opt-subs").checked,
          sub_langs: "id,en",
          sponsorblock: $<HTMLInputElement>("opt-sb").checked,
          allow_playlist: $<HTMLInputElement>("opt-playlist").checked,
          use_aria2c: $<HTMLInputElement>("opt-aria2").checked,
        },
      });
      switchTab("queue");
      await pollLoop();
    } catch (e) {
      notify(String(e));
    }
  });

  $("btn-pick-file").addEventListener("click", async () => {
    try {
      const res = await invoke<{ path: string; name: string; size: number }>("pick_local_file");
      pickedPath = res.path;
      $("picked-file-label").textContent = `${res.name} (${formatBytes(res.size)})`;
      $<HTMLInputElement>("cv-out-name").value = res.name.replace(/\.[^.]+$/, "") + "_converted";
    } catch (e) {
      notify(String(e));
    }
  });

  $("btn-start-cv").addEventListener("click", async () => {
    const id = `cv_${Date.now()}`;
    try {
      await invoke("start_convert", {
        req: {
          id,
          input_path: pickedPath,
          output_name: $<HTMLInputElement>("cv-out-name").value.trim() || "hasil_konversi",
          target_format: $<HTMLSelectElement>("cv-format").value,
          video_codec: $<HTMLSelectElement>("cv-codec").value,
          resolution: $<HTMLSelectElement>("cv-res").value,
          fps: $<HTMLSelectElement>("cv-fps").value,
          crf: $<HTMLSelectElement>("cv-crf").value,
          audio_bitrate: $<HTMLSelectElement>("cv-abitrate").value,
          sample_rate: $<HTMLSelectElement>("cv-samplerate").value,
          channels: $<HTMLSelectElement>("cv-channels").value,
          mute_audio: $<HTMLInputElement>("cv-mute").checked,
          trim_start: $<HTMLInputElement>("cv-start").value.trim(),
          trim_end: $<HTMLInputElement>("cv-end").value.trim(),
        },
      });
      switchTab("queue");
      await pollLoop();
    } catch (e) {
      notify(String(e));
    }
  });

  $("btn-clear-jobs").addEventListener("click", async () => {
    await invoke("clear_completed_jobs");
    await pollLoop();
  });

  $("btn-refresh-files").addEventListener("click", refreshFiles);

  await pollLoop();
  window.setInterval(pollLoop, 700);
}

bootstrap();
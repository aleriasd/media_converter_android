// Copyright (c) 2026 Vincentius Aleria

mod formats;

use formats::{
    build_ffmpeg_args, build_ytdlp_args, get_catalog, parse_timestamp_to_ms, sanitize_filename,
    ConvertRequest, DownloadRequest, FormatCatalog,
};
use serde_json::{json, Value};
use tauri::{
    plugin::{Builder as PluginBuilder, TauriPlugin},
    AppHandle, Wry,
};

#[cfg(target_os = "android")]
use tauri::{plugin::PluginHandle, Manager};

#[cfg(target_os = "android")]
struct MediaBridge(PluginHandle<Wry>);

#[tauri::command]
fn get_format_catalog() -> FormatCatalog {
    get_catalog()
}

#[tauri::command]
async fn pick_local_file(app: AppHandle<Wry>) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin_async("pickLocalFile", json!({}))
            .await
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Err("Pemilih file Android hanya tersedia di APK.".into())
    }
}

#[tauri::command]
async fn fetch_info(app: AppHandle<Wry>, url: String) -> Result<Value, String> {
    let trimmed = url.trim();
    if !(trimmed.starts_with("http://") || trimmed.starts_with("https://")) {
        return Err("URL harus diawali http:// atau https://".into());
    }
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin_async("fetchInfo", json!({ "url": trimmed }))
            .await
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Err("Fetch metadata yt-dlp hanya tersedia di APK Android.".into())
    }
}

#[tauri::command]
fn start_download(app: AppHandle<Wry>, req: DownloadRequest) -> Result<Value, String> {
    let args = build_ytdlp_args(&req)?;
    let url = req.url.trim().to_string();
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin(
                "startDownload",
                json!({
                    "id": req.id,
                    "url": url,
                    "args": args,
                    "label": url,
                }),
            )
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (app, args, url);
        Err("Engine download hanya berjalan di APK Android.".into())
    }
}

#[tauri::command]
fn start_convert(app: AppHandle<Wry>, req: ConvertRequest) -> Result<Value, String> {
    let safe_name = sanitize_filename(&req.output_name);
    let ext = req.target_format.to_lowercase();
    let full_name = format!("{}.{}", safe_name, ext);
    let placeholder_out = format!("__OUT_DIR__/{}", full_name);
    let args = build_ffmpeg_args(&req, &placeholder_out)?;
    let trim_start_ms = parse_timestamp_to_ms(&req.trim_start).unwrap_or(0.0);
    let trim_end_ms = parse_timestamp_to_ms(&req.trim_end).unwrap_or(0.0);

    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin(
                "startConvert",
                json!({
                    "id": req.id,
                    "inputPath": req.input_path,
                    "outputName": full_name,
                    "args": args,
                    "trimStartMs": trim_start_ms,
                    "trimEndMs": trim_end_ms,
                }),
            )
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (app, args, full_name, trim_start_ms, trim_end_ms);
        Err("Engine konversi hanya berjalan di APK Android.".into())
    }
}

#[tauri::command]
fn cancel_job(app: AppHandle<Wry>, id: String) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin("cancelJob", json!({ "id": id }))
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (app, id);
        Ok(json!({ "cancelled": false }))
    }
}

#[tauri::command]
async fn update_ytdlp(app: AppHandle<Wry>) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin_async("updateYtdlp", json!({}))
            .await
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Err("Update yt-dlp hanya tersedia di APK Android.".into())
    }
}

#[tauri::command]
fn list_outputs(app: AppHandle<Wry>) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin("listOutputs", json!({}))
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Ok(json!({ "files": [], "dir": "Download" }))
    }
}

#[tauri::command]
fn open_output(app: AppHandle<Wry>, path: String) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin("openOutput", json!({ "path": path }))
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (app, path);
        Err("Buka file hanya tersedia di APK Android.".into())
    }
}

#[tauri::command]
fn poll_state(app: AppHandle<Wry>) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin("pollState", json!({}))
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Ok(json!({
            "engineReady": false,
            "engineError": null,
            "pendingShare": null,
            "jobs": []
        }))
    }
}

#[tauri::command]
fn clear_completed_jobs(app: AppHandle<Wry>) -> Result<Value, String> {
    #[cfg(target_os = "android")]
    {
        let bridge = app.state::<MediaBridge>();
        return bridge
            .0
            .run_mobile_plugin("clearCompletedJobs", json!({}))
            .map_err(|e| e.to_string());
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Ok(json!({ "ok": true }))
    }
}

fn init_media_bridge() -> TauriPlugin<Wry> {
    PluginBuilder::new("media-bridge")
        .setup(|app, api| {
            #[cfg(target_os = "android")]
            {
                let handle =
                    api.register_android_plugin("com.aleria.mediastudio", "MediaBridgePlugin")?;
                app.manage(MediaBridge(handle));
            }
            #[cfg(not(target_os = "android"))]
            {
                let _ = (app, api);
            }
            Ok(())
        })
        .build()
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(init_media_bridge())
        .invoke_handler(tauri::generate_handler![
            get_format_catalog,
            pick_local_file,
            fetch_info,
            start_download,
            start_convert,
            cancel_job,
            update_ytdlp,
            list_outputs,
            open_output,
            poll_state,
            clear_completed_jobs
        ])
        .run(tauri::generate_context!())
        .expect("Gagal menjalankan Aleria Media Studio");
}
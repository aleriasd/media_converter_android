use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DownloadRequest {
    pub id: String,
    pub url: String,
    pub mode: String,          // "video" | "audio"
    pub container: String,     // video: mp4/mkv/webm/mov/avi | audio: mp3/m4a/opus/flac/wav/ogg/alac
    pub quality: String,       // "best" | "4320" | "2160" | "1440" | "1080" | "720" | "480" | "360" | "240" | "144" | "worst"
    pub audio_bitrate: String, // "best" | "320" | "256" | "192" | "128" | "96" | "64"
    pub embed_thumb: bool,
    pub embed_meta: bool,
    pub download_subs: bool,
    pub sub_langs: String,
    pub sponsorblock: bool,
    pub allow_playlist: bool,
    pub use_aria2c: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ConvertRequest {
    pub id: String,
    pub input_path: String,
    pub output_name: String,
    pub target_format: String, // mp4/mkv/webm/mov/avi/flv/wmv/3gp/gif/mp3/m4a/flac/wav/opus/ogg/ac3/aiff/wma/jpg/png/webp
    pub video_codec: String,   // copy/libx264/libx265/h264_mediacodec/hevc_mediacodec/libvpx-vp9/libaom-av1
    pub resolution: String,    // source/2160/1440/1080/720/480/360
    pub fps: String,           // source/60/30/24
    pub crf: String,           // 18/23/28/34
    pub audio_bitrate: String, // source/320k/256k/192k/128k/96k/64k
    pub sample_rate: String,   // source/48000/44100/32000
    pub channels: String,      // source/2/1
    pub mute_audio: bool,
    pub trim_start: String,
    pub trim_end: String,
}

#[derive(Debug, Serialize)]
pub struct FormatCatalog {
    pub video_containers: Vec<&'static str>,
    pub audio_containers: Vec<&'static str>,
    pub convert_video_formats: Vec<&'static str>,
    pub convert_audio_formats: Vec<&'static str>,
    pub convert_image_formats: Vec<&'static str>,
    pub video_qualities: Vec<(&'static str, &'static str)>,
    pub audio_bitrates: Vec<(&'static str, &'static str)>,
    pub video_codecs: Vec<(&'static str, &'static str)>,
    pub crf_presets: Vec<(&'static str, &'static str)>,
    pub sample_rates: Vec<(&'static str, &'static str)>,
    pub channel_options: Vec<(&'static str, &'static str)>,
}

pub fn get_catalog() -> FormatCatalog {
    FormatCatalog {
        video_containers: vec!["mp4", "mkv", "webm", "mov", "avi"],
        audio_containers: vec!["mp3", "m4a", "opus", "flac", "wav", "ogg", "alac"],
        convert_video_formats: vec!["mp4", "mkv", "webm", "mov", "avi", "flv", "wmv", "3gp", "gif"],
        convert_audio_formats: vec!["mp3", "m4a", "flac", "wav", "opus", "ogg", "ac3", "aiff", "wma"],
        convert_image_formats: vec!["jpg", "png", "webp"],
        video_qualities: vec![
            ("best", "Best Available"),
            ("4320", "8K · 4320p"),
            ("2160", "4K · 2160p"),
            ("1440", "2K · 1440p"),
            ("1080", "Full HD · 1080p"),
            ("720", "HD · 720p"),
            ("480", "SD · 480p"),
            ("360", "360p"),
            ("240", "240p"),
            ("144", "144p"),
            ("worst", "Data Saver"),
        ],
        audio_bitrates: vec![
            ("best", "Best / Lossless"),
            ("320", "320 kbps"),
            ("256", "256 kbps"),
            ("192", "192 kbps"),
            ("128", "128 kbps"),
            ("96", "96 kbps"),
            ("64", "64 kbps"),
        ],
        video_codecs: vec![
            ("copy", "Stream Copy (Instan)"),
            ("libx264", "H.264 (Kompatibel)"),
            ("libx265", "H.265 / HEVC (Hemat)"),
            ("h264_mediacodec", "H.264 HW (MediaCodec)"),
            ("hevc_mediacodec", "HEVC HW (MediaCodec)"),
            ("libvpx-vp9", "VP9 (WebM)"),
            ("libaom-av1", "AV1 (Ultra Hemat)"),
        ],
        crf_presets: vec![
            ("18", "Arsip · Nyaris Lossless (18)"),
            ("23", "Seimbang (23)"),
            ("28", "Kompres Ringan (28)"),
            ("34", "Ukuran Mini (34)"),
        ],
        sample_rates: vec![
            ("source", "Asli"),
            ("48000", "48 kHz"),
            ("44100", "44.1 kHz"),
            ("32000", "32 kHz"),
        ],
        channel_options: vec![
            ("source", "Asli"),
            ("2", "Stereo (2.0)"),
            ("1", "Mono (1.0)"),
        ],
    }
}

pub fn sanitize_filename(name: &str) -> String {
    let cleaned: String = name
        .chars()
        .map(|c| match c {
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => '_',
            _ => c,
        })
        .collect();
    let trimmed = cleaned.trim().trim_matches('.');
    if trimmed.is_empty() {
        "media_output".to_string()
    } else {
        trimmed.chars().take(120).collect()
    }
}

pub fn parse_timestamp_to_ms(ts: &str) -> Option<f64> {
    let t = ts.trim();
    if t.is_empty() {
        return None;
    }
    let parts: Vec<&str> = t.split(':').collect();
    let seconds = match parts.as_slice() {
        [s] => s.parse::<f64>().ok()?,
        [m, s] => m.parse::<f64>().ok()? * 60.0 + s.parse::<f64>().ok()?,
        [h, m, s] => {
            h.parse::<f64>().ok()? * 3600.0 + m.parse::<f64>().ok()? * 60.0 + s.parse::<f64>().ok()?
        }
        _ => return None,
    };
    Some(seconds.max(0.0) * 1000.0)
}

pub fn build_ytdlp_args(req: &DownloadRequest) -> Result<Vec<String>, String> {
    let url = req.url.trim();
    if !(url.starts_with("http://") || url.starts_with("https://")) {
        return Err("URL tidak valid. Harus diawali http:// atau https://".into());
    }

    let mut args = vec![
        "--newline".to_string(),
        "--no-mtime".to_string(),
        "--restrict-filenames".to_string(),
    ];

    if req.allow_playlist {
        args.push("--yes-playlist".into());
    } else {
        args.push("--no-playlist".into());
    }

    if req.mode == "audio" {
        args.extend(["-x".into(), "--audio-format".into(), req.container.clone()]);
        if req.audio_bitrate == "best" {
            args.extend(["--audio-quality".into(), "0".into()]);
        } else {
            args.extend(["--audio-quality".into(), format!("{}K", req.audio_bitrate)]);
        }
    } else {
        let fmt_selector = match req.quality.as_str() {
            "best" => "bestvideo+bestaudio/best".to_string(),
            "worst" => "worstvideo+worstaudio/worst".to_string(),
            height => format!(
                "bestvideo[height<={}]+bestaudio/best[height<={}]/best",
                height, height
            ),
        };
        args.extend([
            "-f".into(),
            fmt_selector,
            "--merge-output-format".into(),
            req.container.clone(),
        ]);
    }

    if req.embed_thumb
        && matches!(
            req.container.as_str(),
            "mp3" | "m4a" | "mp4" | "mkv" | "opus" | "flac"
        )
    {
        args.push("--embed-thumbnail".into());
    }
    if req.embed_meta {
        args.push("--embed-metadata".into());
    }
    if req.download_subs && req.mode == "video" {
        let langs = if req.sub_langs.trim().is_empty() {
            "id,en"
        } else {
            req.sub_langs.trim()
        };
        args.extend([
            "--write-subs".into(),
            "--write-auto-subs".into(),
            "--sub-langs".into(),
            langs.into(),
            "--embed-subs".into(),
        ]);
    }
    if req.sponsorblock {
        args.extend(["--sponsorblock-remove".into(), "default".into()]);
    }
    if req.use_aria2c {
        args.extend([
            "--downloader".into(),
            "libaria2c.so".into(),
            "--downloader-args".into(),
            "aria2c:-x 8 -k 2M".into(),
        ]);
    }

    Ok(args)
}

pub fn build_ffmpeg_args(req: &ConvertRequest, output_path: &str) -> Result<Vec<String>, String> {
    if req.input_path.trim().is_empty() {
        return Err("File sumber belum dipilih.".into());
    }

    let mut args = vec!["-y".to_string(), "-i".to_string(), req.input_path.clone()];

    if !req.trim_start.trim().is_empty() {
        args.extend(["-ss".into(), req.trim_start.trim().into()]);
    }
    if !req.trim_end.trim().is_empty() {
        args.extend(["-to".into(), req.trim_end.trim().into()]);
    }

    let fmt = req.target_format.to_lowercase();
    let is_image = matches!(fmt.as_str(), "jpg" | "png" | "webp");
    let is_audio = matches!(
        fmt.as_str(),
        "mp3" | "m4a" | "flac" | "wav" | "opus" | "ogg" | "ac3" | "aiff" | "wma"
    );

    if is_image {
        args.extend(["-frames:v".into(), "1".into()]);
        if req.resolution != "source" {
            args.extend(["-vf".into(), format!("scale=-2:{}", req.resolution)]);
        }
        args.push(output_path.to_string());
        return Ok(args);
    }

    if is_audio {
        args.push("-vn".into());
        match fmt.as_str() {
            "mp3" => args.extend(["-c:a".into(), "libmp3lame".into()]),
            "m4a" => args.extend(["-c:a".into(), "aac".into()]),
            "flac" => args.extend(["-c:a".into(), "flac".into()]),
            "wav" => args.extend(["-c:a".into(), "pcm_s16le".into()]),
            "opus" => args.extend(["-c:a".into(), "libopus".into()]),
            "ogg" => args.extend(["-c:a".into(), "libvorbis".into()]),
            "ac3" => args.extend(["-c:a".into(), "ac3".into()]),
            "aiff" => args.extend(["-c:a".into(), "pcm_s16be".into()]),
            "wma" => args.extend(["-c:a".into(), "wmav2".into()]),
            _ => {}
        }
        if req.audio_bitrate != "source" && !matches!(fmt.as_str(), "flac" | "wav" | "aiff") {
            args.extend(["-b:a".into(), req.audio_bitrate.clone()]);
        }
        if req.sample_rate != "source" {
            args.extend(["-ar".into(), req.sample_rate.clone()]);
        }
        if req.channels != "source" {
            args.extend(["-ac".into(), req.channels.clone()]);
        }
        args.push(output_path.to_string());
        return Ok(args);
    }

    if fmt == "gif" {
        let h = if req.resolution == "source" {
            "480"
        } else {
            req.resolution.as_str()
        };
        let fps = if req.fps == "source" {
            "15"
        } else {
            req.fps.as_str()
        };
        args.extend([
            "-vf".into(),
            format!(
                "fps={},scale=-2:{}:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse",
                fps, h
            ),
            output_path.to_string(),
        ]);
        return Ok(args);
    }

    if req.video_codec == "copy" {
        args.extend(["-c".into(), "copy".into()]);
    } else {
        let codec = match fmt.as_str() {
            "webm" if !matches!(req.video_codec.as_str(), "libvpx-vp9" | "libaom-av1") => {
                "libvpx-vp9"
            }
            "wmv" if req.video_codec == "libx264" => "wmv2",
            _ => req.video_codec.as_str(),
        };
        args.extend(["-c:v".into(), codec.into()]);

        if matches!(codec, "libx264" | "libx265" | "libvpx-vp9" | "libaom-av1") {
            args.extend(["-crf".into(), req.crf.clone()]);
            if matches!(codec, "libx264" | "libx265") {
                args.extend(["-preset".into(), "medium".into(), "-pix_fmt".into(), "yuv420p".into()]);
            }
            if codec == "libvpx-vp9" {
                args.extend(["-b:v".into(), "0".into()]);
            }
        } else if matches!(codec, "h264_mediacodec" | "hevc_mediacodec") {
            let bv = match req.crf.as_str() {
                "18" => "12M",
                "23" => "6M",
                "28" => "3M",
                _ => "1500k",
            };
            args.extend(["-b:v".into(), bv.into()]);
        }

        if req.resolution != "source" {
            args.extend(["-vf".into(), format!("scale=-2:{}", req.resolution)]);
        }
        if req.fps != "source" {
            args.extend(["-r".into(), req.fps.clone()]);
        }

        if req.mute_audio {
            args.push("-an".into());
        } else {
            let acodec = match fmt.as_str() {
                "webm" => "libopus",
                "wmv" => "wmav2",
                _ => "aac",
            };
            args.extend(["-c:a".into(), acodec.into()]);
            if req.audio_bitrate != "source" {
                args.extend(["-b:a".into(), req.audio_bitrate.clone()]);
            }
            if req.sample_rate != "source" {
                args.extend(["-ar".into(), req.sample_rate.clone()]);
            }
            if req.channels != "source" {
                args.extend(["-ac".into(), req.channels.clone()]);
            }
        }

        if fmt == "mp4" || fmt == "mov" {
            args.extend(["-movflags".into(), "+faststart".into()]);
        }
    }

    args.push(output_path.to_string());
    Ok(args)
}
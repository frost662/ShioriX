//! Reading the text on a manga page (Windows' own OCR engine) and translating it.
//! Requests to Google or Lingva are made here, not in the webview, so the browser's cross-site limits don't apply.

use serde::{Deserialize, Serialize};

#[derive(Serialize)]
pub struct OcrLine {
    pub x: f32,
    pub y: f32,
    pub w: f32,
    pub h: f32,
    pub text: String,
}

#[derive(Serialize)]
pub struct OcrPage {
    pub width: u32,
    pub height: u32,
    pub lines: Vec<OcrLine>,
}

/// Reads the text in an image. `data_b64` is the image file's bytes, base64 encoded; `lang` is a Windows language tag such as "ja".
#[tauri::command]
pub async fn ocr_page(data_b64: String, lang: String) -> Result<OcrPage, String> {
    use base64::Engine;
    let bytes = base64::engine::general_purpose::STANDARD
        .decode(data_b64)
        .map_err(|e| format!("The page couldn't be read: {e}"))?;
    tokio::task::spawn_blocking(move || imp::read(&bytes, &lang))
        .await
        .map_err(|e| e.to_string())?
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TranslateRequest {
    service: String,
    texts: Vec<String>,
    source: String,
    target: String,
    google_key: String,
    lingva_url: String,
}

/// Translates each text, returning the results in the same order.
#[tauri::command]
pub async fn translate_texts(req: TranslateRequest) -> Result<Vec<String>, String> {
    let client = tauri_plugin_http::reqwest::Client::new();
    match req.service.as_str() {
        "google" => google(&client, &req).await,
        "lingva" => lingva(&client, &req).await,
        "gtx" => gtx(&client, &req).await,
        "index" => index(&client, &req).await,
        other => Err(format!("Unknown translation service: {other}")),
    }
}

async fn google(client: &tauri_plugin_http::reqwest::Client, req: &TranslateRequest) -> Result<Vec<String>, String> {
    let key = req.google_key.trim();
    if key.is_empty() {
        return Err("Add a Google Cloud Translation key in Settings, Reader, Translation".into());
    }
    let body = serde_json::json!({
        "q": req.texts,
        "source": req.source,
        "target": req.target,
        "format": "text",
    });
    let response = client
        .post("https://translation.googleapis.com/language/translate/v2")
        .header("X-goog-api-key", key)
        .header("Content-Type", "application/json")
        .body(body.to_string())
        .send()
        .await
        .map_err(|e| format!("Google couldn't be reached: {e}"))?;
    let status = response.status();
    let text = response.text().await.map_err(|e| e.to_string())?;
    let json: serde_json::Value = serde_json::from_str(&text).map_err(|_| format!("Google sent an unreadable reply ({})", status.as_u16()))?;
    if !status.is_success() {
        let message = json["error"]["message"].as_str().unwrap_or("the request failed");
        return Err(format!("Google said {}: {message}", status.as_u16()));
    }
    json["data"]["translations"]
        .as_array()
        .ok_or("Google sent no translations")?
        .iter()
        .map(|t| t["translatedText"].as_str().map(str::to_string).ok_or_else(|| "Google sent a bad translation".to_string()))
        .collect()
}

async fn lingva(client: &tauri_plugin_http::reqwest::Client, req: &TranslateRequest) -> Result<Vec<String>, String> {
    let base = req.lingva_url.trim();
    let mut out = Vec::with_capacity(req.texts.len());
    for text in &req.texts {
        let mut url = tauri_plugin_http::reqwest::Url::parse(base).map_err(|_| "The Lingva address in Settings isn't a web address".to_string())?;
        url.path_segments_mut()
            .map_err(|_| "The Lingva address in Settings isn't a web address".to_string())?
            .pop_if_empty()
            .extend(["api", "v1", req.source.as_str(), req.target.as_str(), text.as_str()]);
        let response = client.get(url).send().await.map_err(|e| format!("Lingva couldn't be reached: {e}"))?;
        let status = response.status();
        let body = response.text().await.map_err(|e| e.to_string())?;
        if !status.is_success() {
            return Err(format!("Lingva said {}", status.as_u16()));
        }
        let json: serde_json::Value = serde_json::from_str(&body).map_err(|_| "Lingva sent an unreadable reply".to_string())?;
        out.push(json["translation"].as_str().ok_or("Lingva sent no translation")?.to_string());
    }
    Ok(out)
}

#[cfg(target_os = "windows")]
mod imp {
    use super::{OcrLine, OcrPage};
    use windows::core::HSTRING;
    use windows::Globalization::Language;
    use windows::Graphics::Imaging::{BitmapDecoder, BitmapPixelFormat, SoftwareBitmap};
    use windows::Media::Ocr::OcrEngine;
    use windows::Storage::Streams::{DataWriter, InMemoryRandomAccessStream};
    use windows::Win32::System::WinRT::{RoInitialize, RO_INIT_MULTITHREADED};

    fn msg(e: windows::core::Error) -> String {
        e.to_string()
    }

    pub fn read(bytes: &[u8], lang: &str) -> Result<OcrPage, String> {
        // Windows' async calls below are waited on here, on a thread of our own, which must join the WinRT apartment first.
        unsafe {
            let _ = RoInitialize(RO_INIT_MULTITHREADED);
        }

        let language = Language::CreateLanguage(&HSTRING::from(lang)).map_err(msg)?;
        let engine = OcrEngine::TryCreateFromLanguage(&language).map_err(|_| {
            format!("Windows can't read this language yet. In Windows Settings, Time & language, Language, add {lang} with OCR support.")
        })?;

        let stream = InMemoryRandomAccessStream::new().map_err(msg)?;
        let writer = DataWriter::CreateDataWriter(&stream).map_err(msg)?;
        writer.WriteBytes(bytes).map_err(msg)?;
        writer.StoreAsync().map_err(msg)?.join().map_err(msg)?;
        writer.FlushAsync().map_err(msg)?.join().map_err(msg)?;
        stream.Seek(0).map_err(msg)?;

        let decoder = BitmapDecoder::CreateAsync(&stream).map_err(msg)?.join().map_err(msg)?;
        let decoded = decoder.GetSoftwareBitmapAsync().map_err(msg)?.join().map_err(msg)?;
        let width = decoded.PixelWidth().map_err(msg)? as u32;
        let height = decoded.PixelHeight().map_err(msg)? as u32;
        let bitmap = if decoded.BitmapPixelFormat().map_err(msg)? == BitmapPixelFormat::Bgra8 {
            decoded
        } else {
            SoftwareBitmap::Convert(&decoded, BitmapPixelFormat::Bgra8).map_err(msg)?
        };

        let result = engine.RecognizeAsync(&bitmap).map_err(msg)?.join().map_err(msg)?;
        let lines_view = result.Lines().map_err(msg)?;
        let mut lines = Vec::new();
        for i in 0..lines_view.Size().map_err(msg)? {
            let line = lines_view.GetAt(i).map_err(msg)?;
            let words = line.Words().map_err(msg)?;
            let (mut left, mut top, mut right, mut bottom) = (f32::MAX, f32::MAX, f32::MIN, f32::MIN);
            let mut any = false;
            for j in 0..words.Size().map_err(msg)? {
                let rect = words.GetAt(j).map_err(msg)?.BoundingRect().map_err(msg)?;
                left = left.min(rect.X);
                top = top.min(rect.Y);
                right = right.max(rect.X + rect.Width);
                bottom = bottom.max(rect.Y + rect.Height);
                any = true;
            }
            if !any {
                continue;
            }
            lines.push(OcrLine {
                x: left,
                y: top,
                w: right - left,
                h: bottom - top,
                text: line.Text().map_err(msg)?.to_string_lossy(),
            });
        }
        Ok(OcrPage { width, height, lines })
    }
}

#[cfg(not(target_os = "windows"))]
mod imp {
    use super::OcrPage;

    pub fn read(_bytes: &[u8], _lang: &str) -> Result<OcrPage, String> {
        Err("Reading text in pages works on Windows only".into())
    }
}

/// Google's web translator: no key and no account. Google can change or block it without notice.
async fn gtx(client: &tauri_plugin_http::reqwest::Client, req: &TranslateRequest) -> Result<Vec<String>, String> {
    let mut out = Vec::with_capacity(req.texts.len());
    for text in &req.texts {
        let response = client
            .get("https://translate.googleapis.com/translate_a/single")
            .query(&[("client", "gtx"), ("sl", req.source.as_str()), ("tl", req.target.as_str()), ("dt", "t"), ("q", text.as_str())])
            .send()
            .await
            .map_err(|e| format!("Google couldn't be reached: {e}"))?;
        let status = response.status();
        let body = response.text().await.map_err(|e| e.to_string())?;
        if !status.is_success() {
            return Err(format!("Google said {}", status.as_u16()));
        }
        let json: serde_json::Value = serde_json::from_str(&body).map_err(|_| "Google sent an unreadable reply".to_string())?;
        let parts = json[0].as_array().ok_or("Google sent no translation")?;
        out.push(parts.iter().filter_map(|p| p[0].as_str()).collect::<String>());
    }
    Ok(out)
}

/// Bilibili's Index-Translate, through its free public API (OpenAI-compatible chat format). No account is needed.
async fn index(client: &tauri_plugin_http::reqwest::Client, req: &TranslateRequest) -> Result<Vec<String>, String> {
    let mut out = Vec::with_capacity(req.texts.len());
    for text in &req.texts {
        let body = serde_json::json!({
            "model": "Index-Translate-35B-A3B",
            "temperature": 0,
            "messages": [{
                "role": "user",
                "content": format!("Translate the following text from {} to {}. Reply with only the translation.\n\n{}", req.source, req.target, text),
            }],
        });
        let response = client
            .post("https://index-translate.bilibili.com/v1/chat/completions")
            .header("Authorization", "Bearer shiorix")
            .header("Content-Type", "application/json")
            .body(body.to_string())
            .send()
            .await
            .map_err(|e| format!("Index-Translate couldn't be reached: {e}"))?;
        let status = response.status();
        let text_body = response.text().await.map_err(|e| e.to_string())?;
        if !status.is_success() {
            return Err(format!("Index-Translate said {}", status.as_u16()));
        }
        let json: serde_json::Value = serde_json::from_str(&text_body).map_err(|_| "Index-Translate sent an unreadable reply".to_string())?;
        let content = json["choices"][0]["message"]["content"].as_str().ok_or("Index-Translate sent no translation")?;
        out.push(content.trim().to_string());
    }
    Ok(out)
}

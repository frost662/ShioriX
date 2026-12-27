//! Downloads Bergamot translation model files for the reader. The webview can't fetch them itself (cross-site limits),
//! so they come through here, are checked against their SHA-256, and are kept on disk so each one is only downloaded once.

use base64::Engine;
use sha2::{Digest, Sha256};
use tauri::Manager;

/// Returns the file at `url` as base64. With a `sha256`, the file is verified and cached by that hash.
#[tauri::command]
pub async fn bergamot_fetch(app: tauri::AppHandle, url: String, sha256: Option<String>) -> Result<String, String> {
    if !url.starts_with("https://") {
        return Err("Translation models must come from a secure (https) address".into());
    }
    let cache = match &sha256 {
        Some(hash) if hash.len() == 64 && hash.chars().all(|c| c.is_ascii_hexdigit()) => {
            let dir = app.path().app_data_dir().map_err(|e| e.to_string())?.join("bergamot");
            let path = dir.join(hash.to_ascii_lowercase());
            Some((dir, path))
        }
        _ => None,
    };

    if let Some((_, path)) = &cache {
        if let Ok(bytes) = std::fs::read(path) {
            return Ok(base64::engine::general_purpose::STANDARD.encode(bytes));
        }
    }

    let response = tauri_plugin_http::reqwest::Client::new()
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("The translation model couldn't be downloaded: {e}"))?;
    if !response.status().is_success() {
        return Err(format!("The translation model couldn't be downloaded ({})", response.status().as_u16()));
    }
    let bytes = response.bytes().await.map_err(|e| e.to_string())?;

    if let Some(hash) = &sha256 {
        let actual: String = Sha256::digest(&bytes).iter().map(|b| format!("{b:02x}")).collect();
        if !actual.eq_ignore_ascii_case(hash) {
            return Err("A translation model file didn't match its checksum, so it was not used".into());
        }
    }
    if let Some((dir, path)) = &cache {
        if std::fs::create_dir_all(dir).is_ok() {
            let _ = std::fs::write(path, &bytes);
        }
    }
    Ok(base64::engine::general_purpose::STANDARD.encode(&bytes))
}

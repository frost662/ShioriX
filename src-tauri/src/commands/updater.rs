//! Updates come only from the releases of the ShioriX repository.

use serde::{Deserialize, Serialize};

const REPO: &str = "frost662/ShioriX";
const INSTALLER_SUFFIX: &str = if cfg!(target_arch = "aarch64") { "_arm64-setup.exe" } else { "_x64-setup.exe" };

#[derive(Deserialize)]
struct Asset {
    name: String,
    browser_download_url: String,
    size: u64,
}

#[derive(Deserialize)]
struct Release {
    tag_name: String,
    body: Option<String>,
    html_url: String,
    #[serde(default)]
    draft: bool,
    #[serde(default)]
    prerelease: bool,
    #[serde(default)]
    assets: Vec<Asset>,
}

#[derive(Serialize)]
pub struct AppUpdate {
    pub version: String,
    pub notes: String,
    pub url: String,
}

/// Only `v1.2.3` (or `1.2.3`) counts; anything else, such as a test build tag, is ignored.
fn parse_version(tag: &str) -> Option<[u64; 3]> {
    let mut parts = tag.strip_prefix('v').unwrap_or(tag).split('.');
    let mut out = [0; 3];
    for slot in &mut out {
        let part = parts.next()?;
        if part.is_empty() || !part.bytes().all(|b| b.is_ascii_digit()) {
            return None;
        }
        *slot = part.parse().ok()?;
    }
    parts.next().is_none().then_some(out)
}

/// The version of a downloaded installer, from its file name.
fn installer_version(name: &str) -> Option<[u64; 3]> {
    parse_version(name.strip_prefix("ShioriX_")?.strip_suffix(INSTALLER_SUFFIX)?)
}

/// Deletes downloaded installers that are already installed. One still open stays until the next launch.
pub fn remove_old_installers(current: &str) {
    let (Some(current), Ok(files)) = (parse_version(current), std::fs::read_dir(std::env::temp_dir())) else {
        return;
    };
    for file in files.flatten() {
        if file.file_name().to_str().and_then(installer_version).is_some_and(|v| v <= current) {
            let _ = std::fs::remove_file(file.path());
        }
    }
}

fn installer(release: &Release) -> Option<&Asset> {
    let prefix = format!("https://github.com/{REPO}/releases/download/");
    release.assets.iter().find(|a| {
        a.name.ends_with(INSTALLER_SUFFIX) && a.browser_download_url.starts_with(&prefix)
    })
}

/// The highest published release above `current` that carries an installer.
fn newest(releases: Vec<Release>, current: &str) -> Option<Release> {
    let current = parse_version(current)?;
    releases
        .into_iter()
        .filter(|r| !r.draft && !r.prerelease && installer(r).is_some())
        .filter_map(|r| parse_version(&r.tag_name).map(|v| (v, r)))
        .filter(|(v, _)| *v > current)
        .max_by_key(|(v, _)| *v)
        .map(|(_, r)| r)
}

fn client() -> Result<tauri_plugin_http::reqwest::Client, String> {
    tauri_plugin_http::reqwest::Client::builder()
        .user_agent("ShioriX")
        .connect_timeout(std::time::Duration::from_secs(15))
        .build()
        .map_err(|e| e.to_string())
}

/// The "latest release" page redirects to its tag and isn't rate limited; it carries no notes or size.
async fn from_release_page() -> Result<Option<Release>, String> {
    let resp = tauri_plugin_http::reqwest::Client::builder()
        .user_agent("ShioriX")
        .redirect(tauri_plugin_http::reqwest::redirect::Policy::none())
        .timeout(std::time::Duration::from_secs(20))
        .build()
        .map_err(|e| e.to_string())?
        .head(format!("https://github.com/{REPO}/releases/latest"))
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !resp.status().is_redirection() {
        return Err(format!("GitHub returned {}", resp.status()));
    }
    Ok(resp.headers().get("location").and_then(|l| l.to_str().ok()).and_then(release_at))
}

fn release_at(location: &str) -> Option<Release> {
    let tag = location.strip_prefix(&format!("https://github.com/{REPO}/releases/tag/"))?;
    let [major, minor, patch] = parse_version(tag)?;
    let name = format!("ShioriX_{major}.{minor}.{patch}{INSTALLER_SUFFIX}");
    Some(Release {
        tag_name: tag.to_string(),
        body: None,
        html_url: location.to_string(),
        draft: false,
        prerelease: false,
        assets: vec![Asset {
            browser_download_url: format!("https://github.com/{REPO}/releases/download/{tag}/{name}"),
            name,
            size: 0,
        }],
    })
}

async fn find_update(app: &tauri::AppHandle) -> Result<Option<Release>, String> {
    let resp = client()?
        .get(format!("https://api.github.com/repos/{REPO}/releases?per_page=100"))
        .timeout(std::time::Duration::from_secs(20))
        .send()
        .await
        .map_err(|e| e.to_string())?;
    let current = app.package_info().version.to_string();
    // GitHub limits anonymous API calls per internet address.
    if matches!(resp.status().as_u16(), 403 | 429) {
        return Ok(newest(from_release_page().await?.into_iter().collect(), &current));
    }
    if !resp.status().is_success() {
        return Err(format!("GitHub API returned {}", resp.status()));
    }
    let releases: Vec<Release> = serde_json::from_str(&resp.text().await.map_err(|e| e.to_string())?)
        .map_err(|e| e.to_string())?;
    Ok(newest(releases, &current))
}

#[tauri::command]
pub async fn check_update(app: tauri::AppHandle) -> Result<Option<AppUpdate>, String> {
    Ok(find_update(&app).await?.map(|r| AppUpdate {
        version: r.tag_name.trim_start_matches('v').to_string(),
        notes: r.body.unwrap_or_default(),
        url: r.html_url,
    }))
}

#[cfg(target_os = "windows")]
pub static PENDING_INSTALLER: std::sync::Mutex<Option<std::path::PathBuf>> = std::sync::Mutex::new(None);

/// Downloads the newest installer; `restart_app` then runs it.
#[tauri::command]
#[cfg_attr(not(target_os = "windows"), allow(unused_variables))]
pub async fn download_update(app: tauri::AppHandle) -> Result<(), String> {
    #[cfg(not(target_os = "windows"))]
    return Err("In-app install is Windows-only.".into());

    #[cfg(target_os = "windows")]
    {
        use std::io::Write;
        use tauri::Emitter;

        #[derive(Clone, Serialize)]
        struct Progress {
            downloaded: u64,
            total: u64,
        }

        let release = find_update(&app).await?.ok_or("There is no newer version")?;
        let asset = installer(&release).ok_or("The release has no installer")?;

        let mut resp = client()?
            .get(&asset.browser_download_url)
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if !resp.status().is_success() {
            return Err(format!("Installer download returned {}", resp.status()));
        }

        // The release page fallback doesn't know the size, so take the server's.
        let total = if asset.size > 0 { asset.size } else { resp.content_length().unwrap_or(0) };

        // Built from the version, not the asset name, so it always stays inside the temp folder.
        let version = parse_version(&release.tag_name).ok_or("Bad release tag")?;
        let path = std::env::temp_dir().join(format!(
            "ShioriX_{}.{}.{}{INSTALLER_SUFFIX}",
            version[0], version[1], version[2]
        ));
        let mut file = std::fs::File::create(&path).map_err(|e| e.to_string())?;
        let mut downloaded = 0u64;
        while let Some(chunk) = resp.chunk().await.map_err(|e| e.to_string())? {
            file.write_all(&chunk).map_err(|e| e.to_string())?;
            downloaded += chunk.len() as u64;
            let _ = app.emit("update-progress", Progress { downloaded, total });
        }
        drop(file);
        if total == 0 || downloaded != total {
            let _ = std::fs::remove_file(&path);
            return Err(format!("Installer download incomplete ({downloaded} of {total} bytes)"));
        }

        *PENDING_INSTALLER.lock().map_err(|e| e.to_string())? = Some(path);
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn release(tag: &str, asset: &str) -> Release {
        Release {
            tag_name: tag.into(),
            body: None,
            html_url: String::new(),
            draft: false,
            prerelease: false,
            assets: vec![Asset {
                name: asset.into(),
                browser_download_url: format!("https://github.com/{REPO}/releases/download/{tag}/{asset}"),
                size: 1,
            }],
        }
    }

    fn exe(tag: &str) -> Release {
        release(tag, &format!("ShioriX{INSTALLER_SUFFIX}"))
    }

    fn pick(releases: Vec<Release>, current: &str) -> Option<String> {
        newest(releases, current).map(|r| r.tag_name)
    }

    #[test]
    fn recognises_only_its_own_installers() {
        assert_eq!(installer_version(&format!("ShioriX_1.2.3{INSTALLER_SUFFIX}")), Some([1, 2, 3]));
        assert_eq!(installer_version(&format!("Other_1.2.3{INSTALLER_SUFFIX}")), None);
        assert_eq!(installer_version("ShioriX_notes.txt"), None);
    }

    #[test]
    fn reads_the_version_from_the_latest_release_page() {
        let page = format!("https://github.com/{REPO}/releases/tag/v1.2.5");
        assert_eq!(pick(release_at(&page).into_iter().collect(), "1.2.4"), Some("v1.2.5".into()));
        assert!(release_at("https://github.com/someone/else/releases/tag/v9.0.0").is_none());
    }

    #[test]
    fn offers_only_newer_versions() {
        assert_eq!(pick(vec![exe("v1.2.0"), exe("v1.10.0"), exe("v1.9.0")], "1.2.0"), Some("v1.10.0".into()));
        assert_eq!(pick(vec![exe("v1.2.0"), exe("v1.1.0")], "1.2.0"), None);
    }

    #[test]
    fn ignores_test_builds_and_releases_without_installer() {
        assert_eq!(pick(vec![exe("android-3"), exe("v2.0.0-beta.1")], "1.2.0"), None);
        assert_eq!(pick(vec![release("v2.0.0", "ShioriX.apk")], "1.2.0"), None);
    }
}

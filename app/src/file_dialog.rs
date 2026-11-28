#[cfg(not(target_os = "android"))]
pub use rfd::FileDialog;

#[cfg(target_os = "android")]
pub struct FileDialog;

#[cfg(target_os = "android")]
impl FileDialog {
    pub fn new() -> Self {
        Self
    }

    pub fn add_filter(self, _name: impl Into<String>, _extensions: &[impl AsRef<str>]) -> Self {
        self
    }

    pub fn set_title(self, _title: impl Into<String>) -> Self {
        self
    }

    pub fn set_file_name(self, _name: impl Into<String>) -> Self {
        self
    }

    pub fn set_directory(self, _path: impl AsRef<std::path::Path>) -> Self {
        self
    }

    pub fn pick_file(self) -> Option<std::path::PathBuf> {
        unavailable()
    }

    pub fn pick_files(self) -> Option<Vec<std::path::PathBuf>> {
        unavailable()
    }

    pub fn pick_folder(self) -> Option<std::path::PathBuf> {
        unavailable()
    }

    pub fn save_file(self) -> Option<std::path::PathBuf> {
        unavailable()
    }
}

#[cfg(target_os = "android")]
fn unavailable<T>() -> Option<T> {
    static WARNING: std::sync::Once = std::sync::Once::new();
    WARNING.call_once(|| log::warn!("Android system file picker is not available"));
    None
}

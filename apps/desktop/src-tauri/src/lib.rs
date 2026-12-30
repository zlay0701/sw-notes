// 本文件负责启动桌面壳：只打开一个窗口加载 uni-app x 的 Web 构建产物，不写业务 Rust。

/// 启动 Tauri 应用；窗口尺寸与前端产物路径由 tauri.conf.json 配置。
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .run(tauri::generate_context!())
        .expect("启动 sw-notes 桌面壳失败");
}

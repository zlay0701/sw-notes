// 本文件负责 Tauri 2 进程入口，仅调用 lib.rs 中的 run()。
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    sw_notes_desktop_lib::run()
}

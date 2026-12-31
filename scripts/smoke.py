#!/usr/bin/env python3
"""sw-notes 后端冒烟测试：health -> 注册 -> 建文件夹 -> 建笔记 -> 搜索 -> 冲突 -> 插图 -> 回收站 -> 恢复 -> 轮换 -> 登出。

只使用 Python 标准库，可在 Windows / Linux 直接运行。
用法：BASE_URL=http://127.0.0.1:8080 python scripts/smoke.py
安全约束：不读写 .env，不打印任何 token 或口令；账号与口令均为随机临时值。
"""

import base64
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE_URL = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
# 1x1 合法 PNG，仅用于验证上传魔数校验与签名换链
SAMPLE_PNG = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg=="
)


def raw_request(method, path, data=None, headers=None, expect_status=200):
    """发送原始请求并返回解析后的响应体（204 返回 None）。"""
    req = urllib.request.Request(BASE_URL + path, data=data, headers=headers or {}, method=method)
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            status, raw = resp.status, resp.read()
    except urllib.error.HTTPError as err:
        status, raw = err.code, err.read()
    result = json.loads(raw.decode("utf-8")) if raw else None
    if status != expect_status:
        # 只输出错误码与提示，不输出 token
        raise AssertionError(f"{method} {path} 期望 {expect_status}，实际 {status}：{result}")
    return result


def request(method, path, body=None, token=None, expect_status=200):
    """发送一个 JSON 请求并返回解析后的响应体。"""
    headers = {}
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    if token:
        headers["Authorization"] = "Bearer " + token
    return raw_request(method, path, data=data, headers=headers, expect_status=expect_status)


def upload_png(token, note_id):
    """以 multipart/form-data 上传样例 PNG（字段名 file，附带 noteId）。"""
    boundary = "----swnotesSmokeBoundary" + uuid.uuid4().hex
    body = (
        f"--{boundary}\r\n"
        'Content-Disposition: form-data; name="file"; filename="smoke.png"\r\n'
        "Content-Type: image/png\r\n\r\n"
    ).encode("ascii") + SAMPLE_PNG + f"\r\n--{boundary}--\r\n".encode("ascii")
    return raw_request(
        "POST", "/api/attachments?noteId=" + note_id,
        data=body,
        headers={
            "Authorization": "Bearer " + token,
            "Content-Type": "multipart/form-data; boundary=" + boundary,
        },
    )


def main():
    """顺序执行冒烟流程，全部通过时打印每个节点的结果。"""
    print("目标服务：", BASE_URL)

    health = request("GET", "/api/health")
    assert health.get("status") == "ok", health
    print("OK  health ->", health.get("version"))

    suffix = uuid.uuid4().hex[:12]
    username = "smoke_" + suffix
    password = "Smoke-" + suffix + "-Pass"
    tokens = request("POST", "/api/auth/register", {"username": username, "password": password})
    token = tokens["accessToken"]
    refresh_token = tokens["refreshToken"]
    assert refresh_token, "缺少 refreshToken"
    print("OK  register ->", username)

    me = request("GET", "/api/auth/me", token=token)
    assert me["username"] == username, me
    print("OK  me")

    folder = request("POST", "/api/folders", {"name": "冒烟文件夹"}, token=token)
    print("OK  folder ->", folder["id"])

    note = request(
        "POST", "/api/notes",
        {"folderId": folder["id"], "contentMd": "# 冒烟标题\n唯一词甲 唯一词乙"},
        token=token,
    )
    note_id = note["id"]
    assert note["title"] == "冒烟标题" and note["version"] == 1, note
    print("OK  create note ->", note_id)

    q = urllib.parse.quote("唯一词甲 唯一词乙")
    found = request("GET", "/api/notes?scope=all&q=" + q, token=token)
    assert found["total"] == 1, found
    print("OK  search -> total =", found["total"])

    saved = request(
        "PUT", "/api/notes/" + note_id,
        {"contentMd": "# 修改后标题\n唯一词甲 唯一词丙", "folderId": folder["id"], "version": 1},
        token=token,
    )
    assert saved["version"] == 2, saved
    print("OK  save -> version =", saved["version"])

    conflict = request(
        "PUT", "/api/notes/" + note_id,
        {"contentMd": "旧版本覆盖", "folderId": folder["id"], "version": 1},
        token=token, expect_status=409,
    )
    assert conflict["code"] == "VERSION_CONFLICT" and conflict["latestNote"]["version"] == 2, conflict
    print("OK  version conflict -> 409")

    request("PATCH", "/api/notes/" + note_id + "/pin", {"pinned": True}, token=token, expect_status=204)
    request("PATCH", "/api/notes/" + note_id + "/favorite", {"favorite": True}, token=token, expect_status=204)
    print("OK  pin / favorite")

    uploaded = upload_png(token, note_id)
    assert uploaded["id"] and uploaded["width"] == 1 and uploaded["height"] == 1, uploaded
    resolved = request("POST", "/api/attachments/resolve", {"ids": [uploaded["id"]]}, token=token)
    assert uploaded["id"] in resolved and "sig=" in resolved[uploaded["id"]]["url"], resolved
    print("OK  upload + resolve ->", uploaded["id"])

    request("DELETE", "/api/notes/" + note_id, token=token, expect_status=204)
    trash = request("GET", "/api/notes?scope=trash", token=token)
    assert trash["total"] == 1, trash
    print("OK  soft delete -> trash total =", trash["total"])

    restored = request("POST", "/api/notes/" + note_id + "/restore", token=token)
    assert restored["deletedAt"] is None, restored
    print("OK  restore")

    request("DELETE", "/api/folders/" + str(folder["id"]), token=token, expect_status=204)
    after_folder_delete = request("GET", "/api/notes/" + note_id, token=token)
    assert after_folder_delete["folderId"] is None, after_folder_delete
    print("OK  delete folder -> note moved to uncategorized")

    rotated = request("POST", "/api/auth/refresh", {"refreshToken": refresh_token})
    assert rotated["accessToken"] and rotated["refreshToken"] != refresh_token, "refresh 未轮换"
    old_refresh = refresh_token
    token = rotated["accessToken"]
    refresh_token = rotated["refreshToken"]
    request("POST", "/api/auth/refresh", {"refreshToken": old_refresh}, expect_status=401)
    print("OK  refresh rotation -> old refresh revoked")

    request("POST", "/api/auth/logout", {"refreshToken": refresh_token}, token=token)
    request("POST", "/api/auth/refresh", {"refreshToken": refresh_token}, expect_status=401)
    print("OK  logout -> refresh revoked")

    print("SMOKE PASSED")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("SMOKE FAILED:", exc, file=sys.stderr)
        sys.exit(1)

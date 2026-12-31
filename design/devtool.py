#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
aireturn_sync.py —— 读取 aireturn.json，把 AI 的增量代码更改同步到工作目录。

设计要点：
  * 增量优先：patch 用 search/replace 块，AI 不需要重写整个文件。
  * 原子性  ：所有改动先在内存（VirtualFS）里演算，全部成功才落盘。
  * 安全    ：路径必须落在 --root 内，拒绝绝对路径与路径穿越。
              递归删除目录需要显式 --allow-rmdir-recursive。
  * 可预览  ：--dry-run 只演算不写盘。
  * 回传 AI ：执行完的完整结果（操作列表 / read 内容 / diff / 警告）
              自动复制到剪贴板，失败时也复制，便于 AI 下一轮纠错。

新增 op：
  mkdir   创建目录（自动创建父目录）
  rmdir   删除目录（recursive 需 --allow-rmdir-recursive）
  move    移动/重命名文件
  copy    复制文件
  read    读取文件（不修改），内容作为"给 AI 的回复"进入结果与剪贴板

用法示例：
    python aireturn_sync.py --file aireturn.json --dry-run
    python aireturn_sync.py --file aireturn.json --backup-dir .bak --strict
    python aireturn_sync.py --file aireturn.json --result-file result.txt
"""

import argparse
import difflib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
from datetime import datetime
from pathlib import Path
from types import SimpleNamespace

SCHEMA_VERSION = 1
ALL_OPS = {
    "create", "replace", "delete", "patch", "append", "prepend",
    "mkdir", "rmdir", "move", "copy", "read",
}
FILE_WRITE_OPS = {"create", "replace", "append", "prepend", "patch", "delete"}


# --------------------------------------------------------------------------- #
# 异常与工具函数
# --------------------------------------------------------------------------- #
class SyncError(Exception):
    """所有可预期的失败都抛这个，便于统一回滚与提示。"""


def to_lf(s: str) -> str:
    return s.replace("\r\n", "\n").replace("\r", "\n")


def _rstrip(s: str) -> str:
    return s.rstrip()


def require_str(obj, key, label):
    if key not in obj:
        raise SyncError(f"{label}: 缺少 `{key}` 字段")
    val = obj[key]
    if not isinstance(val, str):
        raise SyncError(f"{label}: `{key}` 必须是字符串，收到 {type(val).__name__}")
    return val


def resolve_target(root: Path, rel_path) -> Path:
    if not isinstance(rel_path, str) or not rel_path.strip():
        raise SyncError("`path` 字段为空或不是字符串")
    p = Path(rel_path)
    if p.is_absolute() or p.drive:
        raise SyncError(f"不允许绝对路径: {rel_path}")
    target = (root / p).resolve()
    try:
        target.relative_to(root)
    except ValueError:
        raise SyncError(f"路径越界（不在工作目录内）: {rel_path}")
    if target == root:
        raise SyncError(f"`path` 指向工作目录本身: {rel_path}")
    return target


def read_text(path: Path):
    if not path.exists():
        raise SyncError(f"文件不存在: {path}")
    if not path.is_file():
        raise SyncError(f"不是普通文件: {path}")
    try:
        with open(path, "r", encoding="utf-8", newline="") as f:
            raw = f.read()
    except UnicodeDecodeError:
        raise SyncError(f"文件不是 UTF-8 文本，拒绝处理: {path}")
    nl = "\r\n" if "\r\n" in raw else "\n"
    return raw.replace("\r\n", "\n"), nl


def write_text(path: Path, text: str, newline: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    data = text if newline == "\n" else text.replace("\n", newline)
    fd, tmp = tempfile.mkstemp(dir=str(path.parent), prefix=".aireturn_", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="") as f:
            f.write(data)
        os.replace(tmp, str(path))
    except BaseException:
        if os.path.exists(tmp):
            try:
                os.unlink(tmp)
            except OSError:
                pass
        raise


def _is_under(p: Path, d: Path) -> bool:
    try:
        p.relative_to(d)
        return True
    except ValueError:
        return False


# --------------------------------------------------------------------------- #
# search / replace 匹配
# --------------------------------------------------------------------------- #
def find_matches_exact(text: str, search: str):
    out, start = [], 0
    while True:
        i = text.find(search, start)
        if i == -1:
            return out
        out.append((i, i + len(search)))
        start = i + len(search)


def find_matches_fuzzy(text: str, search: str):
    trailing_nl = search.endswith("\n")
    body = search[:-1] if trailing_nl else search

    t_lines = text.split("\n")
    s_lines = [_rstrip(x) for x in body.split("\n")]
    n = len(s_lines)
    if n == 0 or n > len(t_lines):
        return []

    offsets, pos = [], 0
    for line in t_lines:
        offsets.append(pos)
        pos += len(line) + 1

    matches = []
    for i in range(len(t_lines) - n + 1):
        if all(_rstrip(t_lines[i + j]) == s_lines[j] for j in range(n)):
            start = offsets[i]
            end = offsets[i + n - 1] + len(t_lines[i + n - 1])
            if trailing_nl:
                end = min(end + 1, len(text))
            matches.append((start, end))
    return matches


# --------------------------------------------------------------------------- #
# 内存文件系统
# --------------------------------------------------------------------------- #
class VirtualFS:
    def __init__(self, root: Path):
        self.root = root
        self.base = {}           # 原始内容（None = 原本不存在）
        self.cur = {}            # 演算后内容（None = 已删除）
        self.newlines = {}
        self.dirs_to_create = set()
        self.dirs_to_remove = {}  # Path -> {"recursive": bool}
        self.reads = []           # 供结果回传给 AI

    # ---- 路径与文件 ----
    def target(self, rel_path) -> Path:
        return resolve_target(self.root, rel_path)

    def _load(self, t: Path) -> None:
        if t in self.cur:
            return
        if t.exists() and t.is_file():
            text, nl = read_text(t)
            self.base[t] = text
            self.cur[t] = text
            self.newlines[t] = nl
        else:
            self.base[t] = None
            self.cur[t] = None
            self.newlines[t] = "\n"

    def exists(self, t: Path) -> bool:
        self._load(t)
        return self.cur[t] is not None

    def get(self, t: Path) -> str:
        self._load(t)
        if self.cur[t] is None:
            raise SyncError(f"文件不存在: {t}")
        return self.cur[t]

    def set(self, t: Path, text: str, newline_style=None) -> None:
        self._load(t)
        if self.base[t] is None and newline_style:
            self.newlines[t] = newline_style
        self.cur[t] = text

    def remove(self, t: Path) -> None:
        self._load(t)
        self.cur[t] = None

    def newline_of(self, t: Path) -> str:
        self._load(t)
        return self.newlines.get(t, "\n")

    def changed_paths(self):
        return sorted((t for t in self.cur if self.cur[t] != self.base[t]), key=str)

    def rel(self, t: Path) -> str:
        return str(t.relative_to(self.root)).replace(os.sep, "/")

    # ---- 目录 ----
    def schedule_mkdir(self, d: Path) -> None:
        if d.exists() and d.is_dir():
            # 若之前被排入删除，撤销删除
            self.dirs_to_remove.pop(d, None)
            return
        self.dirs_to_create.add(d)

    def schedule_rmdir(self, d: Path, recursive: bool) -> None:
        if not recursive and not self._dir_is_empty_vfs(d):
            raise SyncError(
                f"目录非空，拒绝删除: {d}"
                f"（可设置 recursive:true 并启用 --allow-rmdir-recursive）"
            )
        self.dirs_to_create.discard(d)
        if recursive:
            # 虚拟状态里把该目录下所有文件也清掉，保证后续 read 语义一致
            for t in list(self.cur.keys()):
                if t != d and _is_under(t, d):
                    self.cur[t] = None
            for dd in list(self.dirs_to_create):
                if dd != d and _is_under(dd, d):
                    self.dirs_to_create.discard(dd)
        self.dirs_to_remove[d] = {"recursive": recursive}

    def _dir_is_empty_vfs(self, d: Path) -> bool:
        # 虚拟新增的文件
        for t, c in self.cur.items():
            if c is not None and t != d and _is_under(t, d):
                if not (t.exists() and t.is_file() and self.base.get(t) == c):
                    return False
        # 磁盘上的文件（未被虚拟删除的）
        if d.exists() and d.is_dir():
            for entry in d.iterdir():
                if entry.is_dir():
                    if entry in self.dirs_to_remove:
                        continue
                    if not self._dir_is_empty_vfs(entry):
                        return False
                else:
                    if entry not in self.cur:
                        self._load(entry)
                    if self.cur.get(entry) is not None:
                        return False
        # 虚拟新增的子目录
        for dd in self.dirs_to_create:
            if dd != d and _is_under(dd, d):
                return False
        return True

    # ---- 落盘 ----
    def commit(self):
        written, deleted = [], []
        # 1. 创建目录（浅→深）
        for d in sorted(self.dirs_to_create, key=lambda p: len(p.parts)):
            d.mkdir(parents=True, exist_ok=True)
        # 2. 写/删文件
        for t in self.changed_paths():
            new = self.cur[t]
            if new is None:
                if t.exists():
                    t.unlink()
                    deleted.append(t)
            else:
                write_text(t, new, self.newlines.get(t, "\n"))
                written.append(t)
        # 3. 删除目录（深→浅）
        for d in sorted(self.dirs_to_remove, key=lambda p: -len(p.parts)):
            if not (d.exists() and d.is_dir()):
                continue
            if self.dirs_to_remove[d]["recursive"]:
                shutil.rmtree(str(d))
            else:
                os.rmdir(str(d))
        return written, deleted


# --------------------------------------------------------------------------- #
# 单个 change 的应用
# --------------------------------------------------------------------------- #
def apply_change(vfs: VirtualFS, change, opts) -> dict:
    if not isinstance(change, dict):
        raise SyncError(f"change 必须是对象，收到 {type(change).__name__}")
    op = change.get("op")
    if not isinstance(op, str):
        raise SyncError("change 缺少字符串类型的 `op` 字段")
    op = op.strip().lower()
    if op not in ALL_OPS:
        raise SyncError(f"不支持的 op: {op!r}，可选 {sorted(ALL_OPS)}")

    target = vfs.target(change.get("path"))
    label = vfs.rel(target)
    create_if_missing = bool(change.get("create_if_missing"))

    # ---------- create ----------
    if op == "create":
        content = to_lf(require_str(change, "content", label))
        if vfs.exists(target):
            if change.get("overwrite") or opts.force:
                opts.warn(f"{label}: create 覆盖了已存在的文件")
            else:
                raise SyncError(
                    f"{label}: create 失败，文件已存在"
                    f"（如需覆盖，设置 \"overwrite\": true 或 --force）"
                )
        vfs.set(target, content)
        return {"op": op, "status": "ok", "detail": label}

    # ---------- replace ----------
    if op == "replace":
        content = to_lf(require_str(change, "content", label))
        if not vfs.exists(target) and not create_if_missing:
            raise SyncError(f"{label}: replace 失败，文件不存在（可设 create_if_missing:true）")
        vfs.set(target, content)
        return {"op": op, "status": "ok", "detail": label}

    # ---------- delete ----------
    if op == "delete":
        if not vfs.exists(target):
            if change.get("ignore_missing"):
                opts.warn(f"{label}: delete 跳过，文件本就不存在")
                return {"op": op, "status": "ok", "detail": f"{label} (skipped)"}
            raise SyncError(f"{label}: delete 失败，文件不存在")
        vfs.remove(target)
        return {"op": op, "status": "ok", "detail": label}

    # ---------- append / prepend ----------
    if op in ("append", "prepend"):
        content = to_lf(require_str(change, "content", label))
        if vfs.exists(target):
            text = vfs.get(target)
        elif create_if_missing:
            text = ""
        else:
            raise SyncError(f"{label}: {op} 失败，文件不存在（可设 create_if_missing:true）")
        new_text = text + content if op == "append" else content + text
        vfs.set(target, new_text)
        return {"op": op, "status": "ok", "detail": label}

    # ---------- patch ----------
    if op == "patch":
        edits = change.get("edits")
        if not isinstance(edits, list) or not edits:
            raise SyncError(f"{label}: patch 需要非空的 `edits` 数组")
        if not vfs.exists(target):
            raise SyncError(f"{label}: patch 失败，文件不存在")
        text = vfs.get(target)
        replace_all = bool(change.get("replace_all"))
        for idx, edit in enumerate(edits, 1):
            tag = f"{label} edit#{idx}"
            if not isinstance(edit, dict):
                raise SyncError(f"{tag}: 必须是对象")
            search = to_lf(require_str(edit, "search", tag))
            replace = to_lf(require_str(edit, "replace", tag))
            if not search:
                raise SyncError(f"{tag}: `search` 不能为空")
            matches = find_matches_exact(text, search)
            if not matches and not opts.no_fuzzy:
                matches = find_matches_fuzzy(text, search)
                if matches:
                    opts.warn(f"{tag}: 精确匹配失败，退化为容错匹配（忽略行尾空白）")
            if not matches:
                raise SyncError(
                    f"{tag}: 未找到 search 内容，请确认它与文件现有内容一致。\n"
                    f"----- search 原文 -----\n{search}\n-----------------------"
                )
            if len(matches) > 1 and not replace_all:
                raise SyncError(
                    f"{tag}: search 匹配到 {len(matches)} 处，不唯一。"
                    f"请补充上下文使其唯一，或设置 \"replace_all\": true"
                )
            for s, e in sorted(matches, reverse=True):
                text = text[:s] + replace + text[e:]
        vfs.set(target, text)
        return {"op": op, "status": "ok", "detail": f"{label} ({len(edits)} 处)"}

    # ---------- mkdir ----------
    if op == "mkdir":
        vfs.schedule_mkdir(target)
        return {"op": op, "status": "ok", "detail": label + "/"}

    # ---------- rmdir ----------
    if op == "rmdir":
        if not (target.exists() and target.is_dir()):
            if change.get("ignore_missing"):
                opts.warn(f"{label}: rmdir 跳过，目录本就不存在")
                return {"op": op, "status": "ok", "detail": f"{label}/ (skipped)"}
            raise SyncError(f"{label}: rmdir 失败，目录不存在")
        recursive = bool(change.get("recursive"))
        if recursive and not opts.allow_rmdir_recursive:
            raise SyncError(
                f"{label}: recursive rmdir 需要 CLI 参数 --allow-rmdir-recursive"
            )
        vfs.schedule_rmdir(target, recursive)
        suffix = " (recursive)" if recursive else ""
        return {"op": op, "status": "ok", "detail": label + "/" + suffix}

    # ---------- move / copy ----------
    if op in ("move", "copy"):
        dest = vfs.target(change.get("dest"))
        dest_label = vfs.rel(dest)
        if not vfs.exists(target):
            if change.get("ignore_missing"):
                opts.warn(f"{label}: {op} 跳过，源文件不存在")
                return {"op": op, "status": "ok", "detail": f"{label} (skipped)"}
            raise SyncError(f"{label}: {op} 失败，源文件不存在")
        if vfs.exists(dest) and not change.get("overwrite") and not opts.force:
            raise SyncError(
                f"{dest_label}: {op} 失败，目标已存在"
                f"（如需覆盖，设置 \"overwrite\": true 或 --force）"
            )
        content = vfs.get(target)
        # 目标原本不存在时继承源的换行风格
        if not vfs.exists(dest):
            vfs.set(dest, content, newline_style=vfs.newline_of(target))
        else:
            vfs.set(dest, content)
        if op == "move":
            vfs.remove(target)
            return {"op": op, "status": "ok", "detail": f"{label} -> {dest_label}"}
        return {"op": op, "status": "ok", "detail": f"{label} => {dest_label}"}

    # ---------- read ----------
    if op == "read":
        max_bytes = change.get("max_bytes")
        if max_bytes is None:
            max_bytes = opts.max_read_bytes
        try:
            max_bytes = int(max_bytes)
        except (TypeError, ValueError):
            raise SyncError(f"{label}: `max_bytes` 必须是整数")
        if max_bytes <= 0:
            max_bytes = None  # 0 或负数 = 不限

        if not vfs.exists(target):
            if change.get("ignore_missing"):
                vfs.reads.append({"path": label, "content": None, "error": "file not found"})
                return {"op": op, "status": "ok", "detail": f"{label} (not found, ignored)"}
            raise SyncError(f"{label}: read 失败，文件不存在")

        content = vfs.get(target)
        total_bytes = len(content.encode("utf-8"))
        total_lines = len(content.splitlines())
        truncated = False
        if max_bytes is not None and total_bytes > max_bytes:
            content = content.encode("utf-8")[:max_bytes].decode("utf-8", "ignore")
            truncated = True
        vfs.reads.append({
            "path": label,
            "content": content,
            "total_bytes": total_bytes,
            "total_lines": total_lines,
            "truncated": truncated,
        })
        suffix = ", truncated" if truncated else ""
        return {
            "op": op, "status": "ok",
            "detail": f"{label} ({total_lines} lines, {total_bytes} bytes{suffix})",
        }

    raise SyncError(f"未实现的 op: {op}")


# --------------------------------------------------------------------------- #
# 输入 / 结果 / 备份 / 剪贴板
# --------------------------------------------------------------------------- #
def load_changes(jf: Path):
    try:
        text = jf.read_text(encoding="utf-8")
    except OSError as e:
        raise SyncError(f"读取 {jf} 失败: {e}")
    try:
        data = json.loads(text)
    except json.JSONDecodeError as e:
        raise SyncError(f"JSON 解析失败（第 {e.lineno} 行第 {e.colno} 列）: {e.msg}")

    if isinstance(data, list):
        changes = data
    elif isinstance(data, dict):
        changes = data.get("changes")
        if changes is None:
            raise SyncError("顶层对象缺少 `changes` 字段")
    else:
        raise SyncError("顶层必须是对象或数组")
    if not isinstance(changes, list):
        raise SyncError("`changes` 必须是数组")
    if not changes:
        raise SyncError("`changes` 为空，没有任何更改")
    return changes


def build_diffs(vfs: VirtualFS) -> str:
    out = []
    for t in vfs.changed_paths():
        rel = vfs.rel(t)
        old = vfs.base[t] or ""
        new = vfs.cur[t] or ""
        if old == new:
            continue
        d = "".join(difflib.unified_diff(
            old.splitlines(keepends=True),
            new.splitlines(keepends=True),
            fromfile=f"a/{rel}",
            tofile=f"b/{rel}",
            n=3,
        ))
        if d and not d.endswith("\n"):
            d += "\n"
        if d:
            out.append(d)
    return "".join(out)


def backup_files(vfs: VirtualFS, backup_root: Path) -> int:
    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    count = 0
    for t in vfs.changed_paths():
        if vfs.base[t] is None:
            continue
        dst = backup_root / stamp / t.relative_to(vfs.root)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(str(t), str(dst))
        count += 1
    return count


def _copy_linux(data: bytes):
    """Linux：优先 Wayland，其次 X11。关键点：
    - wl-copy / xclip 默认会 fork 后台进程持有剪贴板，run 可安全返回；
    - xsel 必须 --keep 并且不能等它退出，用 Popen 后台持有。
    """
    # Wayland
    if os.environ.get("WAYLAND_DISPLAY") and shutil.which("wl-copy"):
        try:
            r = subprocess.run(
                ["wl-copy"], input=data, timeout=5,
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            )
            if r.returncode == 0:
                return True, "wl-copy"
        except (OSError, subprocess.SubprocessError):
            pass

    # X11: xclip
    if shutil.which("xclip"):
        try:
            r = subprocess.run(
                ["xclip", "-selection", "clipboard"],
                input=data, timeout=5,
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            )
            if r.returncode == 0:
                return True, "xclip"
        except (OSError, subprocess.SubprocessError):
            pass

    # X11: xsel（--keep 会阻塞，必须后台持有，不能 wait）
    if shutil.which("xsel"):
        try:
            p = subprocess.Popen(
                ["xsel", "--clipboard", "--input", "--keep"],
                stdin=subprocess.PIPE,
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            )
            try:
                p.stdin.write(data)
                p.stdin.close()
            except (BrokenPipeError, OSError):
                return False, ""
            # 故意不 wait：让 xsel 在后台继续持有 selection
            return True, "xsel"
        except OSError:
            pass

    return False, ""


def _copy_with_tk(text: str):
    """tkinter 兜底。Linux 上必须让窗口活一小会儿，否则剪贴板会丢。"""
    import tkinter
    r = tkinter.Tk()
    r.withdraw()
    r.clipboard_clear()
    r.clipboard_append(text)
    r.update()
    if sys.platform.startswith("linux"):
        # 窗口销毁 = 剪贴板持有者消失。给 300ms 让目标程序来取。
        r.after(300, r.destroy)
        r.mainloop()
    else:
        r.update()
        r.destroy()
    return True, "tkinter"


def copy_to_clipboard(text: str):
    """返回 (success, method)。按可靠性依次尝试。"""
    data = text.encode("utf-8")

    # 1. pyperclip（内部已经按平台选对工具，最省心）
    try:
        import pyperclip  # type: ignore
        pyperclip.copy(text)
        return True, "pyperclip"
    except Exception:
        pass

    # 2. 平台原生
    if sys.platform == "darwin":
        # pbcopy 写入 NSPasteboard 与进程无关，run 安全
        try:
            r = subprocess.run(
                ["pbcopy"], input=data, timeout=5,
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            )
            if r.returncode == 0:
                return True, "pbcopy"
        except (OSError, subprocess.SubprocessError):
            pass

    elif sys.platform.startswith("linux"):
        ok, how = _copy_linux(data)
        if ok:
            return True, how

    elif sys.platform == "win32":
        # PowerShell Set-Clipboard：UTF-8 友好，Win8+ 可用
        try:
            r = subprocess.run(
                ["powershell", "-NoProfile", "-NonInteractive",
                 "-Command", "Set-Clipboard -Value ([Console]::In.ReadToEnd())"],
                input=data, timeout=10,
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            )
            if r.returncode == 0:
                return True, "powershell"
        except (OSError, subprocess.SubprocessError):
            pass

    # 3. tkinter 兜底
    try:
        return _copy_with_tk(text)
    except Exception:
        pass

    return False, ""


def build_result_text(vfs: VirtualFS, ops_results, status, error, mode,
                      elapsed, wrote, deleted, warnings, no_diff) -> str:
    lines = []
    lines.append("=" * 60)
    lines.append("aireturn sync result")
    lines.append("=" * 60)
    lines.append(f"status: {status}")
    lines.append(f"mode:   {mode}")
    lines.append(f"root:   {vfs.root}")
    if error:
        lines.append(f"error:  {error}")
    ok_count = sum(1 for r in ops_results if r.get("status") == "ok")
    fail_count = len(ops_results) - ok_count
    lines.append(f"changes: {len(ops_results)} total, {ok_count} ok, {fail_count} failed")
    lines.append(f"elapsed: {elapsed:.3f}s")
    lines.append("")

    # operations
    lines.append("## operations")
    if not ops_results:
        lines.append("(none)")
    for i, r in enumerate(ops_results, 1):
        mark = "OK  " if r.get("status") == "ok" else "FAIL"
        lines.append(f"[{i}] {mark} {r.get('op', '?'):<7} {r.get('detail', '')}")
        if r.get("status") != "ok" and r.get("error"):
            lines.append(f"         {r['error']}")
    lines.append("")

    # reads
    if vfs.reads:
        lines.append("## reads")
        for r in vfs.reads:
            lines.append(f"### {r['path']}")
            if r.get("content") is None:
                lines.append(f"(unavailable: {r.get('error', 'unknown')})")
                lines.append("")
                continue
            if r.get("truncated"):
                shown = len(r["content"].encode("utf-8"))
                lines.append(
                    f"# truncated: showing first {shown} of {r['total_bytes']} bytes"
                )
            lines.append("<<<FILE")
            body = r["content"]
            if body and not body.endswith("\n"):
                body += "\n"
            lines.append(body.rstrip("\n"))
            lines.append(">>>")
            lines.append("")

    # diff
    if not no_diff:
        d = build_diffs(vfs)
        if d:
            lines.append("## diff")
            if not d.endswith("\n"):
                d += "\n"
            lines.append(d.rstrip("\n"))
            lines.append("")

    # summary
    lines.append("## summary")
    n_write = sum(1 for t in vfs.changed_paths() if vfs.cur[t] is not None)
    n_delete = sum(1 for t in vfs.changed_paths() if vfs.cur[t] is None)
    if status == "ok" and mode == "apply":
        lines.append(f"files written: {len(wrote)}")
        lines.append(f"files deleted: {len(deleted)}")
    else:
        lines.append(f"planned writes: {n_write}")
        lines.append(f"planned deletes: {n_delete}")
    if vfs.dirs_to_create:
        verb = "created dirs" if status == "ok" and mode == "apply" else "planned mkdirs"
        lines.append(f"{verb}: {len(vfs.dirs_to_create)}")
        for d in sorted(vfs.dirs_to_create, key=lambda p: len(p.parts)):
            lines.append(f"  + {vfs.rel(d)}/")
    if vfs.dirs_to_remove:
        verb = "removed dirs" if status == "ok" and mode == "apply" else "planned rmdirs"
        lines.append(f"{verb}: {len(vfs.dirs_to_remove)}")
        for d in sorted(vfs.dirs_to_remove, key=lambda p: -len(p.parts)):
            suffix = " (recursive)" if vfs.dirs_to_remove[d]["recursive"] else ""
            lines.append(f"  - {vfs.rel(d)}/{suffix}")

    if warnings:
        lines.append("")
        lines.append("## warnings")
        for w in warnings:
            lines.append(f"- {w}")

    return "\n".join(lines) + "\n"


# --------------------------------------------------------------------------- #
# CLI
# --------------------------------------------------------------------------- #
def parse_args(argv=None):
    p = argparse.ArgumentParser(
        description="读取 aireturn.json，把 AI 的增量代码更改同步到工作目录，"
                    "执行结果自动复制到剪贴板（便于回传给 AI）。",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__,
    )
    p.add_argument("--root", default=".", help="工作目录（所有 path 相对于它），默认当前目录")
    p.add_argument("--file", default="aireturn.json", help="aireturn.json 路径，默认 ./aireturn.json")
    p.add_argument("--dry-run", action="store_true", help="只演算并输出结果，不写盘")
    p.add_argument("--no-diff", action="store_true", help="结果中不包含 unified diff")
    p.add_argument("--force", action="store_true", help="允许 create/move/copy 覆盖已存在目标")
    p.add_argument("--no-fuzzy", action="store_true", help="patch 禁用容错匹配（默认允许忽略行尾空白）")
    p.add_argument("--strict", action="store_true", help="出现任何警告即中止且不写盘")
    p.add_argument("--backup-dir", default=None, help="改动前把原文件备份到此目录")
    p.add_argument("--result-file", default=None, help="把完整结果同时写入此文件")
    p.add_argument("--no-clipboard", action="store_true", help="不把结果复制到剪贴板")
    p.add_argument("--allow-rmdir-recursive", action="store_true",
                   help="允许 rmdir recursive 递归删除整个目录（高风险，需显式开启）")
    p.add_argument("--max-read-bytes", type=int, default=200_000,
                   help="单个 read 最多输出多少字节（默认 200000，0 表示不限）")
    p.add_argument("--quiet", action="store_true", help="安静模式（不打印每步进度）")
    return p.parse_args(argv)


def main(argv=None) -> int:
    args = parse_args(argv)
    t0 = time.time()

    root = Path(args.root)
    if not root.is_dir():
        print(f"[error] 工作目录不存在: {root}", file=sys.stderr)
        return 1
    root = root.resolve()

    jf = Path(args.file)
    if not jf.is_absolute():
        if (root / jf).is_file():
            jf = root / jf
        elif jf.is_file():
            jf = jf.resolve()
        else:
            jf = root / jf
    if not jf.is_file():
        print(f"[error] 找不到更改文件: {jf}", file=sys.stderr)
        return 1

    # 早期错误（解析失败等）只打印，不复制到剪贴板
    try:
        changes = load_changes(jf)
    except SyncError as e:
        print(f"[error] {e}", file=sys.stderr)
        return 1

    warnings = []

    def warn(msg: str) -> None:
        warnings.append(msg)
        print(f"[warn] {msg}", file=sys.stderr)

    opts = SimpleNamespace(
        force=args.force,
        no_fuzzy=args.no_fuzzy,
        allow_rmdir_recursive=args.allow_rmdir_recursive,
        max_read_bytes=args.max_read_bytes,
        warn=warn,
    )
    vfs = VirtualFS(root)
    ops_results = []
    status, error = "ok", None
    wrote, deleted = [], []

    ch = None
    try:
        total = len(changes)
        for i, ch in enumerate(changes, 1):
            r = apply_change(vfs, ch, opts)
            ops_results.append(r)
            if not args.quiet:
                print(f"[{i}/{total}] {r['op']:<7} {r['detail']}", file=sys.stderr)
    except SyncError as e:
        status, error = "failed", str(e)
        cur_op = ch.get("op", "?") if isinstance(ch, dict) else "?"
        ops_results.append({
            "op": cur_op, "status": "fail", "detail": "",
            "error": str(e),
        })

    if status == "ok" and args.strict and warnings:
        status, error = "strict-abort", f"存在 {len(warnings)} 条警告，--strict 模式中止"

    mode = "dry-run" if args.dry_run else "apply"

    if status == "ok" and mode == "apply":
        if args.backup_dir:
            n = backup_files(vfs, Path(args.backup_dir))
            print(f"[backup] 已备份 {n} 个文件到 {args.backup_dir}", file=sys.stderr)
        try:
            wrote, deleted = vfs.commit()
        except (OSError, SyncError) as e:
            status, error = "failed", f"落盘阶段失败: {e}"

    elapsed = time.time() - t0
    text = build_result_text(
        vfs, ops_results, status, error, mode, elapsed,
        wrote, deleted, warnings, args.no_diff,
    )

    # 写结果文件（可选）
    if args.result_file:
        try:
            Path(args.result_file).write_text(text, encoding="utf-8")
            print(f"[result] 已写入 {args.result_file}", file=sys.stderr)
        except OSError as e:
            print(f"[warn] 结果写入文件失败: {e}", file=sys.stderr)

    # 复制到剪贴板（默认开启）
    if not args.no_clipboard:
        ok, how = copy_to_clipboard(text)
        if ok:
            nbytes = len(text.encode("utf-8"))
            print(f"[clipboard] 已复制结果 ({nbytes} bytes via {how})", file=sys.stderr)
        else:
            print(
                "[warn] 剪贴板不可用。建议安装 pyperclip（pip install pyperclip），"
                "Linux 需 xclip/xsel/wl-copy 之一，或直接用 --result-file 落文件。",
                file=sys.stderr,
            )

    sys.stdout.write(text)
    sys.stdout.flush()

    if status == "ok":
        return 0
    if status == "strict-abort":
        return 2
    return 1


if __name__ == "__main__":
    sys.exit(main())
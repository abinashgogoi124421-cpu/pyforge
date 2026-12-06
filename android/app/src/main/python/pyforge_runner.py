"""
PyForge execution engine.

This module is bundled inside the APK by Chaquopy. Kotlin creates a bridge
object and calls run_script() or eval_code(); output is streamed back through
bridge.stdout()/stderr(), and input() is serviced by an Android dialog.
"""

import builtins
import io
import json
import os
import sys
import threading
import time
import traceback
import types

_stop_flag = False
_stop_counter = 0
_async_ok = False
_current_bridge = None
_console_ns = None

try:
    import ctypes

    _async_ok = True
except Exception:  # pragma: no cover - ctypes is normally present
    ctypes = None


# --------------------------------------------------------------------------- #
# Streams
# --------------------------------------------------------------------------- #

class _Out(io.TextIOBase):
    def __init__(self, bridge, error=False):
        self._bridge = bridge
        self._error = error

    @property
    def encoding(self):
        return "utf-8"

    def write(self, text):
        if not text:
            return 0
        if isinstance(text, bytes):
            text = text.decode("utf-8", "replace")
        try:
            if self._error:
                self._bridge.stderr(str(text))
            else:
                self._bridge.stdout(str(text))
        except Exception:
            pass
        return len(text)

    def flush(self):
        pass

    def isatty(self):
        return True

    def writable(self):
        return True

    def fileno(self):
        raise io.UnsupportedOperation("fileno")


class _In(io.TextIOBase):
    def __init__(self, bridge):
        self._bridge = bridge

    @property
    def encoding(self):
        return "utf-8"

    def readable(self):
        return True

    def readline(self, size=-1):
        try:
            return _ask(self._bridge, "") + "\n"
        except EOFError:
            return ""

    def read(self, size=-1):
        return self.readline(size)

    def isatty(self):
        return True

    def fileno(self):
        raise io.UnsupportedOperation("fileno")


def _ask(bridge, prompt):
    """Ask Android for a line of text. Runs on the Python worker thread."""
    value = bridge.requestInput("" if prompt is None else str(prompt))
    if value is None:
        raise EOFError("input cancelled")
    text = str(value)
    try:
        bridge.stdout((str(prompt) if prompt else "") + text + "\n")
    except Exception:
        pass
    return text


def _input(prompt=""):
    return _ask(_current_bridge, prompt)


# --------------------------------------------------------------------------- #
# Interruption
# --------------------------------------------------------------------------- #

def _async_raise(thread_id, exception):
    """Raise exception asynchronously in another Python thread (CPython only)."""
    if not _async_ok:
        return False
    try:
        result = ctypes.pythonapi.PyThreadState_SetAsyncExc(
            ctypes.c_ulong(thread_id), ctypes.py_object(exception)
        )
        if result == 0:
            return False
        if result > 1:
            # Undo if it hit multiple threads (should not happen).
            ctypes.pythonapi.PyThreadState_SetAsyncExc(ctypes.c_ulong(thread_id), None)
            return False
        return True
    except Exception:
        return False


def _trace(frame, event, arg):
    global _stop_counter
    if event == "line":
        _stop_counter += 1
        if _stop_counter % 250 == 0 and _stop_flag:
            raise KeyboardInterrupt
    return _trace


def _watch(bridge, thread_id, done):
    global _stop_flag
    while not done.is_set():
        try:
            if bridge.shouldStop():
                _stop_flag = True
                if not _async_raise(thread_id, KeyboardInterrupt):
                    # Trace hook below is the fallback. It only exists when
                    # ctypes was unavailable, in which case it is installed.
                    pass
                return
        except Exception:
            return
        done.wait(0.08)


# --------------------------------------------------------------------------- #
# Setup helpers
# --------------------------------------------------------------------------- #

def _prepare(cwd, site, home, tmp):
    global _stop_flag, _stop_counter
    _stop_flag = False
    _stop_counter = 0

    try:
        os.environ["HOME"] = home
        os.environ["TMPDIR"] = tmp
        os.environ["PYTHONIOENCODING"] = "utf-8"
        os.environ["PYTHONDONTWRITEBYTECODE"] = "1"
    except Exception:
        pass

    for path in (site, cwd):
        if path and path not in sys.path:
            sys.path.insert(0, path)

    try:
        os.chdir(cwd)
    except Exception:
        pass


def _begin(bridge):
    global _current_bridge
    _current_bridge = bridge
    builtins.input = _input
    sys.stdout = _Out(bridge, False)
    sys.stderr = _Out(bridge, True)
    sys.stdin = _In(bridge)


def _end(saved):
    sys.stdout, sys.stderr, sys.stdin, builtins.input = saved


def _run_body(bridge, body):
    """Common lifecycle for scripts and console snippets."""
    global _current_bridge
    start = time.time()
    saved = (sys.stdout, sys.stderr, sys.stdin, builtins.input)
    thread_id = threading.get_ident()
    done = threading.Event()
    watcher = threading.Thread(target=_watch, args=(bridge, thread_id, done), daemon=True)
    _begin(bridge)
    if not _async_ok:
        sys.settrace(_trace)
    watcher.start()
    try:
        body()
    finally:
        done.set()
        if not _async_ok:
            sys.settrace(None)
        _end(saved)
        _current_bridge = None
        watcher.join(0.5)
    return time.time() - start


def run_script(path, args_json, cwd, site, home, tmp, bridge):
    _prepare(cwd, site, home, tmp)
    exit_code = 0

    def body():
        nonlocal exit_code
        try:
            args = json.loads(args_json) if args_json else []
            sys.argv = [path] + [str(a) for a in args]
            with open(path, "r", encoding="utf-8", errors="replace") as handle:
                source = handle.read()
            module = types.ModuleType("__main__")
            module.__file__ = path
            module.__builtins__ = builtins
            module.__package__ = None
            sys.modules["__main__"] = module
            compiled = compile(source, path, "exec")
            exec(compiled, module.__dict__)
        except SystemExit as exc:
            code = exc.code
            exit_code = 0 if code is None else (code if isinstance(code, int) else 1)
        except KeyboardInterrupt:
            exit_code = 130
            try:
                bridge.stderr("\nKeyboardInterrupt\n")
            except Exception:
                pass
        except BaseException:
            exit_code = 1
            traceback.print_exc()

    try:
        seconds = _run_body(bridge, body)
    except BaseException:
        seconds = 0.0
        try:
            bridge.stderr(traceback.format_exc())
        except Exception:
            pass
    try:
        bridge.finish(exit_code, seconds)
    except Exception:
        pass


def _new_console():
    return {
        "__name__": "__console__",
        "__builtins__": builtins,
        "__doc__": None,
    }


def _displayhook(value):
    if value is None:
        return
    builtins._ = value
    try:
        sys.stdout.write(repr(value) + "\n")
    except Exception:
        pass


def eval_code(source, cwd, site, home, tmp, bridge):
    global _console_ns, _stop_flag, _stop_counter, _current_bridge
    _prepare(cwd, site, home, tmp)
    if _console_ns is None:
        _console_ns = _new_console()

    def body():
        if not source or not source.strip():
            return
        _console_ns["__builtins__"] = builtins
        try:
            try:
                compiled = compile(source, "<console>", "single")
            except SyntaxError:
                compiled = compile(source, "<console>", "exec")
            old_hook = sys.displayhook
            sys.displayhook = _displayhook
            try:
                exec(compiled, _console_ns)
            finally:
                sys.displayhook = old_hook
        except SystemExit:
            raise
        except KeyboardInterrupt:
            sys.stderr.write("\nKeyboardInterrupt\n")
        except BaseException:
            traceback.print_exc()

    try:
        seconds = _run_body(bridge, body)
    except SystemExit:
        seconds = 0.0
    except BaseException:
        seconds = 0.0
        try:
            bridge.stderr(traceback.format_exc())
        except Exception:
            pass
    try:
        bridge.finish(0, seconds)
    except Exception:
        pass

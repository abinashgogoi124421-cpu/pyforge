/* PyForge editor glue: CodeMirror 5 <-> Android WebView bridge. */
(function () {
    "use strict";

    var android = null;
    try {
        android = window.Android || null;
    } catch (e) {
        android = null;
    }

    function log(message) {
        try {
            if (android && android.log) android.log(String(message));
        } catch (e) {
        }
    }

    var suppress = false;
    var timer = null;
    var lastSent = null;

    var cm = CodeMirror.fromTextArea(document.getElementById("code"), {
        mode: "python",
        theme: "pyforge",
        lineNumbers: true,
        lineWrapping: true,
        indentUnit: 4,
        tabSize: 4,
        indentWithTabs: false,
        smartIndent: true,
        electricChars: true,
        autoCloseBrackets: true,
        matchBrackets: true,
        styleActiveLine: true,
        foldGutter: true,
        gutters: ["CodeMirror-linenumbers", "CodeMirror-foldgutter"],
        showCursorWhenSelecting: true,
        undoDepth: 200,
        viewportMargin: 10,
        autofocus: false,
        lineWiseCopyCut: true,
        spellcheck: false,
        hintOptions: { completeSingle: false },
        extraKeys: {
            "Ctrl-S": function () { PyForge.flush(); signalSave(); },
            "Cmd-S": function () { PyForge.flush(); signalSave(); },
            "Ctrl-Enter": function () { PyForge.flush(); signalRun(); },
            "Cmd-Enter": function () { PyForge.flush(); signalRun(); },
            "Ctrl-F": "find",
            "Cmd-F": "find",
            "Ctrl-G": "findNext",
            "Cmd-G": "findNext",
            "Shift-Tab": "indentLess",
            "Ctrl-/": "toggleComment",
            "Cmd-/": "toggleComment",
            "Ctrl-Space": function (editor) {
                if (CodeMirror.showHint) {
                    CodeMirror.showHint(editor, CodeMirror.hint.anyword, { completeSingle: false });
                }
            },
            "Tab": function (editor) {
                if (editor.somethingSelected()) {
                    editor.execCommand("indentMore");
                } else {
                    var width = editor.getOption("indentUnit");
                    var column = editor.getCursor().ch;
                    var add = width - (column % width);
                    editor.replaceSelection(new Array(add + 1).join(" "));
                }
            }
        }
    });

    cm.setSize("100%", "100%");
    document.body.classList.add("dark");

    function cursorInfo() {
        var c = cm.getCursor();
        return [c.line + 1, c.ch + 1];
    }

    function signalChange() {
        if (!android || suppress) return;
        var value = cm.getValue();
        if (value === lastSent) return;
        lastSent = value;
        var info = cursorInfo();
        try {
            android.change(value, info[0], info[1]);
        } catch (e) {
            log("change failed: " + e);
        }
    }

    function scheduleChange() {
        if (suppress) return;
        if (timer) clearTimeout(timer);
        timer = setTimeout(function () {
            timer = null;
            signalChange();
        }, 120);
    }

    function signalCursor() {
        if (!android) return;
        var info = cursorInfo();
        try {
            android.cursor(info[0], info[1]);
        } catch (e) {
        }
    }

    function signalSave() {
        try {
            if (android && android.saveRequested) android.saveRequested();
        } catch (e) {
        }
    }

    function signalRun() {
        try {
            if (android && android.runRequested) android.runRequested();
        } catch (e) {
        }
    }

    cm.on("change", function () {
        if (!suppress) scheduleChange();
    });

    cm.on("cursorActivity", signalCursor);

    function setTheme(dark) {
        document.body.classList.toggle("dark", !!dark);
        var meta = document.querySelector('meta[name="color-scheme"]');
        if (meta) meta.setAttribute("content", dark ? "dark" : "light");
    }

    var PyForge = {
        setDoc: function (text, mode, readOnly, dark) {
            suppress = true;
            if (timer) {
                clearTimeout(timer);
                timer = null;
            }
            try {
                var resolved = mode || "python";
                if (resolved === "text" || resolved === "plain") resolved = null;
                cm.setOption("mode", resolved);
                cm.setOption("readOnly", !!readOnly);
                cm.setValue(text == null ? "" : String(text));
                setTheme(dark);
                cm.clearHistory();
                cm.setCursor({ line: 0, ch: 0 });
                cm.scrollTo(0, 0);
            } finally {
                suppress = false;
            }
            lastSent = cm.getValue();
            cm.refresh();
            signalCursor();
        },

        setOptions: function (fontSize, tabSize, wrap, lineNumbers, dark) {
            document.documentElement.style.setProperty("--editor-font-size", fontSize + "px");
            cm.setOption("tabSize", tabSize);
            cm.setOption("indentUnit", tabSize);
            cm.setOption("lineWrapping", !!wrap);
            cm.setOption("lineNumbers", !!lineNumbers);
            setTheme(dark);
            cm.refresh();
        },

        flush: function () {
            if (timer) {
                clearTimeout(timer);
                timer = null;
            }
            signalChange();
        },

        insert: function (text) {
            if (text == null) return;
            text = String(text);
            var pairs = { "(": ")", "[": "]", "{": "}", "\"": "\"", "'": "'" };
            if (text.length === 1 && pairs[text]) {
                var selection = cm.getSelection();
                if (selection) {
                    cm.replaceSelection(text + selection + pairs[text]);
                } else {
                    cm.replaceSelection(text + pairs[text]);
                    var cursor = cm.getCursor();
                    cm.setCursor(cursor.line, cursor.ch - pairs[text].length);
                }
            } else {
                cm.replaceSelection(text);
            }
            cm.focus();
        },

        newline: function () {
            cm.execCommand("newlineAndIndent");
            cm.focus();
        },

        tab: function () {
            cm.execCommand("indentMore");
            cm.focus();
        },

        indent: function () {
            cm.execCommand("indentMore");
            cm.focus();
        },

        dedent: function () {
            cm.execCommand("indentLess");
            cm.focus();
        },

        move: function (direction) {
            var cursor = cm.getCursor();
            var lineText = cm.getLine(cursor.line) || "";
            if (direction === "left") {
                if (cursor.ch > 0) cm.setCursor(cursor.line, cursor.ch - 1);
                else if (cursor.line > 0) {
                    var previous = cursor.line - 1;
                    cm.setCursor(previous, (cm.getLine(previous) || "").length);
                }
            } else if (direction === "right") {
                if (cursor.ch < lineText.length) cm.setCursor(cursor.line, cursor.ch + 1);
                else if (cursor.line < cm.lineCount() - 1) cm.setCursor(cursor.line + 1, 0);
            } else if (direction === "up") {
                var up = Math.max(0, cursor.line - 1);
                cm.setCursor(up, Math.min((cm.getLine(up) || "").length, cursor.ch));
            } else if (direction === "down") {
                var down = Math.min(cm.lineCount() - 1, cursor.line + 1);
                cm.setCursor(down, Math.min((cm.getLine(down) || "").length, cursor.ch));
            }
            cm.focus();
        },

        undo: function () {
            cm.undo();
            cm.focus();
        },

        redo: function () {
            cm.redo();
            cm.focus();
        },

        find: function () {
            cm.execCommand("find");
        },

        findNext: function () {
            cm.execCommand("findNext");
        },

        selectAll: function () {
            cm.execCommand("selectAll");
            cm.focus();
        },

        focus: function () {
            cm.focus();
        },

        refresh: function () {
            cm.refresh();
        },

        getValue: function () {
            return cm.getValue();
        }
    };

    window.PyForge = PyForge;

    try {
        if (android && android.ready) android.ready();
    } catch (e) {
        log("ready failed: " + e);
    }
    log("editor ready");
})();

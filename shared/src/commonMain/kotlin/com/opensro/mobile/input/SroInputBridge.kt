package com.opensro.mobile.input

import com.opensro.mobile.model.WebDiagnostics

object SroInputBridge {
    const val VIRTUAL_BOT_SCRIPT_PATH = "/__opensro_mobile__/bot.user.js"
    const val VIRTUAL_NAVDATA_PREFIX = "/__opensro_mobile__/navdata-lean/"

    fun sanitizeNavdataFilename(path: String): String? {
        if (!path.startsWith(VIRTUAL_NAVDATA_PREFIX)) return null
        val withoutPrefix = path.removePrefix(VIRTUAL_NAVDATA_PREFIX)
        val withoutQuery = withoutPrefix.substringBefore('?').substringBefore('#')
        if (withoutQuery.isEmpty() || withoutQuery.contains('/') || withoutQuery.contains('\\')) {
            return null
        }
        if (withoutQuery.contains("..")) return null
        return if (withoutQuery.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }) {
            withoutQuery
        } else {
            null
        }
    }

    fun documentStartBotLoaderJs(): String =
        """
            (function(){
              try {
                if (window.top !== window) return;
                if (!location.pathname || !location.pathname.startsWith("/play")) return;
                if (window.__OPENSRO_MOBILE_BOT_LOADED__) return;
                window.__OPENSRO_MOBILE_BOT_LOADED__ = true;
                var xhr = new XMLHttpRequest();
                xhr.open("GET", "$VIRTUAL_BOT_SCRIPT_PATH?t=" + Date.now(), false);
                xhr.send(null);
                if (xhr.status === 200 && xhr.responseText && xhr.responseText.length > 100) {
                  (0, eval)(xhr.responseText + "\n//# sourceURL=opensro-bot.user.js");
                }
              } catch (e) {
                console.error("[OpenSRO-Mobile] Bot load error:", e);
              }
            })();
        """.trimIndent()

    fun parseUserscriptVersion(scriptContent: String): String? {
        val lines = scriptContent.lineSequence().take(40)
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("//") && trimmed.contains("@version")) {
                val idx = trimmed.indexOf("@version")
                val version = trimmed.substring(idx + "@version".length).trim()
                if (version.isNotEmpty()) {
                    return version.split(Regex("\\s+")).firstOrNull()
                }
            }
        }
        return null
    }

    fun keyEventJs(
        key: SroKey,
        down: Boolean,
        shift: Boolean = false,
        alt: Boolean = false,
    ): String {
        val type = if (down) "keydown" else "keyup"
        val domKey = escapeJsString(key.domKey)
        val domCode = escapeJsString(key.domCode)
        return """
            (function(){
              var ev = new KeyboardEvent("$type", {
                key: "$domKey",
                code: "$domCode",
                keyCode: ${key.vkCode},
                which: ${key.vkCode},
                shiftKey: $shift,
                altKey: $alt,
                bubbles: true,
                cancelable: true
              });
              window.dispatchEvent(ev);
            })();
        """.trimIndent()
    }

    fun tapKeyJs(
        key: SroKey,
        holdMs: Int = 55,
    ): String {
        val domKey = escapeJsString(key.domKey)
        val domCode = escapeJsString(key.domCode)
        val delay = holdMs.coerceIn(10, 500)
        return """
            (function(){
              var opts = {
                key: "$domKey",
                code: "$domCode",
                keyCode: ${key.vkCode},
                which: ${key.vkCode},
                bubbles: true,
                cancelable: true
              };
              window.dispatchEvent(new KeyboardEvent("keydown", opts));
              setTimeout(function(){
                window.dispatchEvent(new KeyboardEvent("keyup", opts));
              }, $delay);
            })();
        """.trimIndent()
    }

    fun zoomWheelJs(deltaY: Int): String =
        """
            (function(){
              var canvas = document.querySelector("canvas");
              var target = canvas || window;
              var cx = 0;
              var cy = 0;
              if (canvas && canvas.getBoundingClientRect) {
                var r = canvas.getBoundingClientRect();
                cx = r.left + r.width * 0.5;
                cy = r.top + r.height * 0.5;
              }
              var ev = new WheelEvent("wheel", {
                deltaY: $deltaY,
                deltaMode: 0,
                clientX: cx,
                clientY: cy,
                bubbles: true,
                cancelable: true
              });
              try {
                Object.defineProperty(ev, "wheelDeltaY", { value: undefined });
              } catch (_) {}
              target.dispatchEvent(ev);
            })();
        """.trimIndent()

    fun diagnosticsProbeJs(): String =
        """
            (function(){
              try {
                return JSON.stringify({
                  gpu: typeof navigator.gpu !== "undefined",
                  webTransport: typeof WebTransport !== "undefined",
                  canvas: Boolean(document.querySelector("canvas")),
                  botVersion: (window.__SRO_LEAN__ && window.__SRO_LEAN__.version) || (window.__SRO_ASISTAN__ && window.__SRO_ASISTAN__.version) || "",
                  ua: navigator.userAgent || ""
                });
              } catch (e) {
                return JSON.stringify({ error: String(e) });
              }
            })();
        """.trimIndent()

    fun parseDiagnosticsJson(
        raw: String?,
        engineInfo: String,
    ): WebDiagnostics {
        val normalized = unwrapJsonString(raw) ?: return WebDiagnostics(
            engineInfo = engineInfo,
            webGpuStatus = "Probe unavailable",
            webTransportStatus = "Unknown",
            canvasDetected = false,
            botStatus = "Not checked",
            userAgentSummary = "",
        )

        if (normalized.contains("\"error\"")) {
            val errorText = extractStringField(normalized, "error") ?: "Probe failed"
            return WebDiagnostics(
                engineInfo = engineInfo,
                webGpuStatus = "Error: $errorText",
                webTransportStatus = "Unknown",
                canvasDetected = false,
                botStatus = "Not checked",
                userAgentSummary = "",
            )
        }

        val gpuAvailable = extractBooleanField(normalized, "gpu")
        val webTransportAvailable = extractBooleanField(normalized, "webTransport")
        val canvasPresent = extractBooleanField(normalized, "canvas") ?: false
        val botVersion = extractStringField(normalized, "botVersion")?.trim().orEmpty()
        val ua = extractStringField(normalized, "ua").orEmpty()

        return WebDiagnostics(
            engineInfo = engineInfo,
            webGpuStatus = when (gpuAvailable) {
                true -> "Available"
                false -> "Unavailable"
                null -> "Unknown"
            },
            webTransportStatus = when (webTransportAvailable) {
                true -> "Available"
                false -> "Fallback (WebSocket)"
                null -> "Unknown"
            },
            canvasDetected = canvasPresent,
            botStatus = if (botVersion.isNotEmpty()) "Active (v$botVersion)" else "Not attached",
            userAgentSummary = ua.take(120),
        )
    }

    private fun escapeJsString(value: String): String =
        buildString(value.length) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }

    private fun unwrapJsonString(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") return null
        if (trimmed.startsWith("{")) return trimmed
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            val unescaped = unescapeJson(trimmed.substring(1, trimmed.length - 1))
            return unescaped.takeIf { it.startsWith("{") }
        }
        return null
    }

    private fun unescapeJson(input: String): String =
        buildString(input.length) {
            var i = 0
            while (i < input.length) {
                val ch = input[i]
                if (ch == '\\' && i + 1 < input.length) {
                    val next = input[i + 1]
                    when (next) {
                        '"' -> append('"')
                        '\\' -> append('\\')
                        '/' -> append('/')
                        'n' -> append('\n')
                        'r' -> append('\r')
                        't' -> append('\t')
                        'b' -> append('\b')
                        'f' -> append('\u000C')
                        'u' if i + 5 < input.length -> {
                            val hex = input.substring(i + 2, i + 6)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                append(code.toChar())
                                i += 6
                                continue
                            } else {
                                append("\\u")
                            }
                        }
                        else -> append(next)
                    }
                    i += 2
                } else {
                    append(ch)
                    i++
                }
            }
        }

    private fun extractBooleanField(
        json: String,
        field: String,
    ): Boolean? {
        val pattern = "\"$field\":"
        val idx = json.indexOf(pattern)
        if (idx < 0) return null
        val rest = json.substring(idx + pattern.length).trimStart()
        return when {
            rest.startsWith("true") -> true
            rest.startsWith("false") -> false
            else -> null
        }
    }

    private fun extractStringField(
        json: String,
        field: String,
    ): String? {
        val pattern = "\"$field\":"
        val idx = json.indexOf(pattern)
        if (idx < 0) return null
        val rest = json.substring(idx + pattern.length).trimStart()
        if (!rest.startsWith("\"")) return null
        val endQuote = findClosingQuote(rest, 1)
        if (endQuote < 0) return null
        return unescapeJson(rest.substring(1, endQuote))
    }

    private fun findClosingQuote(
        text: String,
        startIndex: Int,
    ): Int {
        var i = startIndex
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (ch == '"') return i
            i++
        }
        return -1
    }
}

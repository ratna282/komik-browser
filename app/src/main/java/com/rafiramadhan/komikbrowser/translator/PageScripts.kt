package com.rafiramadhan.komikbrowser.translator

import org.json.JSONArray
import org.json.JSONTokener

object PageScripts {
    fun collectTextScript(): String = """
        (function() {
          try {
            var saved = window.__kbTrOriginal || {};
            Object.keys(saved).forEach(function(id) {
              var old = document.querySelector('[data-kb-tr="' + id + '"]');
              if (old) {
                old.innerHTML = saved[id];
                old.removeAttribute('data-kb-tr');
              }
            });
            window.__kbTrOriginal = {};
            var selector = 'h1,h2,h3,h4,h5,h6,p,li,blockquote,figcaption,td,th,dt,dd';
            var nodes = Array.prototype.slice.call(document.querySelectorAll(selector));
            var leaves = Array.prototype.slice.call(document.body ? document.body.querySelectorAll('div,span') : []);
            leaves.forEach(function(el) {
              if (el.children.length === 0 && (el.textContent || '').trim().length >= 2) nodes.push(el);
            });
            var skipTags = { SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, PRE: 1, CODE: 1 };
            function visible(el) {
              if (!el || !el.getClientRects) return false;
              var rects = el.getClientRects();
              if (!rects || rects.length === 0) return false;
              var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
              if (style && (style.display === 'none' || style.visibility === 'hidden')) return false;
              return true;
            }
            function skipped(el) {
              var p = el;
              while (p && p !== document.body) {
                if (skipTags[p.tagName]) return true;
                p = p.parentElement;
              }
              return false;
            }
            var chosen = [];
            var total = 0;
            nodes.forEach(function(el) {
              if (!el || el.getAttribute('data-kb-tr')) return;
              if (chosen.indexOf(el) >= 0) return;
              for (var i = 0; i < chosen.length; i++) {
                if (chosen[i].contains(el) || el.contains(chosen[i])) return;
              }
              if (!visible(el) || skipped(el)) return;
              var text = (el.textContent || '').replace(/\s+/g, ' ').trim();
              if (text.length < 2) return;
              if (chosen.length >= 80 || total + text.length > 8000) return;
              chosen.push(el);
              total += text.length;
            });
            var texts = [];
            chosen.forEach(function(el, index) {
              var id = String(index);
              el.setAttribute('data-kb-tr', id);
              window.__kbTrOriginal[id] = el.innerHTML;
              texts.push((el.textContent || '').replace(/\s+/g, ' ').trim());
            });
            return JSON.stringify(texts);
          } catch (e) {
            return JSON.stringify([]);
          }
        })()
    """.trimIndent()

    fun applyTranslationsScript(translations: List<String?>): String {
        val array = JSONArray()
        translations.forEach { value ->
            if (value == null) array.put(org.json.JSONObject.NULL) else array.put(value)
        }
        return """
            (function() {
              try {
                var translations = $array;
                var els = document.querySelectorAll('[data-kb-tr]');
                for (var i = 0; i < els.length; i++) {
                  var el = els[i];
                  var id = parseInt(el.getAttribute('data-kb-tr'), 10);
                  if (!isNaN(id) && id >= 0 && id < translations.length) {
                    var text = translations[id];
                    if (typeof text === 'string' && text.length > 0) el.textContent = text;
                  }
                }
                return true;
              } catch (e) {
                return false;
              }
            })()
        """.trimIndent()
    }

    fun restoreTextScript(): String = """
        (function() {
          try {
            var saved = window.__kbTrOriginal || {};
            var els = document.querySelectorAll('[data-kb-tr]');
            for (var i = 0; i < els.length; i++) {
              var el = els[i];
              var id = el.getAttribute('data-kb-tr');
              if (id !== null && Object.prototype.hasOwnProperty.call(saved, id)) {
                el.innerHTML = saved[id];
              }
              el.removeAttribute('data-kb-tr');
            }
            window.__kbTrOriginal = {};
            return true;
          } catch (e) {
            return false;
          }
        })()
    """.trimIndent()

    fun preparePlainTextScript(contentType: String = ""): String {
        val quotedType = org.json.JSONObject.quote(contentType.trim().lowercase())
        return """
            (function() {
              try {
                if (window.__kbPlainMode) {
                  var existing = document.getElementById('kb-reader');
                  if (existing) {
                    var existingSpans = existing.querySelectorAll('span');
                    window.__kbTrOriginal = {};
                    for (var s = 0; s < existingSpans.length; s++) {
                      existingSpans[s].setAttribute('data-kb-tr', String(s));
                      var originalHtml = window.__kbPlainOriginals && window.__kbPlainOriginals[String(s)];
                      window.__kbTrOriginal[String(s)] = originalHtml !== undefined ? originalHtml : existingSpans[s].innerHTML;
                    }
                  }
                  return JSON.stringify(window.__kbPlainBlocks || []);
                }
                if (!document.body) return 'null';
                var ct = $quotedType;
                var children = document.body.children || [];
                var pre = (children.length === 1 && children[0].tagName === 'PRE') ? children[0] : null;
                var outsideText = false;
                if (pre) {
                  var nodes = document.body.childNodes || [];
                  for (var n = 0; n < nodes.length; n++) {
                    var node = nodes[n];
                    if (node.nodeType === 3 && (node.textContent || '').replace(/\s+/g, '').length > 0) {
                      outsideText = true;
                    }
                  }
                }
                var isPlain = ct.indexOf('text/plain') === 0 || (pre !== null && !outsideText);
                if (!isPlain) return 'null';
                var raw = pre ? pre.textContent : (document.body.innerText || document.body.textContent || '');
                raw = raw.replace(/\r/g, '');
                var lines = raw.split('\n');
                var paras = [];
                var current = [];
                lines.forEach(function(line) {
                  if (line.trim().length === 0) {
                    if (current.length > 0) {
                      paras.push(current.join('\n').trim());
                      current = [];
                    }
                  } else {
                    current.push(line);
                  }
                });
                if (current.length > 0) paras.push(current.join('\n').trim());
                paras = paras.filter(function(text) { return text.length > 0; });
                window.__kbTrOriginal = {};
                window.__kbPlainOriginals = {};
                document.body.innerHTML = '';
                var reader = document.createElement('div');
                reader.id = 'kb-reader';
                paras.forEach(function(text, index) {
                  var span = document.createElement('span');
                  span.setAttribute('data-kb-tr', String(index));
                  span.textContent = text;
                  window.__kbTrOriginal[String(index)] = span.innerHTML;
                  window.__kbPlainOriginals[String(index)] = span.innerHTML;
                  reader.appendChild(span);
                });
                document.body.appendChild(reader);
                window.__kbPlainMode = true;
                window.__kbPlainBlocks = paras;
                return JSON.stringify(paras);
              } catch (e) {
                return 'null';
              }
            })()
        """.trimIndent()
    }

    fun plainTextThemeScript(theme: String, zoomPercent: Int): String {
        val quotedTheme = org.json.JSONObject.quote(theme.trim().lowercase())
        val zoom = zoomPercent.coerceIn(50, 300)
        return """
            (function() {
              try {
                var theme = $quotedTheme;
                var zoom = $zoom;
                var themes = {
                  default: { bg: '#ffffff', fg: '#1b1b1b' },
                  sepia: { bg: '#f4ecd8', fg: '#5b4636' },
                  dark: { bg: '#121212', fg: '#e8e8e8' }
                };
                var colors = themes[theme] || themes.default;
                document.documentElement.style.background = colors.bg;
                if (document.body) {
                  document.body.style.background = colors.bg;
                  document.body.style.color = colors.fg;
                }
                var reader = document.getElementById('kb-reader');
                var root = reader || document.body;
                if (root) {
                  root.style.background = colors.bg;
                  root.style.color = colors.fg;
                }
                var spans = document.querySelectorAll('#kb-reader [data-kb-tr]');
                for (var i = 0; i < spans.length; i++) {
                  spans[i].style.display = 'block';
                  spans[i].style.margin = '0 0 1em 0';
                  spans[i].style.fontSize = (zoom / 100 * 18) + 'px';
                  spans[i].style.lineHeight = '1.6';
                  spans[i].style.fontFamily = 'serif';
                }
                return true;
              } catch (e) {
                return false;
              }
            })()
        """.trimIndent()
    }

    fun parsePlainText(raw: String?): List<String>? {
        val direct = raw?.trim()
        if (direct.isNullOrEmpty() || direct == "null") return null
        val decoded = decode(raw) ?: return null
        val trimmed = decoded.trim()
        if (trimmed.isEmpty() || trimmed == "null") return null
        if (!trimmed.startsWith("[")) return null
        return try {
            val array = JSONArray(trimmed)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val text = array.optString(i, "").trim()
                if (text.isNotEmpty()) result += text
            }
            result
        } catch (e: Exception) {
            null
        }
    }

    fun collectImagesScript(): String = """
        (function() {
          try {
            var out = [];
            var seen = {};
            var imgs = document.images || [];
            for (var i = 0; i < imgs.length; i++) {
              var img = imgs[i];
              var src = img.currentSrc || img.src || '';
              if (src.indexOf('http://') !== 0 && src.indexOf('https://') !== 0) continue;
              var w = img.naturalWidth || 0;
              var h = img.naturalHeight || 0;
              if (w < 100 || h < 100) continue;
              if (seen[src]) continue;
              if (img.getClientRects && img.getClientRects().length === 0) continue;
              seen[src] = true;
              out.push({ src: src, width: w, height: h });
              if (out.length >= 40) break;
            }
            return JSON.stringify(out);
          } catch (e) {
            return JSON.stringify([]);
          }
        })()
    """.trimIndent()

    fun parseTextBlocks(raw: String?): List<String> {
        val decoded = decode(raw) ?: return emptyList()
        return try {
            val array = JSONArray(decoded)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val text = array.optString(i, "").trim()
                if (text.isNotEmpty()) result += text
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun parseImages(raw: String?): List<PageImage> {
        val decoded = decode(raw) ?: return emptyList()
        return try {
            val array = JSONArray(decoded)
            val result = mutableListOf<PageImage>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val src = obj.optString("src").trim()
                val width = obj.optInt("width", 0)
                val height = obj.optInt("height", 0)
                if (!src.startsWith("http://") && !src.startsWith("https://")) continue
                if (width < 100 || height < 100) continue
                result += PageImage(src, width, height)
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun decode(raw: String?): String? {
        val value = raw?.trim() ?: return null
        if (value.isEmpty() || value == "null") return null
        return try {
            when (val token = JSONTokener(value).nextValue()) {
                is String -> token
                is JSONArray -> token.toString()
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}

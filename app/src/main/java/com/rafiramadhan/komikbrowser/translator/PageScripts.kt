package com.rafiramadhan.komikbrowser.translator

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

object PageScripts {
    fun collectTextScript(
        reset: Boolean = true,
        includeAttrs: Boolean = false,
        includeTitle: Boolean = false,
    ): String = """
        (function() {
          try {
            var doReset = $reset;
            var includeAttrs = $includeAttrs;
            var includeTitle = $includeTitle;
            if (doReset) {
              var saved = window.__kbTrOriginal || {};
              var marked = document.querySelectorAll('[data-kb-tr]');
              for (var m = 0; m < marked.length; m++) {
                var old = marked[m];
                if (old.__kbTrWrapped && old.parentNode) {
                  old.parentNode.replaceChild(document.createTextNode(old.__kbTrOriginalText || ''), old);
                } else {
                  var oid = old.getAttribute('data-kb-tr');
                  if (oid !== null && Object.prototype.hasOwnProperty.call(saved, oid)) {
                    old.innerHTML = saved[oid];
                  }
                  old.removeAttribute('data-kb-tr');
                }
              }
              var attrEls = document.querySelectorAll('[data-kb-tr-attr]');
              for (var a = 0; a < attrEls.length; a++) {
                var ae = attrEls[a];
                var amap = (ae.__kbTrAttrMap || {});
                Object.keys(amap).forEach(function(name) {
                  try { ae.setAttribute(name, amap[name].orig); } catch (err) {}
                });
                ae.removeAttribute('data-kb-tr-attr');
                try { delete ae.__kbTrAttrMap; } catch (err2) { ae.__kbTrAttrMap = null; }
              }
              if (window.__kbTrTitleId !== undefined && window.__kbTrTitleOriginal !== undefined) {
                try { document.title = window.__kbTrTitleOriginal; } catch (err3) {}
              }
              window.__kbTrTitleId = undefined;
              window.__kbTrOriginal = {};
              window.__kbTrDedupe = {};
              window.__kbTrNextId = 0;
            }
            if (!window.__kbTrOriginal) window.__kbTrOriginal = {};
            if (!window.__kbTrDedupe) window.__kbTrDedupe = {};
            if (typeof window.__kbTrNextId !== 'number') window.__kbTrNextId = 0;
            var skipTags = { SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, PRE: 1, CODE: 1 };
            var selector = 'h1,h2,h3,h4,h5,h6,p,li,blockquote,figcaption,td,th,dt,dd,a,button,label,summary,legend';
            void selector;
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
              while (p) {
                if (p.tagName && skipTags[p.tagName]) return true;
                if (p.id === 'kb-tr-overlay-root' || p.id === 'kb-reader') return true;
                if (p.getAttribute && p.getAttribute('data-kb-tr')) return true;
                if (p.host) { p = p.host; continue; }
                if (p === document.body) break;
                p = p.parentElement;
              }
              return false;
            }
            function isTranslatable(text) {
              var t = (text || '').replace(/\s+/g, ' ').trim();
              if (t.length < 2) return false;
              if (!/[A-Za-z\u00C0-\u02AF\u0370-\u1FFF\u3040-\u9FFF\uAC00-\uD7AF]/.test(t)) return false;
              if (/^[0-9]+([.,:\/\-\s][0-9]+)*[%\s]*$/.test(t)) return false;
              if (/^(https?:\/\/|www\.)\S+/i.test(t)) return false;
              if (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(t)) return false;
              return true;
            }
            var budgets = { count: 0, chars: 0, maxCount: 80, maxChars: 8000 };
            var texts = [];
            function assignId(normalized) {
              if (Object.prototype.hasOwnProperty.call(window.__kbTrDedupe, normalized)) {
                return { id: window.__kbTrDedupe[normalized], fresh: false };
              }
              if (budgets.count >= budgets.maxCount || budgets.chars + normalized.length > budgets.maxChars) {
                return null;
              }
              var id = String(window.__kbTrNextId);
              window.__kbTrNextId = window.__kbTrNextId + 1;
              window.__kbTrDedupe[normalized] = id;
              budgets.count = budgets.count + 1;
              budgets.chars = budgets.chars + normalized.length;
              texts.push(normalized);
              return { id: id, fresh: true };
            }
            function wrapTextNode(node) {
              var parent = node.parentNode;
              if (!parent) return;
              var el = node.parentElement;
              if (!el || skipped(el) || !visible(el)) return;
              var normalized = (node.nodeValue || '').replace(/\s+/g, ' ').trim();
              if (!isTranslatable(normalized)) return;
              if (parent.tagName === 'TITLE') return;
              var assigned = assignId(normalized);
              if (!assigned) return;
              var span = document.createElement('span');
              span.setAttribute('data-kb-tr', assigned.id);
              span.__kbTrWrapped = true;
              span.__kbTrOriginalText = node.nodeValue || '';
              span.textContent = node.nodeValue || '';
              parent.replaceChild(span, node);
            }
            var visitedRoots = [];
            function walk(root) {
              if (!root) return;
              for (var r = 0; r < visitedRoots.length; r++) { if (visitedRoots[r] === root) return; }
              visitedRoots.push(root);
              var nodes = root.childNodes || [];
              for (var i = 0; i < nodes.length; i++) {
                var node = nodes[i];
                if (node.nodeType === 3) {
                  wrapTextNode(node);
                } else if (node.nodeType === 1) {
                  var tag = node.tagName;
                  if (tag === 'IFRAME') {
                    try {
                      if (node.contentDocument) walk(node.contentDocument);
                    } catch (e) {}
                    continue;
                  }
                  if (skipTags[tag]) continue;
                  if (node.id === 'kb-tr-overlay-root' || node.id === 'kb-reader') continue;
                  if (node.shadowRoot) walk(node.shadowRoot);
                  walk(node);
                }
              }
            }
            walk(document);

            if (includeAttrs === true) {
              var attrNames = ['placeholder', 'title', 'alt', 'aria-label'];
              var els = document.querySelectorAll('input,textarea,img,[placeholder],[title],[alt],[aria-label]');
              for (var ei = 0; ei < els.length; ei++) {
                var e = els[ei];
                if (e.id === 'kb-tr-overlay-root' || e.id === 'kb-reader') continue;
                if (e.hasAttribute('data-kb-tr')) continue;
                if (!visible(e)) continue;
                var names = attrNames.slice();
                if (e.tagName === 'INPUT' && (e.type === 'button' || e.type === 'submit' || e.type === 'reset' || e.type === 'text' || e.type === 'search')) {
                  names.push('value');
                }
                for (var ni = 0; ni < names.length; ni++) {
                  var attr = names[ni];
                  if (!e.hasAttribute(attr)) continue;
                  var value = e.getAttribute(attr) || '';
                  var norm = value.replace(/\s+/g, ' ').trim();
                  if (!isTranslatable(norm)) continue;
                  var aAssigned = assignId(norm);
                  if (!aAssigned) continue;
                  e.setAttribute('data-kb-tr-attr', '1');
                  if (!e.__kbTrAttrMap) e.__kbTrAttrMap = {};
                  e.__kbTrAttrMap[attr] = { id: aAssigned.id, orig: value };
                }
              }
            }

            if (includeTitle === true && window.__kbTrTitleId === undefined && document.title) {
              var titleNorm = document.title.replace(/\s+/g, ' ').trim();
              if (isTranslatable(titleNorm)) {
                var tAssigned = assignId(titleNorm);
                if (tAssigned) {
                  window.__kbTrTitleId = tAssigned.id;
                  window.__kbTrTitleOriginal = document.title;
                }
              }
            }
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
                var attrEls = document.querySelectorAll('[data-kb-tr-attr]');
                for (var a = 0; a < attrEls.length; a++) {
                  var ae = attrEls[a];
                  var amap = (ae.__kbTrAttrMap || {});
                  Object.keys(amap).forEach(function(attrName) {
                    var aeId = parseInt(amap[attrName].id, 10);
                    if (!isNaN(aeId) && aeId >= 0 && aeId < translations.length) {
                      var attrText = translations[aeId];
                      if (typeof attrText === 'string' && attrText.length > 0) {
                        try { ae.setAttribute(attrName, attrText); } catch (err) {}
                      }
                    }
                  });
                }
                if (window.__kbTrTitleId !== undefined) {
                  var tid = parseInt(window.__kbTrTitleId, 10);
                  if (!isNaN(tid) && tid >= 0 && tid < translations.length) {
                    var tText = translations[tid];
                    if (typeof tText === 'string' && tText.length > 0) document.title = tText;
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
              if (el.__kbTrWrapped && el.parentNode) {
                el.parentNode.replaceChild(document.createTextNode(el.__kbTrOriginalText || ''), el);
                continue;
              }
              var id = el.getAttribute('data-kb-tr');
              if (id !== null && Object.prototype.hasOwnProperty.call(saved, id)) {
                el.innerHTML = saved[id];
              }
              el.removeAttribute('data-kb-tr');
            }
            var attrEls = document.querySelectorAll('[data-kb-tr-attr]');
            for (var a = 0; a < attrEls.length; a++) {
              var ae = attrEls[a];
              var amap = (ae.__kbTrAttrMap || {});
              Object.keys(amap).forEach(function(name) {
                try { ae.setAttribute(name, amap[name].orig); } catch (err) {}
              });
              ae.removeAttribute('data-kb-tr-attr');
              try { delete ae.__kbTrAttrMap; } catch (err2) { ae.__kbTrAttrMap = null; }
            }
            if (window.__kbTrTitleId !== undefined && window.__kbTrTitleOriginal !== undefined) {
              try { document.title = window.__kbTrTitleOriginal; } catch (err3) {}
            }
            window.__kbTrTitleId = undefined;
            window.__kbTrOriginal = {};
            window.__kbTrDedupe = {};
            window.__kbTrNextId = 0;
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
                window.__kbTrDedupe = {};
                window.__kbTrNextId = 0;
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
            var imgs = Array.prototype.slice.call(document.images || []);
            var extra = document.querySelectorAll('img[data-src], img[data-original], img[data-lazy-src]');
            for (var e = 0; e < extra.length; e++) {
              if (imgs.indexOf(extra[e]) < 0) imgs.push(extra[e]);
            }
            function largestFromSrcset(srcset) {
              if (!srcset) return '';
              var best = '';
              var bestScore = -1;
              var parts = srcset.split(',');
              for (var p = 0; p < parts.length; p++) {
                var bits = parts[p].trim().split(/\s+/);
                var url = bits[0];
                if (!url) continue;
                var score = 0;
                if (bits[1]) {
                  var m = bits[1].match(/^(\d+(?:\.\d+)?)(w|x)${'$'}/);
                  if (m) score = parseFloat(m[1]) * (m[2] === 'x' ? 10000 : 1);
                }
                if (score > bestScore) { bestScore = score; best = url; }
              }
              return best;
            }
            function resolveSrc(img) {
              var lazy = img.getAttribute('data-src') || img.getAttribute('data-original') || img.getAttribute('data-lazy-src');
              if (lazy && (lazy.indexOf('http://') === 0 || lazy.indexOf('https://') === 0)) return lazy;
              var current = img.currentSrc || img.src || '';
              if (current.indexOf('http://') === 0 || current.indexOf('https://') === 0) return current;
              var largest = largestFromSrcset(img.getAttribute('srcset') || img.getAttribute('data-srcset'));
              if (largest && (largest.indexOf('http://') === 0 || largest.indexOf('https://') === 0)) return largest;
              return current;
            }
            function snapshot(img) {
              try {
                var w = img.naturalWidth || 0;
                var h = img.naturalHeight || 0;
                if (w <= 0 || h <= 0 || w * h > 4000000) return null;
                var canvas = document.createElement('canvas');
                canvas.width = w;
                canvas.height = h;
                var ctx = canvas.getContext('2d');
                if (!ctx) return null;
                ctx.drawImage(img, 0, 0);
                return canvas.toDataURL('image/jpeg', 0.85);
              } catch (err) {
                return null;
              }
            }
            for (var i = 0; i < imgs.length; i++) {
              var img = imgs[i];
              var src = resolveSrc(img);
              if (src.indexOf('http://') !== 0 && src.indexOf('https://') !== 0) continue;
              var w = img.naturalWidth || 0;
              var h = img.naturalHeight || 0;
              if (w < 100 || h < 100) continue;
              if (seen[src]) continue;
              var visible = false;
              if (img.getClientRects) {
                var rects = img.getClientRects();
                if (rects && rects.length > 0) {
                  var r = img.getBoundingClientRect();
                  var vw = window.innerWidth || document.documentElement.clientWidth || 0;
                  var vh = window.innerHeight || document.documentElement.clientHeight || 0;
                  visible = r.bottom > 0 && r.right > 0 && r.top < vh && r.left < vw;
                }
              }
              seen[src] = true;
              img.setAttribute('data-kb-img', String(out.length));
              var current = img.currentSrc || img.src || '';
              var dataUrl = (current.indexOf('blob:') === 0 || current.indexOf('data:') === 0) ? snapshot(img) : null;
              out.push({ src: src, width: w, height: h, visible: visible, dataUrl: dataUrl });
              if (out.length >= 150) break;
            }
            return JSON.stringify(out);
          } catch (e) {
            return JSON.stringify([]);
          }
        })()
    """.trimIndent()

    fun applyImageOverlayScript(overlays: List<PageImageOverlay>): String {
        val items = JSONArray()
        overlays.forEach { overlay ->
            val blocks = JSONArray()
            overlay.blocks.forEach { block ->
                blocks.put(
                    JSONObject()
                        .put("left", block.rect.left.toDouble())
                        .put("top", block.rect.top.toDouble())
                        .put("right", block.rect.right.toDouble())
                        .put("bottom", block.rect.bottom.toDouble())
                        .put("text", block.translated),
                )
            }
            items.put(JSONObject().put("src", overlay.src).put("index", overlay.index).put("blocks", blocks))
        }
        return """
            (function() {
              try {
                var items = $items;
                function cleanup() {
                  if (window.__kbTrOverlayCleanup) {
                    try { window.__kbTrOverlayCleanup(); } catch (e) {}
                    window.__kbTrOverlayCleanup = null;
                  }
                  var old = document.getElementById('kb-tr-overlay-root');
                  if (old && old.parentNode) old.parentNode.removeChild(old);
                }
                cleanup();
                if (!items || items.length === 0) return true;
                var root = document.createElement('div');
                root.id = 'kb-tr-overlay-root';
                root.style.position = 'fixed';
                root.style.left = '0';
                root.style.top = '0';
                root.style.width = '100%';
                root.style.height = '100%';
                root.style.pointerEvents = 'none';
                root.style.zIndex = '2147483000';
                root.style.overflow = 'hidden';
                if (document.body) document.body.appendChild(root);
                function render() {
                  root.innerHTML = '';
                  var imgs = document.images || [];
                  for (var k = 0; k < items.length; k++) {
                    var item = items[k];
                    for (var i = 0; i < imgs.length; i++) {
                      var img = imgs[i];
                      var src = img.currentSrc || img.src || '';
                      var marked = img.getAttribute('data-kb-img');
                      var indexMatch = item.index >= 0 && marked === String(item.index);
                      if (!indexMatch && src !== item.src) continue;
                      var rect = img.getBoundingClientRect();
                      if (rect.width <= 0 || rect.height <= 0) continue;
                      var viewportTop = rect.top + (window.scrollY ? 0 : 0);
                      for (var b = 0; b < item.blocks.length; b++) {
                        var block = item.blocks[b];
                        var left = rect.left + (block.left / 1000) * rect.width;
                        var top = rect.top + (block.top / 1000) * rect.height;
                        var width = ((block.right - block.left) / 1000) * rect.width;
                        var height = ((block.bottom - block.top) / 1000) * rect.height;
                        if (width <= 1 || height <= 1) continue;
                        var div = document.createElement('div');
                        div.className = 'kb-tr-overlay-block';
                        div.style.position = 'fixed';
                        div.style.left = left + 'px';
                        div.style.top = top + 'px';
                        div.style.width = width + 'px';
                        div.style.height = height + 'px';
                        div.style.background = 'rgba(255,255,255,0.92)';
                        div.style.color = '#111111';
                        div.style.fontSize = Math.max(10, height * 0.42) + 'px';
                        div.style.lineHeight = '1.1';
                        div.style.overflow = 'hidden';
                        div.style.display = 'flex';
                        div.style.alignItems = 'center';
                        div.style.justifyContent = 'center';
                        div.style.textAlign = 'center';
                        div.style.pointerEvents = 'none';
                        div.style.boxSizing = 'border-box';
                        div.textContent = block.text;
                        root.appendChild(div);
                      }
                    }
                  }
                }
                render();
                var scheduled = false;
                function schedule() {
                  if (scheduled) return;
                  scheduled = true;
                  var raf = window.requestAnimationFrame || function(fn) { return setTimeout(fn, 16); };
                  raf(function() { scheduled = false; render(); });
                }
                window.addEventListener('scroll', schedule, true);
                window.addEventListener('resize', schedule);
                var observer = null;
                if (window.ResizeObserver) {
                  observer = new ResizeObserver(schedule);
                  if (document.body) observer.observe(document.body);
                }
                window.__kbTrOverlayCleanup = function() {
                  window.removeEventListener('scroll', schedule, true);
                  window.removeEventListener('resize', schedule);
                  if (observer) observer.disconnect();
                };
                return true;
              } catch (e) {
                return false;
              }
            })()
        """.trimIndent()
    }

    fun removeImageOverlayScript(): String = """
        (function() {
          try {
            if (window.__kbTrOverlayCleanup) {
              try { window.__kbTrOverlayCleanup(); } catch (e) {}
              window.__kbTrOverlayCleanup = null;
            }
            var node = document.getElementById('kb-tr-overlay-root');
            if (node && node.parentNode) node.parentNode.removeChild(node);
            return true;
          } catch (e) {
            return false;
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
                val visible = if (obj.has("visible")) obj.optBoolean("visible", true) else true
                result += PageImage(src, width, height, visible)
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Cek penanda DOM hasil terjemahan untuk bfcache/navigasi ulang (tanpa mengubah halaman). */
    fun domMarkerScript(): String = """
(function(){
  try {
    var text = document.querySelectorAll('[data-kb-tr]').length > 0;
    var overlay = !!document.getElementById('kb-tr-overlay-root');
    return JSON.stringify({hasText: text, hasImage: overlay});
  } catch (e) { return JSON.stringify({hasText: false, hasImage: false}); }
})()
""".trimIndent()

    fun parseDomMarker(raw: String?): DomMarkerState {
        val decoded = decode(raw) ?: return DomMarkerState()
        return try {
            val obj = JSONObject(decoded)
            DomMarkerState(
                hasText = obj.optBoolean("hasText", false),
                hasImage = obj.optBoolean("hasImage", false),
            )
        } catch (e: Exception) {
            DomMarkerState()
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
